package com.ferreteriavm.api.sales;

import com.ferreteriavm.api.ar.AccountReceivable;
import com.ferreteriavm.api.ar.AccountReceivableRepository;
import com.ferreteriavm.api.ar.AccountReceivableStatus;
import com.ferreteriavm.api.ar.CustomerPaymentRepository;
import com.ferreteriavm.api.audit.AuditService;
import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.auth.UserRepository;
import com.ferreteriavm.api.catalog.Product;
import com.ferreteriavm.api.catalog.ProductRepository;
import com.ferreteriavm.api.catalog.ProductUnit;
import com.ferreteriavm.api.catalog.ProductUnitRepository;
import com.ferreteriavm.api.common.BusinessException;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import com.ferreteriavm.api.customer.Customer;
import com.ferreteriavm.api.customer.CustomerRepository;
import com.ferreteriavm.api.exchangerate.ExchangeRate;
import com.ferreteriavm.api.exchangerate.ExchangeRateRepository;
import com.ferreteriavm.api.inventory.InventoryService;
import com.ferreteriavm.api.inventory.MovementReferenceType;
import com.ferreteriavm.api.inventory.MovementType;
import com.ferreteriavm.api.paymentmethod.PaymentMethod;
import com.ferreteriavm.api.paymentmethod.PaymentMethodRepository;
import com.ferreteriavm.api.sales.dto.CancelSaleRequest;
import com.ferreteriavm.api.sales.dto.CreateSaleItemRequest;
import com.ferreteriavm.api.sales.dto.CreateSalePaymentRequest;
import com.ferreteriavm.api.sales.dto.CreateSaleRequest;
import com.ferreteriavm.api.sales.dto.SaleDetailResponse;
import com.ferreteriavm.api.sales.dto.SaleSummaryResponse;
import com.ferreteriavm.api.security.AuthenticatedUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SaleService {

    private static final BigDecimal COVERAGE_TOLERANCE_USD = new BigDecimal("0.0100");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final SaleRepository saleRepository;
    private final ProductRepository productRepository;
    private final ProductUnitRepository productUnitRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final ExchangeRateRepository exchangeRateRepository;
    private final UserRepository userRepository;
    private final InventoryService inventoryService;
    private final AuditService auditService;
    private final CustomerRepository customerRepository;
    private final AccountReceivableRepository accountReceivableRepository;
    private final CustomerPaymentRepository customerPaymentRepository;

    public SaleService(
            SaleRepository saleRepository,
            ProductRepository productRepository,
            ProductUnitRepository productUnitRepository,
            PaymentMethodRepository paymentMethodRepository,
            ExchangeRateRepository exchangeRateRepository,
            UserRepository userRepository,
            InventoryService inventoryService,
            AuditService auditService,
            CustomerRepository customerRepository,
            AccountReceivableRepository accountReceivableRepository,
            CustomerPaymentRepository customerPaymentRepository) {
        this.saleRepository = saleRepository;
        this.productRepository = productRepository;
        this.productUnitRepository = productUnitRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.exchangeRateRepository = exchangeRateRepository;
        this.userRepository = userRepository;
        this.inventoryService = inventoryService;
        this.auditService = auditService;
        this.customerRepository = customerRepository;
        this.accountReceivableRepository = accountReceivableRepository;
        this.customerPaymentRepository = customerPaymentRepository;
    }

    @Transactional
    public SaleDetailResponse createCashSale(
            CreateSaleRequest request, AuthenticatedUser currentUser) {
        boolean isAdmin = isAdmin(currentUser);
        User user = userRepository
                .findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Usuario no encontrado: " + currentUser.getId()));

        ExchangeRate exchangeRate = exchangeRateRepository
                .findTopByOrderByRecordedAtDescIdDesc()
                .orElseThrow(() -> new BusinessException(
                        "No existe una tasa de cambio registrada para procesar ventas"));
        BigDecimal exchangeRateValue = exchangeRate.getRateVesPerUsd().setScale(4, RoundingMode.HALF_UP);

        PaymentCondition paymentCondition =
                request.paymentCondition() != null ? request.paymentCondition() : PaymentCondition.CASH;

        Customer customer = null;
        if (request.customerId() != null) {
            customer = customerRepository
                    .findById(request.customerId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Cliente no encontrado: " + request.customerId()));
            if (!customer.isActive()) {
                throw new BusinessException(
                        "El cliente \"" + customer.getName() + "\" está inactivo");
            }
        }

        List<ResolvedPayment> resolvedPayments = new ArrayList<>();
        SaleCurrency saleCurrency;

        if (paymentCondition == PaymentCondition.CREDIT) {
            if (customer == null) {
                throw new BusinessException("Debe seleccionar un cliente para ventas a crédito");
            }
            if (request.currency() == null || request.currency() == SaleCurrency.MIXED) {
                throw new BusinessException(
                        "Las ventas a crédito deben registrarse en moneda única (USD o VES)");
            }
            if (request.payments() != null && !request.payments().isEmpty()) {
                throw new BusinessException(
                        "Las ventas a crédito no reciben pagos mixtos iniciales; registre los abonos en Cuentas por Cobrar");
            }
            saleCurrency = request.currency();
        } else {
            if (request.payments() == null || request.payments().isEmpty()) {
                throw new BusinessException("Debe registrar al menos un pago");
            }
            // 1. Resolver métodos de pago y determinar moneda de la venta (USD, VES o MIXED)
            boolean hasUsd = false;
            boolean hasVes = false;
            for (CreateSalePaymentRequest payReq : request.payments()) {
                PaymentMethod pm = paymentMethodRepository
                        .findById(payReq.paymentMethodId())
                        .orElseThrow(() -> new BusinessException(
                                "Método de pago no encontrado: " + payReq.paymentMethodId()));
                if (!pm.isActive()) {
                    throw new BusinessException("El método de pago " + pm.getName() + " está inactivo");
                }
                if ("USD".equalsIgnoreCase(pm.getCurrency())) {
                    hasUsd = true;
                } else if ("VES".equalsIgnoreCase(pm.getCurrency())) {
                    hasVes = true;
                } else {
                    throw new BusinessException("Moneda de método de pago no soportada: " + pm.getCurrency());
                }

                BigDecimal amount = payReq.amount().setScale(4, RoundingMode.HALF_UP);
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new BusinessException("El monto del pago debe ser mayor a cero");
                }
                BigDecimal amountReferenceUsd = "USD".equalsIgnoreCase(pm.getCurrency())
                        ? amount
                        : amount.divide(exchangeRateValue, 4, RoundingMode.HALF_UP);
                String reference = payReq.reference() != null && !payReq.reference().isBlank()
                        ? payReq.reference().trim()
                        : null;
                resolvedPayments.add(new ResolvedPayment(pm, amount, amountReferenceUsd, reference));
            }

            if (hasUsd && !hasVes) {
                saleCurrency = SaleCurrency.USD;
            } else if (!hasUsd && hasVes) {
                saleCurrency = SaleCurrency.VES;
            } else {
                saleCurrency = SaleCurrency.MIXED;
            }
        }

        // 2. Validar y calcular ítems (oferta exclusiva 100% USD, negociación exclusiva ADMIN)
        List<SaleItem> builtItems = new ArrayList<>();
        List<Map<String, Object>> negotiatedAuditItems = new ArrayList<>();
        BigDecimal totalAmountUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        for (CreateSaleItemRequest itemReq : request.items()) {
            if (itemReq.negotiatedUnitPriceUsd() != null && !isAdmin) {
                throw new AccessDeniedException(
                        "Solo un administrador puede negociar o modificar precios en el POS");
            }

            Product product = productRepository
                    .findById(itemReq.productId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Producto no encontrado: " + itemReq.productId()));

            if (!product.isActive()
                    || product.getSalePrice() == null
                    || product.getSalePrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(
                        "El producto \"" + product.getName()
                                + "\" tiene Precio pendiente o está inactivo y no puede venderse");
            }

            ProductUnit productUnit = null;
            BigDecimal conversionFactor = BigDecimal.ONE.setScale(4, RoundingMode.HALF_UP);
            boolean allowsFraction = product.getBaseUnit().isAllowsFraction();

            if (itemReq.productUnitId() != null) {
                productUnit = productUnitRepository
                        .findById(itemReq.productUnitId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Presentación de producto no encontrada: " + itemReq.productUnitId()));
                if (!productUnit.getProduct().getId().equals(product.getId())) {
                    throw new BusinessException(
                            "La presentación seleccionada no pertenece al producto " + product.getName());
                }
                if (!productUnit.isCanSell()) {
                    throw new BusinessException(
                            "La presentación seleccionada no está habilitada para la venta");
                }
                conversionFactor = productUnit.getConversionFactorToBase().setScale(4, RoundingMode.HALF_UP);
                allowsFraction = productUnit.isAllowsFraction();
            }

            BigDecimal quantityEntered = itemReq.quantity().setScale(4, RoundingMode.HALF_UP);
            if (quantityEntered.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("La cantidad a vender debe ser mayor a cero");
            }
            if (!allowsFraction && hasFraction(quantityEntered)) {
                throw new BusinessException(
                        "El producto \"" + product.getName() + "\" no permite cantidades fraccionadas");
            }

            BigDecimal quantityBase = quantityEntered
                    .multiply(conversionFactor)
                    .setScale(4, RoundingMode.HALF_UP);
            if (!product.getBaseUnit().isAllowsFraction() && hasFraction(quantityBase)) {
                throw new BusinessException(
                        "La cantidad base resultante para \"" + product.getName()
                                + "\" no puede ser fraccionada");
            }

            BigDecimal basePriceUsd = (saleCurrency == SaleCurrency.USD && product.getOfferPriceUsd() != null)
                    ? product.getOfferPriceUsd()
                    : product.getSalePrice();
            BigDecimal catalogUnitPrice = basePriceUsd
                    .multiply(conversionFactor)
                    .setScale(4, RoundingMode.HALF_UP);

            BigDecimal negotiatedUnitPrice = null;
            User authorizedByUser = null;
            BigDecimal effectiveUnitPrice = catalogUnitPrice;

            if (itemReq.negotiatedUnitPriceUsd() != null) {
                negotiatedUnitPrice = itemReq.negotiatedUnitPriceUsd().setScale(4, RoundingMode.HALF_UP);
                if (negotiatedUnitPrice.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new BusinessException("El precio negociado debe ser mayor a cero");
                }
                effectiveUnitPrice = negotiatedUnitPrice;
                authorizedByUser = user;
            }

            BigDecimal lineTotal = effectiveUnitPrice
                    .multiply(quantityEntered)
                    .setScale(4, RoundingMode.HALF_UP);
            totalAmountUsd = totalAmountUsd.add(lineTotal).setScale(4, RoundingMode.HALF_UP);

            BigDecimal historicalUnitCostBaseUsd = product.getReferenceUnitCostBaseUsd()
                    .setScale(6, RoundingMode.HALF_UP);
            BigDecimal effectiveUnitPriceBaseUsd = effectiveUnitPrice
                    .divide(conversionFactor, 6, RoundingMode.HALF_UP);
            BigDecimal effectiveMarkupPct = null;
            if (historicalUnitCostBaseUsd.compareTo(BigDecimal.ZERO) > 0) {
                effectiveMarkupPct = effectiveUnitPriceBaseUsd
                        .subtract(historicalUnitCostBaseUsd)
                        .divide(historicalUnitCostBaseUsd, 6, RoundingMode.HALF_UP)
                        .multiply(ONE_HUNDRED)
                        .setScale(4, RoundingMode.HALF_UP);
            }

            if (negotiatedUnitPrice != null) {
                Map<String, Object> negInfo = new LinkedHashMap<>();
                negInfo.put("productId", product.getId());
                negInfo.put("catalogUnitPrice", catalogUnitPrice);
                negInfo.put("negotiatedUnitPrice", negotiatedUnitPrice);
                negInfo.put("authorizedByUserId", user.getId());
                negotiatedAuditItems.add(negInfo);
            }

            builtItems.add(new SaleItem(
                    product,
                    productUnit,
                    authorizedByUser,
                    quantityEntered,
                    conversionFactor,
                    quantityBase,
                    catalogUnitPrice,
                    negotiatedUnitPrice,
                    historicalUnitCostBaseUsd,
                    effectiveMarkupPct,
                    lineTotal));
        }

        // 3. Verificar cobertura de pagos (solo en ventas de contado)
        if (paymentCondition == PaymentCondition.CASH) {
            BigDecimal paidUsd = resolvedPayments.stream()
                    .map(ResolvedPayment::amountReferenceUsd)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(4, RoundingMode.HALF_UP);
            if (paidUsd.add(COVERAGE_TOLERANCE_USD).compareTo(totalAmountUsd) < 0) {
                throw new BusinessException(String.format(
                        "El monto pagado ($%s) no cubre el total de la venta ($%s)",
                        paidUsd.setScale(2, RoundingMode.HALF_UP),
                        totalAmountUsd.setScale(2, RoundingMode.HALF_UP)));
            }
        }

        BigDecimal totalVes = totalAmountUsd
                .multiply(exchangeRateValue)
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal totalOriginalAmount = saleCurrency == SaleCurrency.VES ? totalVes : totalAmountUsd;

        Long seq = saleRepository.nextReceiptSequence();
        String receiptNumber = String.format("VTA-%06d", seq);
        Instant now = Instant.now();

        Sale sale = new Sale(
                receiptNumber,
                customer != null ? customer.getId() : null,
                user,
                exchangeRate,
                LocalDate.now(),
                now,
                saleCurrency,
                exchangeRateValue,
                totalOriginalAmount,
                totalAmountUsd,
                paymentCondition);

        for (SaleItem item : builtItems) {
            sale.addItem(item);
        }
        for (ResolvedPayment payment : resolvedPayments) {
            sale.addPayment(new SalePayment(
                    payment.paymentMethod(),
                    exchangeRate,
                    user,
                    payment.paymentMethod().getCurrency(),
                    payment.amount(),
                    exchangeRateValue,
                    payment.amountReferenceUsd(),
                    now,
                    payment.reference()));
        }

        Sale savedSale = saleRepository.save(sale);

        if (paymentCondition == PaymentCondition.CREDIT) {
            AccountReceivable ar = new AccountReceivable(
                    savedSale,
                    customer,
                    saleCurrency.name(),
                    totalOriginalAmount,
                    totalAmountUsd,
                    request.dueDate());
            accountReceivableRepository.save(ar);
        }

        // 4. Descuento atómico de inventario (bloqueo pesimista + cero stock negativo)
        for (SaleItem item : savedSale.getItems()) {
            inventoryService.applyMovement(
                    item.getProduct(),
                    user,
                    MovementType.EXIT,
                    MovementReferenceType.SALE,
                    savedSale.getId(),
                    item.getQuantityBase().negate(),
                    (paymentCondition == PaymentCondition.CREDIT ? "Venta crédito " : "Venta ") + receiptNumber);
        }

        // 5. Auditoría
        Map<String, Object> auditData = new LinkedHashMap<>();
        auditData.put("receiptNumber", receiptNumber);
        auditData.put("paymentCondition", paymentCondition.name());
        auditData.put("currency", saleCurrency.name());
        auditData.put("totalAmountUsd", totalAmountUsd);
        auditData.put("exchangeRateValue", exchangeRateValue);
        auditData.put("itemsCount", savedSale.getItems().size());
        auditData.put("paymentsCount", savedSale.getPayments().size());
        if (customer != null) {
            auditData.put("customerId", customer.getId());
            auditData.put("customerName", customer.getName());
        }
        if (request.dueDate() != null) {
            auditData.put("dueDate", request.dueDate().toString());
        }
        if (!negotiatedAuditItems.isEmpty()) {
            auditData.put("negotiatedItems", negotiatedAuditItems);
        }

        auditService.log(
                user.getId(),
                "SALE",
                savedSale.getId(),
                paymentCondition == PaymentCondition.CREDIT ? "CREATE_CREDIT_SALE" : "CREATE_CASH_SALE",
                null,
                auditData,
                (paymentCondition == PaymentCondition.CREDIT ? "Venta a crédito " : "Venta de contado ")
                        + receiptNumber);

        return SaleDetailResponse.from(
                savedSale,
                isAdmin,
                customer != null ? customer.getName() : null,
                request.dueDate());
    }

    @Transactional(readOnly = true)
    public List<SaleSummaryResponse> listSales(LocalDate date, SaleStatus status) {
        List<Sale> sales;
        if (date != null && status != null) {
            sales = saleRepository.findBySaleDateAndSaleStatusOrderByRegisteredAtDescIdDesc(date, status);
        } else if (date != null) {
            sales = saleRepository.findBySaleDateOrderByRegisteredAtDescIdDesc(date);
        } else if (status != null) {
            sales = saleRepository.findBySaleStatusOrderByRegisteredAtDescIdDesc(status);
        } else {
            sales = saleRepository.findTop100ByOrderByRegisteredAtDescIdDesc();
        }
        Set<Long> customerIds = sales.stream()
                .map(Sale::getCustomerId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, String> customerNames = new HashMap<>();
        if (!customerIds.isEmpty()) {
            customerRepository.findAllById(customerIds)
                    .forEach(c -> customerNames.put(c.getId(), c.getName()));
        }
        return sales.stream()
                .map(s -> SaleSummaryResponse.from(s, s.getCustomerId() != null ? customerNames.get(s.getCustomerId()) : null))
                .toList();
    }

    @Transactional(readOnly = true)
    public SaleDetailResponse getSaleDetail(Long id, AuthenticatedUser currentUser) {
        Sale sale = saleRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venta no encontrada: " + id));
        return toDetailResponse(sale, isAdmin(currentUser));
    }

    @Transactional
    public SaleDetailResponse cancelSale(
            Long id, CancelSaleRequest request, AuthenticatedUser currentUser) {
        if (!isAdmin(currentUser)) {
            throw new AccessDeniedException("Solo un administrador puede anular ventas");
        }

        Sale sale = saleRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venta no encontrada: " + id));

        if (sale.getSaleStatus() == SaleStatus.CANCELLED) {
            throw new BusinessException("La venta " + sale.getReceiptNumber() + " ya está anulada");
        }

        String reason = request.reason().trim();
        if (reason.isBlank()) {
            throw new BusinessException("El motivo de anulación es obligatorio");
        }

        User user = userRepository
                .findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Usuario no encontrado: " + currentUser.getId()));

        if (sale.getPaymentCondition() == PaymentCondition.CREDIT) {
            AccountReceivable ar = accountReceivableRepository.findBySaleId(sale.getId()).orElse(null);
            if (ar != null) {
                if (ar.getStatus() == AccountReceivableStatus.PARTIALLY_PAID
                        || ar.getStatus() == AccountReceivableStatus.PAID
                        || customerPaymentRepository.existsByAccountReceivableId(ar.getId())) {
                    throw new BusinessException(
                            "No se puede anular una venta a crédito que ya tiene abonos registrados");
                }
                ar.cancel();
                accountReceivableRepository.save(ar);
            }
        }

        sale.cancel(Instant.now(), reason);
        Sale savedSale = saleRepository.save(sale);

        for (SaleItem item : savedSale.getItems()) {
            inventoryService.applyMovement(
                    item.getProduct(),
                    user,
                    MovementType.ENTRY,
                    MovementReferenceType.CANCELLATION,
                    savedSale.getId(),
                    item.getQuantityBase(),
                    "Anulación " + savedSale.getReceiptNumber() + ": " + reason);
        }

        auditService.log(
                user.getId(),
                "SALE",
                savedSale.getId(),
                "CANCEL_SALE",
                Map.of("saleStatus", SaleStatus.CONFIRMED.name()),
                Map.of("saleStatus", SaleStatus.CANCELLED.name(), "reason", reason),
                reason);

        return toDetailResponse(savedSale, true);
    }

    private SaleDetailResponse toDetailResponse(Sale sale, boolean includeCost) {
        String customerName = sale.getCustomerId() != null
                ? customerRepository.findById(sale.getCustomerId()).map(Customer::getName).orElse(null)
                : null;
        LocalDate dueDate = sale.getPaymentCondition() == PaymentCondition.CREDIT
                ? accountReceivableRepository.findBySaleId(sale.getId()).map(AccountReceivable::getDueDate).orElse(null)
                : null;
        return SaleDetailResponse.from(sale, includeCost, customerName, dueDate);
    }

    private boolean isAdmin(AuthenticatedUser user) {
        return user != null && "ADMIN".equalsIgnoreCase(user.getRole());
    }

    private boolean hasFraction(BigDecimal value) {
        return value.stripTrailingZeros().scale() > 0;
    }

    private record ResolvedPayment(
            PaymentMethod paymentMethod,
            BigDecimal amount,
            BigDecimal amountReferenceUsd,
            String reference) {}
}
