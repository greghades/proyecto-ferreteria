package com.ferreteriavm.api.inventory;

import com.ferreteriavm.api.audit.AuditService;
import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.auth.UserRepository;
import com.ferreteriavm.api.catalog.Product;
import com.ferreteriavm.api.catalog.ProductRepository;
import com.ferreteriavm.api.catalog.ProductUnit;
import com.ferreteriavm.api.catalog.ProductUnitRepository;
import com.ferreteriavm.api.common.BusinessException;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import com.ferreteriavm.api.inventory.dto.InventoryMovementResponse;
import com.ferreteriavm.api.inventory.dto.LowStockAlertResponse;
import com.ferreteriavm.api.inventory.dto.ManualMovementRequest;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private final ProductStockRepository productStockRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final ProductRepository productRepository;
    private final ProductUnitRepository productUnitRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public InventoryService(
            ProductStockRepository productStockRepository,
            InventoryMovementRepository inventoryMovementRepository,
            ProductRepository productRepository,
            ProductUnitRepository productUnitRepository,
            UserRepository userRepository,
            AuditService auditService) {
        this.productStockRepository = productStockRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.productRepository = productRepository;
        this.productUnitRepository = productUnitRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional
    public ProductStock initializeZeroStock(Product product) {
        return productStockRepository
                .findByProductId(product.getId())
                .orElseGet(() -> productStockRepository.save(
                        new ProductStock(product, BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))));
    }

    @Transactional
    public InventoryMovementResponse recordManualMovement(
            ManualMovementRequest request, AuthenticatedUser currentUser) {
        Product product = productRepository
                .findById(request.productId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Producto no encontrado: " + request.productId()));

        User user = userRepository
                .findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Usuario no encontrado: " + currentUser.getId()));

        String normalizedReason = normalizeReason(request.reason(), request.note());
        BigDecimal signedQuantityBase = resolveSignedQuantityForManual(product, request);

        InventoryMovement movement = applyMovement(
                product,
                user,
                request.movementType(),
                MovementReferenceType.MANUAL,
                null,
                signedQuantityBase,
                normalizedReason);

        Map<String, Object> oldValues = Map.of("quantityBase", movement.getQuantityBefore());
        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("quantityBase", movement.getQuantityAfter());
        newValues.put("quantityBaseSigned", movement.getQuantityBaseSigned());
        newValues.put("movementId", movement.getId());
        newValues.put("referenceType", MovementReferenceType.MANUAL.name());

        auditService.log(
                user.getId(),
                "PRODUCT_STOCK",
                product.getId(),
                "MANUAL_" + movement.getMovementType().name(),
                oldValues,
                newValues,
                movement.getReason());

        return InventoryMovementResponse.from(movement);
    }

    /**
     * Núcleo transaccional reutilizable por movimientos manuales, importación Excel, POS y compras.
     * Garantiza bloqueo pesimista sobre product_stock, cero stock negativo y trazabilidad atómica.
     */
    @Transactional
    public InventoryMovement applyMovement(
            Product product,
            User user,
            MovementType movementType,
            MovementReferenceType referenceType,
            Long referenceId,
            BigDecimal quantityBaseSigned,
            String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessException("El motivo del movimiento de inventario es obligatorio");
        }
        if (quantityBaseSigned == null) {
            throw new BusinessException("La variación de inventario es obligatoria");
        }

        BigDecimal signed = quantityBaseSigned.setScale(4, RoundingMode.HALF_UP);
        if (signed.compareTo(BigDecimal.ZERO) == 0) {
            throw new BusinessException("La variación de inventario no puede ser cero");
        }

        ProductStock stock = getOrCreateLockedStock(product);
        BigDecimal before = stock.getQuantityBase().setScale(4, RoundingMode.HALF_UP);
        BigDecimal after = before.add(signed).setScale(4, RoundingMode.HALF_UP);

        if (after.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(String.format(
                    "Stock insuficiente para %s (disponible: %s %s)",
                    product.getName(),
                    before.stripTrailingZeros().toPlainString(),
                    product.getBaseUnit().getAbbreviation()));
        }

        stock.updateQuantityBase(after);
        productStockRepository.save(stock);

        String trimmedReason = reason.trim();
        if (trimmedReason.length() > 500) {
            trimmedReason = trimmedReason.substring(0, 500);
        }

        InventoryMovement movement = new InventoryMovement(
                product,
                user,
                movementType,
                referenceType,
                referenceId,
                signed,
                before,
                after,
                trimmedReason);
        return inventoryMovementRepository.save(movement);
    }

    @Transactional(readOnly = true)
    public List<InventoryMovementResponse> listMovements(
            String q,
            Long productId,
            MovementType movementType,
            MovementReferenceType referenceType,
            Instant from,
            Instant to) {
        Specification<InventoryMovement> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (productId != null) {
                predicates.add(cb.equal(root.get("product").get("id"), productId));
            }
            if (movementType != null) {
                predicates.add(cb.equal(root.get("movementType"), movementType));
            }
            if (referenceType != null) {
                predicates.add(cb.equal(root.get("referenceType"), referenceType));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), to));
            }
            if (q != null && !q.isBlank()) {
                Join<InventoryMovement, Product> productJoin = root.join("product");
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(productJoin.get("code")), pattern),
                        cb.like(cb.lower(productJoin.get("name")), pattern)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Sort sort = Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"));
        return inventoryMovementRepository.findAll(spec, sort).stream()
                .map(InventoryMovementResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LowStockAlertResponse> listLowStockAlerts() {
        return productStockRepository.findActiveLowStock().stream()
                .map(stock -> {
                    Product product = stock.getProduct();
                    BigDecimal current = stock.getQuantityBase().setScale(4, RoundingMode.HALF_UP);
                    boolean outOfStock = current.compareTo(BigDecimal.ZERO) == 0;
                    return new LowStockAlertResponse(
                            product.getId(),
                            product.getCode(),
                            product.getName(),
                            product.getCategory().getName(),
                            product.getBaseUnit().getAbbreviation(),
                            current,
                            product.getMinimumStock(),
                            outOfStock);
                })
                .toList();
    }

    private BigDecimal resolveSignedQuantityForManual(Product product, ManualMovementRequest request) {
        if (request.movementType() == MovementType.ADJUSTMENT) {
            if (request.productUnitId() != null) {
                throw new BusinessException(
                        "El ajuste por conteo físico debe registrarse en la unidad base del producto");
            }
            if (request.quantity() == null || request.quantity().compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException("El conteo físico no puede ser negativo");
            }
            validateFraction(
                    request.quantity(),
                    product.getBaseUnit().isAllowsFraction(),
                    product.getBaseUnit().getName());

            ProductStock stock = getOrCreateLockedStock(product);
            BigDecimal current = stock.getQuantityBase().setScale(4, RoundingMode.HALF_UP);
            BigDecimal counted = request.quantity().setScale(4, RoundingMode.HALF_UP);
            BigDecimal diff = counted.subtract(current);
            if (diff.compareTo(BigDecimal.ZERO) == 0) {
                throw new BusinessException(
                        "El conteo físico coincide con la existencia actual; no hay variación que registrar");
            }
            return diff;
        }

        if (request.quantity() == null || request.quantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("La cantidad del movimiento debe ser mayor que cero");
        }

        BigDecimal quantityBase;
        if (request.productUnitId() == null) {
            validateFraction(
                    request.quantity(),
                    product.getBaseUnit().isAllowsFraction(),
                    product.getBaseUnit().getName());
            quantityBase = request.quantity().setScale(4, RoundingMode.HALF_UP);
        } else {
            ProductUnit productUnit = productUnitRepository
                    .findByIdAndProductId(request.productUnitId(), product.getId())
                    .orElseThrow(() -> new BusinessException(
                            "La presentación seleccionada no pertenece al producto"));
            validateFraction(
                    request.quantity(),
                    productUnit.isAllowsFraction(),
                    productUnit.getUnit().getName());
            quantityBase = request.quantity()
                    .multiply(productUnit.getConversionFactorToBase())
                    .setScale(4, RoundingMode.HALF_UP);
            validateFraction(
                    quantityBase,
                    product.getBaseUnit().isAllowsFraction(),
                    product.getBaseUnit().getName());
        }

        return request.movementType() == MovementType.ENTRY
                ? quantityBase
                : quantityBase.negate();
    }

    private ProductStock getOrCreateLockedStock(Product product) {
        return productStockRepository
                .findWithLockByProductId(product.getId())
                .orElseGet(() -> productStockRepository.saveAndFlush(
                        new ProductStock(product, BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))));
    }

    private void validateFraction(BigDecimal value, boolean allowsFraction, String unitName) {
        if (!allowsFraction && hasFractionalPart(value)) {
            throw new BusinessException(
                    "La unidad \"" + unitName + "\" no admite cantidades fraccionadas");
        }
    }

    private boolean hasFractionalPart(BigDecimal value) {
        return value.stripTrailingZeros().scale() > 0;
    }

    private String normalizeReason(String reason, String note) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessException("El motivo es obligatorio");
        }
        String combined = reason.trim();
        if (note != null && !note.isBlank()) {
            combined = combined + ": " + note.trim();
        }
        return combined.length() > 500 ? combined.substring(0, 500) : combined;
    }
}
