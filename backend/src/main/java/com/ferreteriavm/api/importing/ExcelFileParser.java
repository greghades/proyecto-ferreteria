package com.ferreteriavm.api.importing;

import com.ferreteriavm.api.common.BusinessException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.CellValue;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class ExcelFileParser {

    public enum CanonicalColumn {
        CODIGO("codigo"),
        NOMBRE("nombre"),
        CATEGORIA("categoria"),
        UNIDAD_BASE("unidad_base"),
        COSTO_USD("costo_usd"),
        MARGEN_PCT("margen_pct"),
        PRECIO_VENTA_USD("precio_venta_usd"),
        OFERTA_USD("oferta_usd"),
        STOCK_INICIAL("stock_inicial"),
        STOCK_MINIMO("stock_minimo");

        private final String key;

        CanonicalColumn(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    public record ParsedCell(String rawText, String numericText, String errorMessage) {
        public static final ParsedCell EMPTY = new ParsedCell("", "", null);

        public boolean isEmpty() {
            return (rawText == null || rawText.isBlank())
                    && (numericText == null || numericText.isBlank())
                    && (errorMessage == null || errorMessage.isBlank());
        }
    }

    public record ParsedRow(int rowNumber, Map<CanonicalColumn, ParsedCell> cells) {}

    public record ParsedImportFile(
            String fileName,
            String selectedSheet,
            List<String> availableSheets,
            int headerRowNumber,
            Map<String, String> detectedColumns,
            List<ParsedRow> rows) {}

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_HEADER_CHARS = Pattern.compile("[^a-z0-9$%]+");
    private static final List<String> PREFERRED_SHEET_NAMES =
            List.of("ventas", "plantilla", "productos", "catalogo");
    private static final Map<String, CanonicalColumn> HEADER_ALIASES = buildHeaderAliases();

    public ParsedImportFile parse(MultipartFile file, String requestedSheetName) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Debes seleccionar un archivo .xlsx o .csv no vacío");
        }
        String fileName = file.getOriginalFilename() != null && !file.getOriginalFilename().isBlank()
                ? file.getOriginalFilename().trim()
                : "importacion.xlsx";
        String lower = fileName.toLowerCase(Locale.ROOT);

        if (lower.endsWith(".csv")) {
            return parseCsv(file, fileName);
        }
        if (lower.endsWith(".xlsx")) {
            return parseXlsx(file, fileName, requestedSheetName);
        }
        throw new BusinessException("Formato no soportado. Sube un archivo .xlsx o .csv");
    }

    private ParsedImportFile parseCsv(MultipartFile file, String fileName) {
        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new BusinessException("No se pudo leer el archivo CSV");
        }
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }
        if (content.isBlank()) {
            throw new BusinessException("El archivo CSV está vacío");
        }

        List<String> lines = splitCsvLines(content);
        if (lines.isEmpty()) {
            throw new BusinessException("El archivo CSV no contiene filas");
        }

        char delimiter = detectCsvDelimiter(lines.get(0));
        List<List<String>> table = new ArrayList<>();
        for (String line : lines) {
            List<String> cells = parseCsvLine(line, delimiter);
            table.add(cells);
        }

        HeaderMatch header = findHeaderInMatrix(table);
        if (header == null) {
            throw new BusinessException(
                    "No se encontró la columna obligatoria 'nombre' (o 'producto') en las primeras filas del CSV");
        }

        List<ParsedRow> rows = new ArrayList<>();
        for (int r = header.headerIndex() + 1; r < table.size(); r++) {
            List<String> rowCells = table.get(r);
            Map<CanonicalColumn, ParsedCell> mapped = new EnumMap<>(CanonicalColumn.class);
            boolean anyNonEmpty = false;
            for (Map.Entry<Integer, CanonicalColumn> entry : header.columnByIndex().entrySet()) {
                int colIdx = entry.getKey();
                String val = colIdx < rowCells.size() ? rowCells.get(colIdx).trim() : "";
                if (!val.isEmpty()) {
                    anyNonEmpty = true;
                }
                mapped.put(entry.getValue(), new ParsedCell(val, val, null));
            }
            if (anyNonEmpty) {
                rows.add(new ParsedRow(r + 1, mapped));
            }
        }

        return new ParsedImportFile(
                fileName,
                "CSV",
                List.of("CSV"),
                header.headerIndex() + 1,
                header.detectedColumns(),
                rows);
    }

    private ParsedImportFile parseXlsx(
            MultipartFile file, String fileName, String requestedSheetName) {
        try (InputStream in = file.getInputStream();
                XSSFWorkbook workbook = new XSSFWorkbook(in)) {
            int sheetCount = workbook.getNumberOfSheets();
            if (sheetCount == 0) {
                throw new BusinessException("El archivo Excel no contiene hojas");
            }

            List<String> availableSheets = new ArrayList<>();
            for (int i = 0; i < sheetCount; i++) {
                availableSheets.add(workbook.getSheetName(i));
            }

            SheetSelection selection = selectSheet(workbook, availableSheets, requestedSheetName);
            Sheet sheet = selection.sheet();
            HeaderMatch header = selection.header();
            if (header == null) {
                throw new BusinessException(
                        "No se encontró la columna obligatoria 'nombre' (o 'producto') en la hoja '"
                                + sheet.getSheetName()
                                + "'");
            }

            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            DataFormatter dataFormatter = new DataFormatter(Locale.US);

            List<ParsedRow> rows = new ArrayList<>();
            int lastRow = sheet.getLastRowNum();
            for (int r = header.headerIndex() + 1; r <= lastRow; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                Map<CanonicalColumn, ParsedCell> mapped = new EnumMap<>(CanonicalColumn.class);
                boolean anyNonEmpty = false;
                for (Map.Entry<Integer, CanonicalColumn> entry : header.columnByIndex().entrySet()) {
                    Cell cell = row.getCell(entry.getKey());
                    ParsedCell parsedCell = extractXlsxCell(cell, evaluator, dataFormatter);
                    if (!parsedCell.isEmpty()) {
                        anyNonEmpty = true;
                    }
                    mapped.put(entry.getValue(), parsedCell);
                }
                if (anyNonEmpty) {
                    rows.add(new ParsedRow(r + 1, mapped));
                }
            }

            return new ParsedImportFile(
                    fileName,
                    sheet.getSheetName(),
                    availableSheets,
                    header.headerIndex() + 1,
                    header.detectedColumns(),
                    rows);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException("No se pudo procesar el archivo .xlsx: " + ex.getMessage());
        }
    }

    private SheetSelection selectSheet(
            XSSFWorkbook workbook, List<String> availableSheets, String requestedSheetName) {
        if (requestedSheetName != null && !requestedSheetName.isBlank()) {
            for (int i = 0; i < availableSheets.size(); i++) {
                if (availableSheets.get(i).equalsIgnoreCase(requestedSheetName.trim())) {
                    Sheet sheet = workbook.getSheetAt(i);
                    return new SheetSelection(sheet, findHeaderInSheet(sheet));
                }
            }
            throw new BusinessException("La hoja '" + requestedSheetName + "' no existe en el archivo");
        }

        for (String preferred : PREFERRED_SHEET_NAMES) {
            for (int i = 0; i < availableSheets.size(); i++) {
                if (normalizeHeader(availableSheets.get(i)).equals(preferred)) {
                    Sheet sheet = workbook.getSheetAt(i);
                    HeaderMatch match = findHeaderInSheet(sheet);
                    if (match != null) {
                        return new SheetSelection(sheet, match);
                    }
                }
            }
        }

        for (int i = 0; i < availableSheets.size(); i++) {
            Sheet sheet = workbook.getSheetAt(i);
            HeaderMatch match = findHeaderInSheet(sheet);
            if (match != null) {
                return new SheetSelection(sheet, match);
            }
        }

        Sheet first = workbook.getSheetAt(0);
        return new SheetSelection(first, null);
    }

    private HeaderMatch findHeaderInSheet(Sheet sheet) {
        int limit = Math.min(9, Math.max(0, sheet.getLastRowNum()));
        DataFormatter formatter = new DataFormatter(Locale.US);
        List<List<String>> sampleRows = new ArrayList<>();
        List<Integer> originalRowIndices = new ArrayList<>();
        for (int r = 0; r <= limit; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            short lastCell = row.getLastCellNum();
            if (lastCell <= 0) {
                continue;
            }
            List<String> values = new ArrayList<>();
            for (int c = 0; c < lastCell; c++) {
                Cell cell = row.getCell(c);
                values.add(cell == null ? "" : formatter.formatCellValue(cell).trim());
            }
            sampleRows.add(values);
            originalRowIndices.add(r);
        }

        HeaderMatch best = findHeaderInMatrix(sampleRows);
        if (best == null) {
            return null;
        }
        return new HeaderMatch(
                originalRowIndices.get(best.headerIndex()),
                best.columnByIndex(),
                best.detectedColumns());
    }

    private HeaderMatch findHeaderInMatrix(List<List<String>> rows) {
        int scanLimit = Math.min(10, rows.size());
        HeaderMatch fallbackSingleCol = null;

        for (int r = 0; r < scanLimit; r++) {
            List<String> row = rows.get(r);
            Map<Integer, CanonicalColumn> byIdx = new LinkedHashMap<>();
            Map<String, String> detected = new LinkedHashMap<>();
            for (int c = 0; c < row.size(); c++) {
                String rawHeader = row.get(c);
                if (rawHeader == null || rawHeader.isBlank()) {
                    continue;
                }
                CanonicalColumn canonical = HEADER_ALIASES.get(normalizeHeader(rawHeader));
                if (canonical != null && !detected.containsKey(canonical.key())) {
                    byIdx.put(c, canonical);
                    detected.put(canonical.key(), rawHeader.trim());
                }
            }
            if (detected.containsKey(CanonicalColumn.NOMBRE.key())) {
                HeaderMatch candidate = new HeaderMatch(r, byIdx, detected);
                if (detected.size() >= 2) {
                    return candidate;
                }
                if (fallbackSingleCol == null) {
                    fallbackSingleCol = candidate;
                }
            }
        }
        return fallbackSingleCol;
    }

    private ParsedCell extractXlsxCell(
            Cell cell, FormulaEvaluator evaluator, DataFormatter dataFormatter) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return ParsedCell.EMPTY;
        }

        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            try {
                CellValue evaluated = evaluator.evaluate(cell);
                if (evaluated == null) {
                    return ParsedCell.EMPTY;
                }
                return switch (evaluated.getCellType()) {
                    case STRING -> {
                        String text = evaluated.getStringValue() != null
                                ? evaluated.getStringValue().trim()
                                : "";
                        yield new ParsedCell(text, text, null);
                    }
                    case NUMERIC -> {
                        String exact = NumberToTextConverter.toText(evaluated.getNumberValue());
                        yield new ParsedCell(exact, exact, null);
                    }
                    case BOOLEAN -> {
                        String text = String.valueOf(evaluated.getBooleanValue());
                        yield new ParsedCell(text, text, null);
                    }
                    case ERROR -> new ParsedCell("", "", "Error en fórmula Excel");
                    default -> ParsedCell.EMPTY;
                };
            } catch (Exception ex) {
                // Fallback al valor cacheado cuando la fórmula referencia otro libro/hoja
                CellType cachedType = cell.getCachedFormulaResultType();
                if (cachedType == CellType.NUMERIC) {
                    String exact = NumberToTextConverter.toText(cell.getNumericCellValue());
                    return new ParsedCell(exact, exact, null);
                }
                if (cachedType == CellType.STRING) {
                    String text = cell.getStringCellValue() != null
                            ? cell.getStringCellValue().trim()
                            : "";
                    return new ParsedCell(text, text, null);
                }
                return new ParsedCell("", "", "No se pudo evaluar la fórmula de la celda");
            }
        }

        return switch (type) {
            case STRING -> {
                String text = cell.getStringCellValue() != null
                        ? cell.getStringCellValue().trim()
                        : "";
                yield new ParsedCell(text, text, null);
            }
            case NUMERIC -> {
                String exact = NumberToTextConverter.toText(cell.getNumericCellValue());
                String formatted = dataFormatter.formatCellValue(cell).trim();
                yield new ParsedCell(formatted.isEmpty() ? exact : formatted, exact, null);
            }
            case BOOLEAN -> {
                String text = String.valueOf(cell.getBooleanCellValue());
                yield new ParsedCell(text, text, null);
            }
            case ERROR -> new ParsedCell("", "", "Celda con valor de error Excel");
            default -> ParsedCell.EMPTY;
        };
    }

    private static String normalizeHeader(String raw) {
        String decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD);
        String noAccents = DIACRITICS.matcher(decomposed).replaceAll("");
        String lower = noAccents.toLowerCase(Locale.ROOT);
        return NON_HEADER_CHARS.matcher(lower).replaceAll(" ").trim();
    }

    private static List<String> splitCsvLines(String content) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
                current.append(ch);
            } else if ((ch == '\n' || ch == '\r') && !inQuotes) {
                if (ch == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                String line = current.toString();
                if (!line.isBlank()) {
                    lines.add(line);
                }
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        String last = current.toString();
        if (!last.isBlank()) {
            lines.add(last);
        }
        return lines;
    }

    private static char detectCsvDelimiter(String headerLine) {
        int semicolons = 0;
        int commas = 0;
        boolean inQuotes = false;
        for (int i = 0; i < headerLine.length(); i++) {
            char ch = headerLine.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                if (ch == ';') semicolons++;
                if (ch == ',') commas++;
            }
        }
        return semicolons > commas ? ';' : ',';
    }

    private static List<String> parseCsvLine(String line, char delimiter) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == delimiter && !inQuotes) {
                result.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        result.add(current.toString());
        return result;
    }

    private static Map<String, CanonicalColumn> buildHeaderAliases() {
        Map<String, CanonicalColumn> map = new LinkedHashMap<>();
        registerAliases(map, CanonicalColumn.CODIGO,
                "codigo", "cod", "sku", "ref", "referencia", "codigo producto", "cod producto");
        registerAliases(map, CanonicalColumn.NOMBRE,
                "nombre", "producto", "productos", "descripcion", "articulo", "item", "nombre producto");
        registerAliases(map, CanonicalColumn.CATEGORIA,
                "categoria", "rubro", "linea", "departamento", "grupo", "familia");
        registerAliases(map, CanonicalColumn.UNIDAD_BASE,
                "unidad base", "unidad", "und", "medida", "u m", "um");
        registerAliases(map, CanonicalColumn.COSTO_USD,
                "costo usd", "costo", "compra", "costo compra", "costo base", "costo base usd", "precio compra");
        registerAliases(map, CanonicalColumn.MARGEN_PCT,
                "margen pct", "margen", "margen %", "porcentaje margen", "% margen");
        registerAliases(map, CanonicalColumn.PRECIO_VENTA_USD,
                "precio venta usd", "precio venta", "venta bcv", "venta usd", "precio usd", "precio");
        registerAliases(map, CanonicalColumn.OFERTA_USD,
                "oferta usd", "oferta $", "oferta", "precio oferta", "precio oferta usd", "divisas");
        registerAliases(map, CanonicalColumn.STOCK_INICIAL,
                "stock inicial", "stock", "existencia", "existencias", "cantidad", "inventario");
        registerAliases(map, CanonicalColumn.STOCK_MINIMO,
                "stock minimo", "min stock", "minimo", "stock min");
        return map;
    }

    private static void registerAliases(
            Map<String, CanonicalColumn> map, CanonicalColumn column, String... aliases) {
        for (String alias : aliases) {
            map.put(normalizeHeader(alias), column);
        }
    }

    private record HeaderMatch(
            int headerIndex,
            Map<Integer, CanonicalColumn> columnByIndex,
            Map<String, String> detectedColumns) {}

    private record SheetSelection(Sheet sheet, HeaderMatch header) {}
}
