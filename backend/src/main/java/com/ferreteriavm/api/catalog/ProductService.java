package com.ferreteriavm.api.catalog;

import com.ferreteriavm.api.audit.AuditService;
import com.ferreteriavm.api.catalog.ProductPricingCalculator.PricingResult;
import com.ferreteriavm.api.catalog.dto.ProductRequest;
import com.ferreteriavm.api.catalog.dto.ProductResponse;
import com.ferreteriavm.api.catalog.dto.ProductStatusRequest;
import com.ferreteriavm.api.catalog.dto.ProductUnitRequest;
import com.ferreteriavm.api.catalog.dto.ProductUnitResponse;
import com.ferreteriavm.api.common.BusinessException;
import com.ferreteriavm.api.common.DuplicateResourceException;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import com.ferreteriavm.api.exchangerate.ExchangeRate;
import com.ferreteriavm.api.exchangerate.ExchangeRateRepository;
import com.ferreteriavm.api.inventory.InventoryService;
import com.ferreteriavm.api.inventory.ProductStock;
import com.ferreteriavm.api.inventory.ProductStockRepository;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final UnitRepository unitRepository;
    private final ProductUnitRepository productUnitRepository;
    private final ExchangeRateRepository exchangeRateRepository;
    private final ProductPricingCalculator pricingCalculator;
    private final ProductStockRepository productStockRepository;
    private final InventoryService inventoryService;
    private final AuditService auditService;

    @PersistenceContext
    private EntityManager entityManager;

    public ProductService(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            UnitRepository unitRepository,
            ProductUnitRepository productUnitRepository,
            ExchangeRateRepository exchangeRateRepository,
            ProductPricingCalculator pricingCalculator,
            ProductStockRepository productStockRepository,
            InventoryService inventoryService,
            AuditService auditService) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.unitRepository = unitRepository;
        this.productUnitRepository = productUnitRepository;
        this.exchangeRateRepository = exchangeRateRepository;
        this.pricingCalculator = pricingCalculator;
        this.productStockRepository = productStockRepository;
        this.inventoryService = inventoryService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> listProducts(
            String q,
            Long categoryId,
            Boolean pricePending,
            Boolean lowStock,
            boolean includeInactive,
            boolean includeCostDetails) {
        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!includeInactive) {
                predicates.add(cb.isTrue(root.get("active")));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (pricePending != null) {
                if (pricePending) {
                    predicates.add(cb.equal(root.get("salePrice"), BigDecimal.ZERO));
                } else {
                    predicates.add(cb.greaterThan(root.get("salePrice"), BigDecimal.ZERO));
                }
            }
            if (Boolean.TRUE.equals(lowStock)) {
                var subquery = query.subquery(BigDecimal.class);
                var stockRoot = subquery.from(ProductStock.class);
                subquery.select(stockRoot.get("quantityBase"))
                        .where(cb.equal(stockRoot.get("product").get("id"), root.get("id")));
                predicates.add(cb.lessThanOrEqualTo(
                        cb.coalesce(subquery, BigDecimal.ZERO),
                        root.get("minimumStock")));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        List<Product> products = productRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "name"));
        if (products.isEmpty()) {
            return List.of();
        }

        List<Long> productIds = products.stream().map(Product::getId).toList();
        Map<Long, List<ProductUnit>> unitsByProductId =
                productUnitRepository.findByProductIdInOrderByIdAsc(productIds).stream()
                        .collect(Collectors.groupingBy(pu -> pu.getProduct().getId()));
        Map<Long, BigDecimal> stockByProductId =
                productStockRepository.findByProductIdIn(productIds).stream()
                        .collect(Collectors.toMap(
                                ps -> ps.getProduct().getId(),
                                ProductStock::getQuantityBase));

        BigDecimal rateVesPerUsd = getCurrentRateVesPerUsd();
        BigDecimal zeroStock = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        return products.stream()
                .map(p -> toResponse(
                        p,
                        unitsByProductId.getOrDefault(p.getId(), List.of()),
                        stockByProductId.getOrDefault(p.getId(), zeroStock),
                        rateVesPerUsd,
                        includeCostDetails))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse getProduct(Long id, boolean includeCostDetails) {
        Product product = findProductOrThrow(id);
        List<ProductUnit> units = productUnitRepository.findByProductIdOrderByIdAsc(id);
        BigDecimal rateVesPerUsd = getCurrentRateVesPerUsd();
        return toResponse(product, units, getCurrentStock(id), rateVesPerUsd, includeCostDetails);
    }

    @Transactional
    public ProductResponse createProduct(ProductRequest request, AuthenticatedUser currentUser) {
        Category category = findCategoryOrThrow(request.categoryId());
        Unit baseUnit = findUnitOrThrow(request.baseUnitId());
        String resolvedCode = resolveCodeForCreate(request.code());

        PricingResult pricing = pricingCalculator.calculate(
                request.referenceUnitCostBaseUsd(),
                request.markupPct(),
                request.salePrice(),
                request.offerPriceUsd(),
                request.minimumStock());
        validateMinimumStockFraction(baseUnit, pricing.minimumStock());

        Product saved = productRepository.save(new Product(
                category,
                baseUnit,
                resolvedCode,
                request.name().trim(),
                pricing.costBaseUsd(),
                pricing.markupPct(),
                pricing.salePrice(),
                pricing.offerPriceUsd(),
                pricing.minimumStock()));

        ProductStock initialStock = inventoryService.initializeZeroStock(saved);

        auditService.log(
                currentUser.getId(),
                "PRODUCT",
                saved.getId(),
                "CREATE",
                null,
                auditSnapshot(saved),
                "Creación de producto en catálogo");

        return toResponse(saved, List.of(), initialStock.getQuantityBase(), getCurrentRateVesPerUsd(), true);
    }

    @Transactional
    public ProductResponse updateProduct(
            Long id, ProductRequest request, AuthenticatedUser currentUser) {
        Product product = findProductOrThrow(id);
        Map<String, Object> oldSnapshot = auditSnapshot(product);

        Category category = findCategoryOrThrow(request.categoryId());
        Unit baseUnit = findUnitOrThrow(request.baseUnitId());
        String resolvedCode = resolveCodeForUpdate(request.code(), product);

        PricingResult pricing = pricingCalculator.calculate(
                request.referenceUnitCostBaseUsd(),
                request.markupPct(),
                request.salePrice(),
                request.offerPriceUsd(),
                request.minimumStock());
        validateMinimumStockFraction(baseUnit, pricing.minimumStock());

        product.update(
                category,
                baseUnit,
                resolvedCode,
                request.name().trim(),
                pricing.costBaseUsd(),
                pricing.markupPct(),
                pricing.salePrice(),
                pricing.offerPriceUsd(),
                pricing.minimumStock());

        Product saved = productRepository.save(product);

        auditService.log(
                currentUser.getId(),
                "PRODUCT",
                saved.getId(),
                "UPDATE",
                oldSnapshot,
                auditSnapshot(saved),
                "Actualización de producto / precios en catálogo");

        List<ProductUnit> units = productUnitRepository.findByProductIdOrderByIdAsc(saved.getId());
        return toResponse(saved, units, getCurrentStock(saved.getId()), getCurrentRateVesPerUsd(), true);
    }

    @Transactional
    public ProductResponse updateStatus(
            Long id, ProductStatusRequest request, AuthenticatedUser currentUser) {
        Product product = findProductOrThrow(id);
        boolean previousActive = product.isActive();
        product.setActive(Boolean.TRUE.equals(request.isActive()));
        Product saved = productRepository.save(product);

        auditService.log(
                currentUser.getId(),
                "PRODUCT",
                saved.getId(),
                "STATUS_CHANGE",
                Map.of("active", previousActive),
                Map.of("active", saved.isActive()),
                saved.isActive() ? "Activación de producto" : "Desactivación de producto");

        List<ProductUnit> units = productUnitRepository.findByProductIdOrderByIdAsc(saved.getId());
        return toResponse(saved, units, getCurrentStock(saved.getId()), getCurrentRateVesPerUsd(), true);
    }

    @Transactional
    public ProductResponse addProductUnit(
            Long productId, ProductUnitRequest request, AuthenticatedUser currentUser) {
        Product product = findProductOrThrow(productId);
        Unit unit = findUnitOrThrow(request.unitId());

        if (unit.getId().equals(product.getBaseUnit().getId())) {
            throw new DuplicateResourceException(
                    "La unidad seleccionada ya es la unidad base del producto");
        }
        if (productUnitRepository.existsByProductIdAndUnitId(productId, unit.getId())) {
            throw new DuplicateResourceException(
                    "El producto ya tiene configurada la presentación: " + unit.getName());
        }

        BigDecimal factor = validateFactor(request.conversionFactorToBase());
        boolean canPurchase = request.canPurchase() == null || request.canPurchase();
        boolean canSell = request.canSell() == null || request.canSell();
        boolean allowsFraction =
                request.allowsFraction() != null ? request.allowsFraction() : unit.isAllowsFraction();
        validateProductUnitFraction(unit, allowsFraction);

        ProductUnit savedUnit = productUnitRepository.save(
                new ProductUnit(product, unit, factor, canPurchase, canSell, allowsFraction));

        auditService.log(
                currentUser.getId(),
                "PRODUCT",
                product.getId(),
                "ADD_UNIT",
                null,
                Map.of(
                        "productUnitId", savedUnit.getId(),
                        "unitId", unit.getId(),
                        "conversionFactorToBase", factor),
                "Alta de presentación en producto");

        List<ProductUnit> units = productUnitRepository.findByProductIdOrderByIdAsc(productId);
        return toResponse(product, units, getCurrentStock(productId), getCurrentRateVesPerUsd(), true);
    }

    @Transactional
    public ProductResponse updateProductUnit(
            Long productId,
            Long productUnitId,
            ProductUnitRequest request,
            AuthenticatedUser currentUser) {
        Product product = findProductOrThrow(productId);
        ProductUnit productUnit = productUnitRepository
                .findByIdAndProductId(productUnitId, productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Presentación no encontrada: " + productUnitId));
        Unit unit = findUnitOrThrow(request.unitId());

        if (unit.getId().equals(product.getBaseUnit().getId())) {
            throw new DuplicateResourceException(
                    "La unidad seleccionada ya es la unidad base del producto");
        }
        if (productUnitRepository.existsByProductIdAndUnitIdAndIdNot(
                productId, unit.getId(), productUnitId)) {
            throw new DuplicateResourceException(
                    "El producto ya tiene configurada la presentación: " + unit.getName());
        }

        BigDecimal factor = validateFactor(request.conversionFactorToBase());
        boolean canPurchase =
                request.canPurchase() != null ? request.canPurchase() : productUnit.isCanPurchase();
        boolean canSell =
                request.canSell() != null ? request.canSell() : productUnit.isCanSell();
        boolean allowsFraction = request.allowsFraction() != null
                ? request.allowsFraction()
                : unit.isAllowsFraction();
        validateProductUnitFraction(unit, allowsFraction);

        productUnit.update(unit, factor, canPurchase, canSell, allowsFraction);
        productUnitRepository.save(productUnit);

        auditService.log(
                currentUser.getId(),
                "PRODUCT",
                product.getId(),
                "UPDATE_UNIT",
                null,
                Map.of(
                        "productUnitId", productUnitId,
                        "unitId", unit.getId(),
                        "conversionFactorToBase", factor),
                "Actualización de presentación en producto");

        List<ProductUnit> units = productUnitRepository.findByProductIdOrderByIdAsc(productId);
        return toResponse(product, units, getCurrentStock(productId), getCurrentRateVesPerUsd(), true);
    }

    @Transactional
    public void deleteProductUnit(
            Long productId, Long productUnitId, AuthenticatedUser currentUser) {
        Product product = findProductOrThrow(productId);
        ProductUnit productUnit = productUnitRepository
                .findByIdAndProductId(productUnitId, productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Presentación no encontrada: " + productUnitId));
        productUnitRepository.delete(productUnit);

        auditService.log(
                currentUser.getId(),
                "PRODUCT",
                product.getId(),
                "DELETE_UNIT",
                Map.of("productUnitId", productUnitId, "unitId", productUnit.getUnit().getId()),
                null,
                "Eliminación de presentación en producto");
    }

    private String resolveCodeForCreate(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return generateNextInternalCode();
        }
        String normalized = rawCode.trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsByCodeIgnoreCase(normalized)) {
            throw new DuplicateResourceException("Ya existe un producto con el código: " + normalized);
        }
        return normalized;
    }

    private String resolveCodeForUpdate(String rawCode, Product existing) {
        if (rawCode == null || rawCode.isBlank()) {
            return existing.getCode();
        }
        String normalized = rawCode.trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsByCodeIgnoreCaseAndIdNot(normalized, existing.getId())) {
            throw new DuplicateResourceException("Ya existe un producto con el código: " + normalized);
        }
        return normalized;
    }

    private String generateNextInternalCode() {
        while (true) {
            Number nextVal = (Number) entityManager
                    .createNativeQuery("SELECT nextval('product_internal_code_seq')")
                    .getSingleResult();
            String candidate = String.format("INT-%04d", nextVal.longValue());
            if (!productRepository.existsByCodeIgnoreCase(candidate)) {
                return candidate;
            }
        }
    }

    private BigDecimal validateFactor(BigDecimal rawFactor) {
        if (rawFactor == null || rawFactor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("El factor de conversión debe ser mayor que cero");
        }
        return rawFactor.setScale(4, RoundingMode.HALF_UP);
    }

    private void validateMinimumStockFraction(Unit baseUnit, BigDecimal minimumStock) {
        if (!baseUnit.isAllowsFraction()
                && minimumStock != null
                && minimumStock.stripTrailingZeros().scale() > 0) {
            throw new BusinessException(
                    "La unidad base '" + baseUnit.getName() + "' no permite stock mínimo decimal");
        }
    }

    private void validateProductUnitFraction(Unit unit, boolean allowsFraction) {
        if (!unit.isAllowsFraction() && allowsFraction) {
            throw new BusinessException(
                    "La unidad '" + unit.getName() + "' no permite cantidades decimales");
        }
    }

    private Product findProductOrThrow(Long id) {
        return productRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado: " + id));
    }

    private Category findCategoryOrThrow(Long id) {
        return categoryRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada: " + id));
    }

    private Unit findUnitOrThrow(Long id) {
        return unitRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Unidad no encontrada: " + id));
    }

    private BigDecimal getCurrentRateVesPerUsd() {
        return exchangeRateRepository
                .findTopByOrderByRecordedAtDescIdDesc()
                .map(ExchangeRate::getRateVesPerUsd)
                .orElseThrow(() -> new BusinessException("No hay una tasa de cambio USD/VES registrada"));
    }

    private BigDecimal getCurrentStock(Long productId) {
        return productStockRepository
                .findByProductId(productId)
                .map(ProductStock::getQuantityBase)
                .orElse(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
    }

    private ProductResponse toResponse(
            Product product,
            List<ProductUnit> units,
            BigDecimal currentStock,
            BigDecimal rateVesPerUsd,
            boolean includeCostDetails) {
        BigDecimal cost = includeCostDetails ? product.getReferenceUnitCostBaseUsd() : null;
        BigDecimal markupPct = includeCostDetails ? product.getMarkupPct() : null;
        BigDecimal effectiveMarkupPct = includeCostDetails
                ? pricingCalculator.calculateEffectiveMarkupPct(
                        product.getReferenceUnitCostBaseUsd(), product.getSalePrice())
                : null;
        BigDecimal normalizedStock = currentStock != null
                ? currentStock.setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        boolean lowStock = normalizedStock.compareTo(product.getMinimumStock()) <= 0;

        return new ProductResponse(
                product.getId(),
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.getBaseUnit().getId(),
                product.getBaseUnit().getName(),
                product.getBaseUnit().getAbbreviation(),
                product.getBaseUnit().isAllowsFraction(),
                product.getCode(),
                product.getName(),
                cost,
                markupPct,
                effectiveMarkupPct,
                product.getSalePrice(),
                pricingCalculator.toVes(product.getSalePrice(), rateVesPerUsd),
                product.getOfferPriceUsd(),
                pricingCalculator.isPricePending(product.getSalePrice()),
                product.getMinimumStock(),
                normalizedStock,
                lowStock,
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt(),
                units.stream().map(ProductUnitResponse::from).toList());
    }

    private Map<String, Object> auditSnapshot(Product product) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", product.getCode());
        snapshot.put("name", product.getName());
        snapshot.put("categoryId", product.getCategory().getId());
        snapshot.put("baseUnitId", product.getBaseUnit().getId());
        snapshot.put("referenceUnitCostBaseUsd", product.getReferenceUnitCostBaseUsd());
        snapshot.put("markupPct", product.getMarkupPct());
        snapshot.put("salePrice", product.getSalePrice());
        snapshot.put("offerPriceUsd", product.getOfferPriceUsd());
        snapshot.put("minimumStock", product.getMinimumStock());
        snapshot.put("active", product.isActive());
        return snapshot;
    }
}
