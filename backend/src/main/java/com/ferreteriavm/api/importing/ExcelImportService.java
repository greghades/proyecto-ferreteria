package com.ferreteriavm.api.importing;

import com.ferreteriavm.api.audit.AuditService;
import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.auth.UserRepository;
import com.ferreteriavm.api.catalog.Category;
import com.ferreteriavm.api.catalog.CategoryRepository;
import com.ferreteriavm.api.catalog.Product;
import com.ferreteriavm.api.catalog.ProductPricingCalculator;
import com.ferreteriavm.api.catalog.ProductPricingCalculator.PricingResult;
import com.ferreteriavm.api.catalog.ProductRepository;
import com.ferreteriavm.api.catalog.Unit;
import com.ferreteriavm.api.catalog.UnitRepository;
import com.ferreteriavm.api.common.BusinessException;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import com.ferreteriavm.api.importing.ExcelFileParser.CanonicalColumn;
import com.ferreteriavm.api.importing.ExcelFileParser.ParsedCell;
import com.ferreteriavm.api.importing.ExcelFileParser.ParsedImportFile;
import com.ferreteriavm.api.importing.ExcelFileParser.ParsedRow;
import com.ferreteriavm.api.importing.dto.ImportBatchDetailResponse;
import com.ferreteriavm.api.importing.dto.ImportBatchItemResponse;
import com.ferreteriavm.api.importing.dto.ImportBatchSummaryResponse;
import com.ferreteriavm.api.importing.dto.ImportPreviewResponse;
import com.ferreteriavm.api.importing.dto.ImportPreviewRowResponse;
import com.ferreteriavm.api.inventory.InventoryService;
import com.ferreteriavm.api.inventory.MovementReferenceType;
import com.ferreteriavm.api.inventory.MovementType;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ExcelImportService {

    private static final String DEFAULT_CATEGORY_NAME = "General";
    private static final BigDecimal DEFAULT_MINIMUM_STOCK = new BigDecimal("5.0000");
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern MULTI_SPACES = Pattern.compile("\\s+");
    private static final Pattern CURRENCY_STRIP = Pattern.compile("(?i)(usd|bs\\.?|\\$|%|\\s+)");
    private static final Map<String, String> UNIT_ALIASES = Map.ofEntries(
            Map.entry("u", "und"),
            Map.entry("unid", "und"),
            Map.entry("unidad", "und"),
            Map.entry("unidades", "und"),
            Map.entry("pza", "und"),
            Map.entry("pieza", "und"),
            Map.entry("piezas", "und"),
            Map.entry("mt", "m"),
            Map.entry("mts", "m"),
            Map.entry("metro", "m"),
            Map.entry("metros", "m"),
            Map.entry("kilo", "kg"),
            Map.entry("kilos", "kg"),
            Map.entry("kgs", "kg"),
            Map.entry("kilogramo", "kg"),
            Map.entry("kilogramos", "kg"),
            Map.entry("caja", "caj"),
            Map.entry("cajas", "caj"),
            Map.entry("paquete", "paq"),
            Map.entry("paquetes", "paq"),
            Map.entry("pqt", "paq"),
            Map.entry("rollo", "rol"),
            Map.entry("rollos", "rol"),
            Map.entry("galon", "gal"),
            Map.entry("galones", "gal"));

    private final ExcelFileParser fileParser;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final UnitRepository unitRepository;
    private final ProductPricingCalculator pricingCalculator;
    private final InventoryService inventoryService;
    private final ImportBatchRepository importBatchRepository;
    private final ImportBatchItemRepository importBatchItemRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @PersistenceContext
    private EntityManager entityManager;

    public ExcelImportService(
            ExcelFileParser fileParser,
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            UnitRepository unitRepository,
            ProductPricingCalculator pricingCalculator,
            InventoryService inventoryService,
            ImportBatchRepository importBatchRepository,
            ImportBatchItemRepository importBatchItemRepository,
            UserRepository userRepository,
            AuditService auditService) {
        this.fileParser = fileParser;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.unitRepository = unitRepository;
        this.pricingCalculator = pricingCalculator;
        this.inventoryService = inventoryService;
        this.importBatchRepository = importBatchRepository;
        this.importBatchItemRepository = importBatchItemRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public ImportPreviewResponse previewImport(MultipartFile file, String sheetName) {
        AnalysisResult analysis = analyze(file, sheetName);
        List<ImportPreviewRowResponse> previewRows = analysis.rows().stream()
                .map(AnalyzedRow::toPreviewResponse)
                .toList();
        return new ImportPreviewResponse(
                analysis.parsed().fileName(),
                analysis.parsed().selectedSheet(),
                analysis.parsed().availableSheets(),
                analysis.parsed().headerRowNumber(),
                analysis.parsed().detectedColumns(),
                analysis.rows().size(),
                analysis.readyCount(),
                analysis.pricePendingCount(),
                analysis.skippedDuplicateCount(),
                analysis.errorCount(),
                analysis.newCategoriesDisplay(),
                previewRows);
    }

    @Transactional
    public ImportBatchDetailResponse confirmImport(
            MultipartFile file, String sheetName, AuthenticatedUser currentUser) {
        User user = userRepository
                .findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Usuario no encontrado: " + currentUser.getId()));

        AnalysisResult analysis = analyze(file, sheetName);
        int validCount = analysis.readyCount() + analysis.pricePendingCount();
        if (validCount == 0) {
            throw new BusinessException(
                    "No hay filas válidas para importar; revisa duplicados o errores antes de confirmar");
        }

        // 1. Crear categorías nuevas detectadas
        Map<String, Category> categoriesByKey = new LinkedHashMap<>(analysis.existingCategories());
        List<String> createdCategoryNames = new ArrayList<>();
        for (Map.Entry<String, String> entry : analysis.newCategoriesByKey().entrySet()) {
            if (!categoriesByKey.containsKey(entry.getKey())) {
                Category created = categoryRepository.save(
                        new Category(entry.getValue(), "Creada automáticamente en importación Excel"));
                categoriesByKey.put(entry.getKey(), created);
                createdCategoryNames.add(created.getName());
            }
        }

        // 2. Crear cabecera del lote para obtener reference_id auditable
        ImportBatch batch = importBatchRepository.save(new ImportBatch(
                user,
                analysis.parsed().fileName(),
                analysis.parsed().selectedSheet(),
                analysis.rows().size(),
                validCount,
                analysis.pricePendingCount(),
                analysis.skippedDuplicateCount(),
                analysis.errorCount(),
                createdCategoryNames.size()));

        // 3. Insertar productos válidos, stock inicial (EXCEL_IMPORT) e ítems del lote
        List<ImportBatchItem> batchItems = new ArrayList<>();
        for (AnalyzedRow row : analysis.rows()) {
            if (row.status() == ImportPreviewRowStatus.READY
                    || row.status() == ImportPreviewRowStatus.READY_PRICE_PENDING) {
                String resolvedCode = row.rawCode() != null
                        ? row.rawCode()
                        : generateNextInternalCode();
                Category category = categoriesByKey.get(row.categoryKey());
                Product savedProduct = productRepository.save(new Product(
                        category,
                        row.baseUnit(),
                        resolvedCode,
                        row.name(),
                        row.costBaseUsd(),
                        row.markupPct(),
                        row.salePriceUsd(),
                        row.offerPriceUsd(),
                        row.minimumStock()));

                inventoryService.initializeZeroStock(savedProduct);
                if (row.initialStock().compareTo(BigDecimal.ZERO) > 0) {
                    inventoryService.applyMovement(
                            savedProduct,
                            user,
                            MovementType.ENTRY,
                            MovementReferenceType.EXCEL_IMPORT,
                            batch.getId(),
                            row.initialStock(),
                            "Stock inicial por importación Excel (" + analysis.parsed().fileName() + ")");
                }

                String detail = row.pricePending()
                        ? "Importado con precio pendiente"
                        : "Importado correctamente";
                batchItems.add(new ImportBatchItem(
                        batch,
                        row.rowNumber(),
                        ImportItemStatus.IMPORTED,
                        row.rawCode(),
                        savedProduct.getCode(),
                        savedProduct,
                        savedProduct.getName(),
                        category.getName(),
                        row.baseUnit().getAbbreviation(),
                        row.initialStock(),
                        row.pricePending(),
                        detail));
            } else {
                ImportItemStatus itemStatus = row.status() == ImportPreviewRowStatus.SKIPPED_DUPLICATE
                        ? ImportItemStatus.SKIPPED_DUPLICATE
                        : ImportItemStatus.ERROR;
                batchItems.add(new ImportBatchItem(
                        batch,
                        row.rowNumber(),
                        itemStatus,
                        row.rawCode(),
                        null,
                        null,
                        truncate(row.name(), 200),
                        truncate(row.categoryDisplay(), 100),
                        row.baseUnit() != null ? row.baseUnit().getAbbreviation() : null,
                        row.initialStock() != null ? row.initialStock() : BigDecimal.ZERO,
                        row.pricePending(),
                        String.join("; ", row.messages())));
            }
        }

        List<ImportBatchItem> savedItems = importBatchItemRepository.saveAll(batchItems);

        Map<String, Object> auditValues = new LinkedHashMap<>();
        auditValues.put("fileName", batch.getFileName());
        auditValues.put("sheetName", batch.getSheetName());
        auditValues.put("totalRows", batch.getTotalRows());
        auditValues.put("importedCount", batch.getImportedCount());
        auditValues.put("pricePendingCount", batch.getPricePendingCount());
        auditValues.put("skippedDuplicateCount", batch.getSkippedDuplicateCount());
        auditValues.put("errorCount", batch.getErrorCount());
        auditValues.put("categoriesCreated", createdCategoryNames);

        auditService.log(
                user.getId(),
                "IMPORT_BATCH",
                batch.getId(),
                "EXCEL_IMPORT_CONFIRM",
                null,
                auditValues,
                "Importación masiva Excel: " + batch.getFileName());

        return ImportBatchDetailResponse.from(
                batch,
                createdCategoryNames,
                savedItems.stream().map(ImportBatchItemResponse::from).toList());
    }

    @Transactional(readOnly = true)
    public List<ImportBatchSummaryResponse> listBatches() {
        return importBatchRepository.findAllByOrderByImportedAtDescIdDesc().stream()
                .map(ImportBatchSummaryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ImportBatchDetailResponse getBatchDetail(Long batchId) {
        ImportBatch batch = importBatchRepository
                .findWithUserById(batchId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Lote de importación no encontrado: " + batchId));
        List<ImportBatchItemResponse> items = importBatchItemRepository
                .findByBatchIdOrderByRowNumberAsc(batchId)
                .stream()
                .map(ImportBatchItemResponse::from)
                .toList();
        return ImportBatchDetailResponse.from(batch, List.of(), items);
    }

    private AnalysisResult analyze(MultipartFile file, String sheetName) {
        ParsedImportFile parsed = fileParser.parse(file, sheetName);

        List<Product> existingProducts = productRepository.findAll();
        Set<String> existingCodes = new HashSet<>();
        Set<String> existingNames = new HashSet<>();
        for (Product product : existingProducts) {
            existingCodes.add(product.getCode().trim().toUpperCase(Locale.ROOT));
            existingNames.add(normalizeNameKey(product.getName()));
        }

        Map<String, Category> existingCategories = new LinkedHashMap<>();
        for (Category category : categoryRepository.findAllByOrderByNameAsc()) {
            existingCategories.put(normalizeKey(category.getName()), category);
        }
        Category defaultCategory = existingCategories.get(normalizeKey(DEFAULT_CATEGORY_NAME));
        if (defaultCategory == null) {
            throw new BusinessException("No existe la categoría por defecto 'General' en el sistema");
        }

        Map<String, Unit> unitsByKey = buildUnitLookup();
        Unit defaultUnit = unitsByKey.get("und");
        if (defaultUnit == null) {
            throw new BusinessException("No existe la unidad base por defecto 'Unidad' (UND)");
        }

        Set<String> seenCodesInFile = new HashSet<>();
        Set<String> seenNoCodeNamesInFile = new HashSet<>();
        Map<String, String> newCategoriesByKey = new LinkedHashMap<>();
        Set<String> newCategoriesDisplay = new LinkedHashSet<>();

        List<AnalyzedRow> analyzedRows = new ArrayList<>();
        int readyCount = 0;
        int pricePendingCount = 0;
        int skippedDuplicateCount = 0;
        int errorCount = 0;

        for (ParsedRow row : parsed.rows()) {
            AnalyzedRow evaluated = evaluateRow(
                    row,
                    existingCodes,
                    existingNames,
                    seenCodesInFile,
                    seenNoCodeNamesInFile,
                    existingCategories,
                    defaultCategory,
                    unitsByKey,
                    defaultUnit);

            if (evaluated.status() == ImportPreviewRowStatus.READY) {
                readyCount++;
                if (evaluated.newCategory()) {
                    newCategoriesByKey.putIfAbsent(evaluated.categoryKey(), evaluated.categoryDisplay());
                    newCategoriesDisplay.add(evaluated.categoryDisplay());
                }
            } else if (evaluated.status() == ImportPreviewRowStatus.READY_PRICE_PENDING) {
                pricePendingCount++;
                if (evaluated.newCategory()) {
                    newCategoriesByKey.putIfAbsent(evaluated.categoryKey(), evaluated.categoryDisplay());
                    newCategoriesDisplay.add(evaluated.categoryDisplay());
                }
            } else if (evaluated.status() == ImportPreviewRowStatus.SKIPPED_DUPLICATE) {
                skippedDuplicateCount++;
            } else {
                errorCount++;
            }
            analyzedRows.add(evaluated);
        }

        return new AnalysisResult(
                parsed,
                analyzedRows,
                readyCount,
                pricePendingCount,
                skippedDuplicateCount,
                errorCount,
                existingCategories,
                newCategoriesByKey,
                List.copyOf(newCategoriesDisplay));
    }

    private AnalyzedRow evaluateRow(
            ParsedRow row,
            Set<String> existingCodes,
            Set<String> existingNames,
            Set<String> seenCodesInFile,
            Set<String> seenNoCodeNamesInFile,
            Map<String, Category> existingCategories,
            Category defaultCategory,
            Map<String, Unit> unitsByKey,
            Unit defaultUnit) {
        List<String> errors = new ArrayList<>();
        List<String> notes = new ArrayList<>();

        String rawCode = extractCode(row.cells().get(CanonicalColumn.CODIGO), errors);
        String name = extractCleanText(row.cells().get(CanonicalColumn.NOMBRE));
        if (name.isEmpty()) {
            errors.add("El nombre del producto es obligatorio");
        } else if (name.length() > 200) {
            errors.add("El nombre excede 200 caracteres");
        }

        // Deduplicación estricta (solo altas nuevas)
        if (rawCode != null) {
            if (existingCodes.contains(rawCode)) {
                return AnalyzedRow.duplicate(
                        row.rowNumber(),
                        rawCode,
                        name,
                        "Código '" + rawCode + "' ya existe en el catálogo (fila omitida)");
            }
            if (!seenCodesInFile.add(rawCode)) {
                return AnalyzedRow.duplicate(
                        row.rowNumber(),
                        rawCode,
                        name,
                        "Código '" + rawCode + "' repetido dentro del mismo archivo (fila omitida)");
            }
        } else if (!name.isEmpty()) {
            String nameKey = normalizeNameKey(name);
            if (existingNames.contains(nameKey)) {
                return AnalyzedRow.duplicate(
                        row.rowNumber(),
                        null,
                        name,
                        "Producto sin código omitido: ya existe en el catálogo con el mismo nombre");
            }
            if (!seenNoCodeNamesInFile.add(nameKey)) {
                return AnalyzedRow.duplicate(
                        row.rowNumber(),
                        null,
                        name,
                        "Producto sin código repetido dentro del mismo archivo (fila omitida)");
            }
        }

        // Categoría
        String rawCategory = extractCleanText(row.cells().get(CanonicalColumn.CATEGORIA));
        String categoryDisplay = rawCategory.isEmpty() ? defaultCategory.getName() : rawCategory;
        String categoryKey = normalizeKey(categoryDisplay);
        boolean newCategory = !existingCategories.containsKey(categoryKey);
        if (categoryDisplay.length() > 100) {
            errors.add("La categoría excede 100 caracteres");
        } else if (newCategory) {
            notes.add("Se creará categoría nueva '" + categoryDisplay + "'");
        }

        // Unidad base
        String rawUnit = extractCleanText(row.cells().get(CanonicalColumn.UNIDAD_BASE));
        Unit baseUnit = defaultUnit;
        if (!rawUnit.isEmpty()) {
            baseUnit = resolveUnit(rawUnit, unitsByKey);
            if (baseUnit == null) {
                errors.add("Unidad base no reconocida: '" + rawUnit + "'");
            }
        }

        // Costo, margen, precio, oferta, stock mínimo, stock inicial
        BigDecimal costUsd = parseDecimalCell(
                row.cells().get(CanonicalColumn.COSTO_USD), "Costo USD", errors);
        BigDecimal markupPct = parseDecimalCell(
                row.cells().get(CanonicalColumn.MARGEN_PCT), "Margen %", errors);
        BigDecimal manualSalePrice = parseDecimalCell(
                row.cells().get(CanonicalColumn.PRECIO_VENTA_USD), "Precio venta USD", errors);
        BigDecimal offerUsd = parseDecimalCell(
                row.cells().get(CanonicalColumn.OFERTA_USD), "Oferta USD", errors);
        BigDecimal initialStock = parseDecimalCell(
                row.cells().get(CanonicalColumn.STOCK_INICIAL), "Stock inicial", errors);
        BigDecimal minimumStock = parseDecimalCell(
                row.cells().get(CanonicalColumn.STOCK_MINIMO), "Stock mínimo", errors);

        if (costUsd != null && costUsd.compareTo(BigDecimal.ZERO) < 0) {
            errors.add("El costo USD no puede ser negativo");
        }
        if (markupPct != null && markupPct.compareTo(BigDecimal.ZERO) < 0) {
            errors.add("El margen % no puede ser negativo");
        }
        if (manualSalePrice != null && manualSalePrice.compareTo(BigDecimal.ZERO) < 0) {
            errors.add("El precio de venta USD no puede ser negativo");
        }
        if (offerUsd != null && offerUsd.compareTo(BigDecimal.ZERO) <= 0) {
            errors.add("El precio de oferta USD debe ser mayor que cero");
        }
        if (initialStock != null && initialStock.compareTo(BigDecimal.ZERO) < 0) {
            errors.add("El stock inicial no puede ser negativo");
        }
        if (minimumStock != null && minimumStock.compareTo(BigDecimal.ZERO) < 0) {
            errors.add("El stock mínimo no puede ser negativo");
        }

        BigDecimal resolvedInitialStock = (initialStock != null ? initialStock : BigDecimal.ZERO)
                .setScale(4, RoundingMode.HALF_UP);
        if (baseUnit != null
                && resolvedInitialStock.compareTo(BigDecimal.ZERO) > 0
                && !baseUnit.isAllowsFraction()
                && resolvedInitialStock.stripTrailingZeros().scale() > 0) {
            errors.add("La unidad '" + baseUnit.getName() + "' no admite stock inicial fraccionado");
        }

        BigDecimal resolvedMinStock = (minimumStock != null ? minimumStock : DEFAULT_MINIMUM_STOCK)
                .setScale(4, RoundingMode.HALF_UP);
        if (baseUnit != null
                && !baseUnit.isAllowsFraction()
                && resolvedMinStock.stripTrailingZeros().scale() > 0) {
            errors.add("La unidad '" + baseUnit.getName() + "' no admite stock mínimo fraccionado");
        }

        PricingResult pricing = null;
        if (errors.isEmpty()) {
            try {
                PricingResult basePricing = pricingCalculator.calculate(
                        costUsd, markupPct, manualSalePrice, null, resolvedMinStock);
                BigDecimal effectiveOfferUsd = offerUsd;
                if (effectiveOfferUsd != null) {
                    if (pricingCalculator.isPricePending(basePricing.salePrice())) {
                        notes.add("Aviso: oferta $ omitida porque el precio de venta está pendiente");
                        effectiveOfferUsd = null;
                    } else if (effectiveOfferUsd.compareTo(basePricing.salePrice()) >= 0) {
                        notes.add("Aviso: oferta $ ("
                                + effectiveOfferUsd.stripTrailingZeros().toPlainString()
                                + ") omitida porque es mayor o igual al precio de venta ("
                                + basePricing.salePrice().stripTrailingZeros().toPlainString()
                                + ")");
                        effectiveOfferUsd = null;
                    }
                }
                pricing = effectiveOfferUsd != null
                        ? pricingCalculator.calculate(
                                costUsd, markupPct, manualSalePrice, effectiveOfferUsd, resolvedMinStock)
                        : basePricing;
            } catch (BusinessException ex) {
                errors.add(ex.getMessage());
            }
        }

        if (!errors.isEmpty()) {
            return new AnalyzedRow(
                    row.rowNumber(),
                    ImportPreviewRowStatus.ERROR,
                    rawCode,
                    rawCode == null,
                    name,
                    categoryDisplay,
                    categoryKey,
                    newCategory,
                    baseUnit,
                    costUsd != null ? costUsd.setScale(6, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP),
                    markupPct != null ? markupPct.setScale(4, RoundingMode.HALF_UP) : ProductPricingCalculator.DEFAULT_MARKUP_PCT,
                    manualSalePrice != null ? manualSalePrice.setScale(4, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP),
                    offerUsd,
                    resolvedInitialStock,
                    resolvedMinStock,
                    false,
                    errors);
        }

        boolean pricePending = pricingCalculator.isPricePending(pricing.salePrice());
        if (pricePending) {
            notes.add("Precio pendiente (configurar antes de vender en POS)");
        }
        if (rawCode == null) {
            notes.add("Se autogenerará código INT-XXXX");
        }
        if (resolvedInitialStock.compareTo(BigDecimal.ZERO) > 0) {
            notes.add("Generará entrada EXCEL_IMPORT de "
                    + resolvedInitialStock.stripTrailingZeros().toPlainString()
                    + " " + baseUnit.getAbbreviation());
        }

        return new AnalyzedRow(
                row.rowNumber(),
                pricePending ? ImportPreviewRowStatus.READY_PRICE_PENDING : ImportPreviewRowStatus.READY,
                rawCode,
                rawCode == null,
                name,
                categoryDisplay,
                categoryKey,
                newCategory,
                baseUnit,
                pricing.costBaseUsd(),
                pricing.markupPct(),
                pricing.salePrice(),
                pricing.offerPriceUsd(),
                resolvedInitialStock,
                pricing.minimumStock(),
                pricePending,
                notes);
    }

    private String extractCode(ParsedCell cell, List<String> errors) {
        if (cell == null || cell.isEmpty()) {
            return null;
        }
        if (cell.errorMessage() != null) {
            errors.add("Código: " + cell.errorMessage());
            return null;
        }
        String candidate = cell.numericText() != null && !cell.numericText().isBlank()
                ? cell.numericText()
                : cell.rawText();
        String trimmed = MULTI_SPACES.matcher(candidate.trim()).replaceAll(" ");
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.endsWith(".0")) {
            String withoutDotZero = trimmed.substring(0, trimmed.length() - 2);
            if (withoutDotZero.chars().allMatch(Character::isDigit)) {
                trimmed = withoutDotZero;
            }
        }
        String normalized = trimmed.toUpperCase(Locale.ROOT);
        if (normalized.length() > 64) {
            errors.add("El código excede 64 caracteres");
            return null;
        }
        return normalized;
    }

    private String extractCleanText(ParsedCell cell) {
        if (cell == null || cell.isEmpty()) {
            return "";
        }
        String text = cell.rawText() != null && !cell.rawText().isBlank()
                ? cell.rawText()
                : cell.numericText();
        return text == null ? "" : MULTI_SPACES.matcher(text.trim()).replaceAll(" ");
    }

    private BigDecimal parseDecimalCell(ParsedCell cell, String fieldLabel, List<String> errors) {
        if (cell == null || cell.isEmpty()) {
            return null;
        }
        if (cell.errorMessage() != null) {
            errors.add(fieldLabel + ": " + cell.errorMessage());
            return null;
        }
        String source = cell.numericText() != null && !cell.numericText().isBlank()
                ? cell.numericText()
                : cell.rawText();
        String cleaned = CURRENCY_STRIP.matcher(source).replaceAll("").trim();
        if (cleaned.isEmpty() || cleaned.equals("-") || cleaned.equals("—")) {
            return null;
        }
        cleaned = normalizeNumericString(cleaned);
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException ex) {
            errors.add(fieldLabel + " inválido: '" + source.trim() + "'");
            return null;
        }
    }

    private String normalizeNumericString(String value) {
        int lastComma = value.lastIndexOf(',');
        int lastDot = value.lastIndexOf('.');
        if (lastComma >= 0 && lastDot >= 0) {
            if (lastComma > lastDot) {
                return value.replace(".", "").replace(",", ".");
            }
            return value.replace(",", "");
        }
        if (lastComma >= 0) {
            int commaCount = (int) value.chars().filter(c -> c == ',').count();
            if (commaCount == 1) {
                return value.replace(',', '.');
            }
            return value.replace(",", "");
        }
        return value;
    }

    private Map<String, Unit> buildUnitLookup() {
        Map<String, Unit> map = new LinkedHashMap<>();
        for (Unit unit : unitRepository.findAllByOrderByNameAsc()) {
            map.put(normalizeKey(unit.getName()), unit);
            map.put(normalizeKey(unit.getAbbreviation()), unit);
        }
        return map;
    }

    private Unit resolveUnit(String rawUnit, Map<String, Unit> unitsByKey) {
        String key = normalizeKey(rawUnit);
        Unit direct = unitsByKey.get(key);
        if (direct != null) {
            return direct;
        }
        String aliasKey = UNIT_ALIASES.get(key);
        return aliasKey != null ? unitsByKey.get(aliasKey) : null;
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

    private static String normalizeKey(String value) {
        String decomposed = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD);
        String noAccents = DIACRITICS.matcher(decomposed).replaceAll("");
        return MULTI_SPACES.matcher(noAccents.trim().toLowerCase(Locale.ROOT)).replaceAll(" ");
    }

    private static String normalizeNameKey(String value) {
        return MULTI_SPACES.matcher((value == null ? "" : value).trim().toLowerCase(Locale.ROOT))
                .replaceAll(" ");
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() > max ? value.substring(0, max) : value;
    }

    private record AnalysisResult(
            ParsedImportFile parsed,
            List<AnalyzedRow> rows,
            int readyCount,
            int pricePendingCount,
            int skippedDuplicateCount,
            int errorCount,
            Map<String, Category> existingCategories,
            Map<String, String> newCategoriesByKey,
            List<String> newCategoriesDisplay) {}

    private record AnalyzedRow(
            int rowNumber,
            ImportPreviewRowStatus status,
            String rawCode,
            boolean autoGeneratedCode,
            String name,
            String categoryDisplay,
            String categoryKey,
            boolean newCategory,
            Unit baseUnit,
            BigDecimal costBaseUsd,
            BigDecimal markupPct,
            BigDecimal salePriceUsd,
            BigDecimal offerPriceUsd,
            BigDecimal initialStock,
            BigDecimal minimumStock,
            boolean pricePending,
            List<String> messages) {

        static AnalyzedRow duplicate(int rowNumber, String rawCode, String name, String reason) {
            return new AnalyzedRow(
                    rowNumber,
                    ImportPreviewRowStatus.SKIPPED_DUPLICATE,
                    rawCode,
                    rawCode == null,
                    name,
                    null,
                    null,
                    false,
                    null,
                    null,
                    null,
                    null,
                    null,
                    BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP),
                    DEFAULT_MINIMUM_STOCK,
                    false,
                    List.of(reason));
        }

        ImportPreviewRowResponse toPreviewResponse() {
            return new ImportPreviewRowResponse(
                    rowNumber,
                    status,
                    rawCode,
                    rawCode != null ? rawCode : "INT-XXXX",
                    autoGeneratedCode,
                    name,
                    categoryDisplay,
                    newCategory,
                    baseUnit != null ? baseUnit.getName() : null,
                    baseUnit != null ? baseUnit.getAbbreviation() : null,
                    costBaseUsd,
                    markupPct,
                    salePriceUsd,
                    offerPriceUsd,
                    initialStock,
                    minimumStock,
                    pricePending,
                    messages);
        }
    }
}
