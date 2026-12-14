package com.ferreteriavm.api.purchase;

import com.ferreteriavm.api.ap.AccountPayable;
import com.ferreteriavm.api.ap.AccountPayableRepository;
import com.ferreteriavm.api.ap.AccountPayableStatus;
import com.ferreteriavm.api.ap.SupplierPayment;
import com.ferreteriavm.api.ap.SupplierPaymentRepository;
import com.ferreteriavm.api.audit.AuditService;
import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.auth.UserRepository;
import com.ferreteriavm.api.catalog.Product;
import com.ferreteriavm.api.catalog.ProductRepository;
import com.ferreteriavm.api.catalog.ProductUnit;
import com.ferreteriavm.api.catalog.ProductUnitRepository;
import com.ferreteriavm.api.common.BusinessException;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import com.ferreteriavm.api.exchangerate.ExchangeRate;
import com.ferreteriavm.api.exchangerate.ExchangeRateRepository;
import com.ferreteriavm.api.inventory.InventoryService;
import com.ferreteriavm.api.inventory.MovementReferenceType;
import com.ferreteriavm.api.inventory.MovementType;
import com.ferreteriavm.api.paymentmethod.PaymentMethod;
import com.ferreteriavm.api.paymentmethod.PaymentMethodRepository;
import com.ferreteriavm.api.purchase.dto.CancelPurchaseRequest;
import com.ferreteriavm.api.purchase.dto.ConfirmPurchaseRequest;
import com.ferreteriavm.api.purchase.dto.CreatePurchaseItemRequest;
import com.ferreteriavm.api.purchase.dto.CreatePurchaseRequest;
import com.ferreteriavm.api.purchase.dto.PurchaseDetailResponse;
import com.ferreteriavm.api.purchase.dto.PurchaseSummaryResponse;
import com.ferreteriavm.api.sales.PaymentCondition;
import com.ferreteriavm.api.security.AuthenticatedUser;
import com.ferreteriavm.api.supplier.Supplier;
import com.ferreteriavm.api.supplier.SupplierRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final PurchaseRepository purchaseRepository;
    private final SupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final ProductUnitRepository productUnitRepository;
    private final ExchangeRateRepository exchangeRateRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final AccountPayableRepository accountPayableRepository;
    private final SupplierPaymentRepository supplierPaymentRepository;
    private final UserRepository userRepository;
    private final InventoryService inventoryService;
    private final AuditService auditService;

    public PurchaseService(
            PurchaseRepository purchaseRepository,
            SupplierRepository supplierRepository,
            ProductRepository productRepository,
            ProductUnitRepository productUnitRepository,
            ExchangeRateRepository exchangeRateRepository,
            PaymentMethodRepository paymentMethodRepository,
            AccountPayableRepository accountPayableRepository,
            SupplierPaymentRepository supplierPaymentRepository,
            UserRepository userRepository,
            InventoryService inventoryService,
            AuditService auditService) {
        this.purchaseRepository = purchaseRepository;
        this.supplierRepository = supplierRepository;
        this.productRepository = productRepository;
        this.productUnitRepository = productUnitRepository;
        this.exchangeRateRepository = exchangeRateRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.accountPayableRepository = accountPayableRepository;
        this.supplierPaymentRepository = supplierPaymentRepository;
        this.userRepository = userRepository;
        this.inventoryService = inventoryService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<PurchaseSummaryResponse> list(
            String q, Long supplierId, PurchaseStatus status) {
        String normalizedQ = q != null ? q.trim() : null;
        return purchaseRepository.search(normalizedQ, supplierId, status).stream()
                .map(PurchaseSummaryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PurchaseDetailResponse getDetail(Long id) {
        Purchase purchase = purchaseRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada: " + id));
        return PurchaseDetailResponse.from(purchase);
    }

    @Transactional
    public PurchaseDetailResponse create(
            CreatePurchaseRequest request, AuthenticatedUser currentUser) {
        User user = loadUser(currentUser.getId());
        Supplier supplier = loadActiveSupplier(request.supplierId());
        validateCreditDueDate(request.paymentCondition(), request.dueDate());
        ExchangeRate exchangeRate = loadLatestRate();
        BigDecimal rateValue = exchangeRate.getRateVesPerUsd().setScale(4, RoundingMode.HALF_UP);

        BuiltItemsResult built = buildItems(request.items(), request.currency(), rateValue);

        Long seq = purchaseRepository.nextPurchaseSequence();
        String purchaseNumber = String.format("CMP-%06d", seq);
        LocalDate purchaseDate =
                request.purchaseDate() != null ? request.purchaseDate() : LocalDate.now();
        Instant now = Instant.now();

        Purchase purchase = new Purchase(
                purchaseNumber,
                supplier,
                user,
                exchangeRate,
                purchaseDate,
                now,
                trimToNull(request.supplierReference()),
                request.currency(),
                rateValue,
                exchangeRate.getSource().name(),
                built.totalOriginalAmount(),
                built.totalAmountUsd(),
                request.paymentCondition(),
                request.updateCatalogCost(),
                request.dueDate(),
                trimToNull(request.notes()));

        for (PurchaseItem item : built.items()) {
            purchase.addItem(item);
        }

        Purchase saved = purchaseRepository.save(purchase);

        auditService.log(
                user.getId(),
                "PURCHASE",
                saved.getId(),
                "CREATE_PURCHASE_DRAFT",
                null,
                Map.of(
                        "purchaseNumber", saved.getPurchaseNumber(),
                        "supplierId", supplier.getId(),
                        "currency", saved.getCurrency().name(),
                        "totalOriginalAmount", saved.getTotalOriginalAmount(),
                        "totalAmountUsd", saved.getTotalAmountUsd()),
                "Creación de borrador de compra " + saved.getPurchaseNumber());

        if (request.confirmImmediately()) {
            return confirmInternal(saved, request.paymentMethodId(), user);
        }

        return PurchaseDetailResponse.from(saved);
    }

    @Transactional
    public PurchaseDetailResponse updateDraft(
            Long id, CreatePurchaseRequest request, AuthenticatedUser currentUser) {
        Purchase purchase = purchaseRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada: " + id));

        if (purchase.getPurchaseStatus() != PurchaseStatus.DRAFT) {
            throw new BusinessException("Solo se pueden editar compras en estado borrador (DRAFT)");
        }

        User user = loadUser(currentUser.getId());
        Supplier supplier = loadActiveSupplier(request.supplierId());
        validateCreditDueDate(request.paymentCondition(), request.dueDate());
        ExchangeRate exchangeRate = loadLatestRate();
        BigDecimal rateValue = exchangeRate.getRateVesPerUsd().setScale(4, RoundingMode.HALF_UP);

        BuiltItemsResult built = buildItems(request.items(), request.currency(), rateValue);
        LocalDate purchaseDate =
                request.purchaseDate() != null ? request.purchaseDate() : LocalDate.now();

        purchase.updateDraft(
                supplier,
                exchangeRate,
                purchaseDate,
                trimToNull(request.supplierReference()),
                request.currency(),
                rateValue,
                exchangeRate.getSource().name(),
                built.totalOriginalAmount(),
                built.totalAmountUsd(),
                request.paymentCondition(),
                request.updateCatalogCost(),
                request.dueDate(),
                trimToNull(request.notes()));
        purchase.clearItems();
        for (PurchaseItem item : built.items()) {
            purchase.addItem(item);
        }

        Purchase saved = purchaseRepository.save(purchase);

        auditService.log(
                user.getId(),
                "PURCHASE",
                saved.getId(),
                "UPDATE_PURCHASE_DRAFT",
                null,
                Map.of(
                        "purchaseNumber", saved.getPurchaseNumber(),
                        "totalOriginalAmount", saved.getTotalOriginalAmount()),
                "Actualización de borrador de compra " + saved.getPurchaseNumber());

        if (request.confirmImmediately()) {
            return confirmInternal(saved, request.paymentMethodId(), user);
        }

        return PurchaseDetailResponse.from(saved);
    }

    @Transactional
    public PurchaseDetailResponse confirm(
            Long id, ConfirmPurchaseRequest request, AuthenticatedUser currentUser) {
        Purchase purchase = purchaseRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada: " + id));
        if (purchase.getPurchaseStatus() != PurchaseStatus.DRAFT) {
            throw new BusinessException(
                    "Solo se pueden confirmar compras en estado borrador (DRAFT)");
        }
        User user = loadUser(currentUser.getId());
        Long paymentMethodId = request != null ? request.paymentMethodId() : null;
        return confirmInternal(purchase, paymentMethodId, user);
    }

    @Transactional
    public PurchaseDetailResponse cancel(
            Long id, CancelPurchaseRequest request, AuthenticatedUser currentUser) {
        Purchase purchase = purchaseRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada: " + id));

        if (purchase.getPurchaseStatus() == PurchaseStatus.CANCELLED) {
            throw new BusinessException(
                    "La compra " + purchase.getPurchaseNumber() + " ya está anulada");
        }

        String reason = request.reason().trim();
        if (reason.isBlank()) {
            throw new BusinessException("El motivo de anulación es obligatorio");
        }

        User user = loadUser(currentUser.getId());
        PurchaseStatus previousStatus = purchase.getPurchaseStatus();

        if (previousStatus == PurchaseStatus.CONFIRMED) {
            AccountPayable ap =
                    accountPayableRepository.findByPurchaseId(purchase.getId()).orElse(null);
            if (ap != null) {
                if (ap.getStatus() == AccountPayableStatus.PARTIALLY_PAID
                        || ap.getStatus() == AccountPayableStatus.PAID
                        || supplierPaymentRepository.existsByAccountPayableId(ap.getId())) {
                    throw new BusinessException(
                            "No se puede anular una compra que ya tiene pagos registrados en Cuentas por Pagar");
                }
                ap.cancel();
                accountPayableRepository.save(ap);
            }

            for (PurchaseItem item : purchase.getItems()) {
                inventoryService.applyMovement(
                        item.getProduct(),
                        user,
                        MovementType.EXIT,
                        MovementReferenceType.CANCELLATION,
                        purchase.getId(),
                        item.getQuantityBase().negate(),
                        "Anulación compra " + purchase.getPurchaseNumber() + ": " + reason);
            }
        }

        purchase.cancel(Instant.now(), reason);
        Purchase saved = purchaseRepository.save(purchase);

        auditService.log(
                user.getId(),
                "PURCHASE",
                saved.getId(),
                "CANCEL_PURCHASE",
                Map.of("purchaseStatus", previousStatus.name()),
                Map.of("purchaseStatus", PurchaseStatus.CANCELLED.name(), "reason", reason),
                reason);

        return PurchaseDetailResponse.from(saved);
    }

    private PurchaseDetailResponse confirmInternal(
            Purchase purchase, Long paymentMethodId, User user) {
        validateCreditDueDate(purchase.getPaymentCondition(), purchase.getDueDate());
        Instant now = Instant.now();
        purchase.confirm(user, now);
        Purchase saved = purchaseRepository.save(purchase);

        // 1. Entrada automática a inventario y actualización opcional de costos en catálogo
        for (PurchaseItem item : saved.getItems()) {
            inventoryService.applyMovement(
                    item.getProduct(),
                    user,
                    MovementType.ENTRY,
                    MovementReferenceType.PURCHASE,
                    saved.getId(),
                    item.getQuantityBase(),
                    "Compra " + saved.getPurchaseNumber());

            if (saved.isUpdateCatalogCost()) {
                Product product = item.getProduct();
                BigDecimal newCostBase =
                        item.getUnitCostBaseUsd().setScale(6, RoundingMode.HALF_UP);
                BigDecimal factor = BigDecimal.ONE.add(
                        product.getMarkupPct().divide(ONE_HUNDRED, 6, RoundingMode.HALF_UP));
                BigDecimal newSalePrice = newCostBase.multiply(factor).setScale(4, RoundingMode.HALF_UP);
                BigDecimal nextOffer = product.getOfferPriceUsd();
                if (nextOffer != null && nextOffer.compareTo(newSalePrice) >= 0) {
                    nextOffer = null;
                }
                product.applyPurchaseCost(newCostBase, newSalePrice, nextOffer);
                productRepository.save(product);
            }
        }

        // 2. Generar obligación en accounts_payable
        AccountPayable ap = new AccountPayable(
                saved,
                saved.getSupplier(),
                saved.getCurrency().name(),
                saved.getTotalOriginalAmount(),
                saved.getTotalAmountUsd(),
                saved.getDueDate());
        AccountPayable savedAp = accountPayableRepository.save(ap);

        // Si es contado y viene método de pago inmediato, liquidar en el acto
        if (saved.getPaymentCondition() == PaymentCondition.CASH && paymentMethodId != null) {
            PaymentMethod pm = paymentMethodRepository
                    .findById(paymentMethodId)
                    .orElseThrow(() -> new BusinessException(
                            "Método de pago no encontrado: " + paymentMethodId));
            if (!pm.isActive()) {
                throw new BusinessException("El método de pago " + pm.getName() + " está inactivo");
            }
            if (!pm.getCurrency().equalsIgnoreCase(saved.getCurrency().name())) {
                throw new BusinessException("Moneda incompatible: la compra es en "
                        + saved.getCurrency()
                        + " y el método seleccionado es en "
                        + pm.getCurrency());
            }
            supplierPaymentRepository.save(new SupplierPayment(
                    savedAp,
                    pm,
                    saved.getExchangeRate(),
                    user,
                    saved.getCurrency().name(),
                    saved.getTotalOriginalAmount(),
                    saved.getExchangeRateValue(),
                    saved.getTotalAmountUsd(),
                    now,
                    saved.getSupplierReference()));
            savedAp.applyPayment(saved.getTotalOriginalAmount(), saved.getTotalAmountUsd());
            accountPayableRepository.save(savedAp);
        }

        Map<String, Object> auditData = new LinkedHashMap<>();
        auditData.put("purchaseNumber", saved.getPurchaseNumber());
        auditData.put("supplierId", saved.getSupplier().getId());
        auditData.put("currency", saved.getCurrency().name());
        auditData.put("paymentCondition", saved.getPaymentCondition().name());
        auditData.put("totalOriginalAmount", saved.getTotalOriginalAmount());
        auditData.put("totalAmountUsd", saved.getTotalAmountUsd());
        auditData.put("updateCatalogCost", saved.isUpdateCatalogCost());

        auditService.log(
                user.getId(),
                "PURCHASE",
                saved.getId(),
                "CONFIRM_PURCHASE",
                Map.of("purchaseStatus", PurchaseStatus.DRAFT.name()),
                auditData,
                "Confirmación de compra " + saved.getPurchaseNumber());

        return PurchaseDetailResponse.from(saved);
    }

    private BuiltItemsResult buildItems(
            List<CreatePurchaseItemRequest> itemRequests,
            PurchaseCurrency currency,
            BigDecimal exchangeRateValue) {
        List<PurchaseItem> items = new ArrayList<>();
        BigDecimal totalOriginalAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        for (CreatePurchaseItemRequest req : itemRequests) {
            Product product = productRepository
                    .findById(req.productId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Producto no encontrado: " + req.productId()));

            if (!product.isActive()) {
                throw new BusinessException(
                        "El producto \"" + product.getName() + "\" está inactivo");
            }

            ProductUnit productUnit = null;
            BigDecimal conversionFactor = BigDecimal.ONE.setScale(4, RoundingMode.HALF_UP);
            boolean allowsFraction = product.getBaseUnit().isAllowsFraction();

            if (req.productUnitId() != null) {
                productUnit = productUnitRepository
                        .findById(req.productUnitId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Presentación de producto no encontrada: " + req.productUnitId()));
                if (!productUnit.getProduct().getId().equals(product.getId())) {
                    throw new BusinessException(
                            "La presentación seleccionada no pertenece al producto "
                                    + product.getName());
                }
                if (!productUnit.isCanPurchase()) {
                    throw new BusinessException(
                            "La presentación seleccionada no está habilitada para compra");
                }
                conversionFactor =
                        productUnit.getConversionFactorToBase().setScale(4, RoundingMode.HALF_UP);
                allowsFraction = productUnit.isAllowsFraction();
            }

            BigDecimal quantityEntered = req.quantity().setScale(4, RoundingMode.HALF_UP);
            if (quantityEntered.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("La cantidad de compra debe ser mayor a cero");
            }
            if (!allowsFraction && hasFraction(quantityEntered)) {
                throw new BusinessException("El producto \"" + product.getName()
                        + "\" no permite cantidades fraccionadas");
            }

            BigDecimal quantityBase =
                    quantityEntered.multiply(conversionFactor).setScale(4, RoundingMode.HALF_UP);
            if (!product.getBaseUnit().isAllowsFraction() && hasFraction(quantityBase)) {
                throw new BusinessException("La cantidad base resultante para \""
                        + product.getName()
                        + "\" no puede ser fraccionada");
            }

            BigDecimal unitCost = req.unitCost().setScale(4, RoundingMode.HALF_UP);
            if (unitCost.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("El costo unitario debe ser mayor a cero");
            }

            BigDecimal unitCostUsd = currency == PurchaseCurrency.USD
                    ? unitCost.setScale(6, RoundingMode.HALF_UP)
                    : unitCost.divide(exchangeRateValue, 6, RoundingMode.HALF_UP);
            BigDecimal unitCostBaseUsd =
                    unitCostUsd.divide(conversionFactor, 6, RoundingMode.HALF_UP);
            BigDecimal lineTotal =
                    unitCost.multiply(quantityEntered).setScale(4, RoundingMode.HALF_UP);

            totalOriginalAmount =
                    totalOriginalAmount.add(lineTotal).setScale(4, RoundingMode.HALF_UP);

            items.add(new PurchaseItem(
                    product,
                    productUnit,
                    quantityEntered,
                    conversionFactor,
                    quantityBase,
                    unitCost,
                    unitCostBaseUsd,
                    lineTotal));
        }

        BigDecimal totalAmountUsd = currency == PurchaseCurrency.USD
                ? totalOriginalAmount
                : totalOriginalAmount.divide(exchangeRateValue, 4, RoundingMode.HALF_UP);

        return new BuiltItemsResult(items, totalOriginalAmount, totalAmountUsd);
    }

    private User loadUser(Long userId) {
        return userRepository
                .findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado: " + userId));
    }

    private Supplier loadActiveSupplier(Long supplierId) {
        Supplier supplier = supplierRepository
                .findById(supplierId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Proveedor no encontrado: " + supplierId));
        if (!supplier.isActive()) {
            throw new BusinessException(
                    "El proveedor \"" + supplier.getName() + "\" está inactivo");
        }
        return supplier;
    }

    private ExchangeRate loadLatestRate() {
        return exchangeRateRepository
                .findTopByOrderByRecordedAtDescIdDesc()
                .orElseThrow(() -> new BusinessException(
                        "No existe una tasa de cambio registrada para procesar compras"));
    }

    private boolean hasFraction(BigDecimal value) {
        return value.stripTrailingZeros().scale() > 0;
    }

    private void validateCreditDueDate(PaymentCondition paymentCondition, LocalDate dueDate) {
        if (paymentCondition == PaymentCondition.CREDIT && dueDate == null) {
            throw new BusinessException(
                    "Las compras a crédito (Cuentas por Pagar) deben tener una fecha de vencimiento");
        }
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record BuiltItemsResult(
            List<PurchaseItem> items,
            BigDecimal totalOriginalAmount,
            BigDecimal totalAmountUsd) {}
}
