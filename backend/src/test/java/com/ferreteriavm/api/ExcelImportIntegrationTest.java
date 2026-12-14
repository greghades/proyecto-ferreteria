package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferreteriavm.api.audit.AuditLog;
import com.ferreteriavm.api.audit.AuditLogRepository;
import com.ferreteriavm.api.catalog.CategoryRepository;
import com.ferreteriavm.api.catalog.Product;
import com.ferreteriavm.api.catalog.ProductRepository;
import com.ferreteriavm.api.importing.ImportBatchRepository;
import com.ferreteriavm.api.inventory.InventoryMovement;
import com.ferreteriavm.api.inventory.InventoryMovementRepository;
import com.ferreteriavm.api.inventory.MovementReferenceType;
import com.ferreteriavm.api.inventory.ProductStock;
import com.ferreteriavm.api.inventory.ProductStockRepository;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ExcelImportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductStockRepository productStockRepository;

    @Autowired
    private InventoryMovementRepository inventoryMovementRepository;

    @Autowired
    private ImportBatchRepository importBatchRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void templatesAndRbacAreEnforced() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        MvcResult xlsxRes = mockMvc.perform(get("/api/imports/template?format=xlsx")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"plantilla_productos_ferreteria_vm.xlsx\""))
                .andReturn();

        try (XSSFWorkbook wb = new XSSFWorkbook(
                new ByteArrayInputStream(xlsxRes.getResponse().getContentAsByteArray()))) {
            assertThat(wb.getSheetName(0)).isEqualTo("ventas");
            assertThat(wb.getSheetAt(0).getRow(0).getCell(0).getStringCellValue()).isEqualTo("codigo");
            assertThat(wb.getSheetAt(0).getRow(0).getCell(1).getStringCellValue()).isEqualTo("Productos");
            assertThat(wb.getSheetAt(0).getRow(0).getCell(4).getStringCellValue()).isEqualTo("venta bcv");
        }

        MvcResult csvRes = mockMvc.perform(get("/api/imports/template?format=csv")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"plantilla_productos_ferreteria_vm.csv\""))
                .andReturn();

        String csvContent = csvRes.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csvContent).contains("codigo,Productos,compra,oferta $,venta bcv");

        MockMultipartFile dummyCsv = new MockMultipartFile(
                "file", "test.csv", "text/csv", "nombre\nProducto X\n".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(get("/api/imports/template?format=xlsx")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/imports/preview").file(dummyCsv)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/imports/confirm").file(dummyCsv)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/imports/batches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void previewReadsClientStyleMultiSheetXlsxWithFormulasAndNumericCodesWithoutWritingDb() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        long initialProductCount = productRepository.count();
        long initialBatchCount = importBatchRepository.count();

        byte[] workbookBytes = buildClientStyleWorkbook();
        MockMultipartFile xlsxFile = new MockMultipartFile(
                "file",
                "ventas_2026_copia.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                workbookBytes);

        mockMvc.perform(multipart("/api/imports/preview").file(xlsxFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedSheet").value("ventas"))
                .andExpect(jsonPath("$.availableSheets[0]").value("Resumen"))
                .andExpect(jsonPath("$.availableSheets[1]").value("ventas"))
                .andExpect(jsonPath("$.headerRowNumber").value(2))
                .andExpect(jsonPath("$.totalRows").value(2))
                .andExpect(jsonPath("$.readyCount").value(1))
                .andExpect(jsonPath("$.pricePendingCount").value(1))
                .andExpect(jsonPath("$.rows[0].rawCode").value("10016"))
                .andExpect(jsonPath("$.rows[0].resolvedCodePreview").value("10016"))
                .andExpect(jsonPath("$.rows[0].costBaseUsd").value(2.0))
                .andExpect(jsonPath("$.rows[0].markupPct").value(40.0))
                .andExpect(jsonPath("$.rows[0].salePriceUsd").value(2.8))
                .andExpect(jsonPath("$.rows[0].offerPriceUsd").value(2.5))
                .andExpect(jsonPath("$.rows[0].minimumStock").value(5.0))
                .andExpect(jsonPath("$.rows[1].autoGeneratedCode").value(true))
                .andExpect(jsonPath("$.rows[1].pricePending").value(true));

        assertThat(productRepository.count()).isEqualTo(initialProductCount);
        assertThat(importBatchRepository.count()).isEqualTo(initialBatchCount);
    }

    @Test
    void multipleDailyImportsDeduplicateStrictlyAndMaintainFullTraceability() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");

        // Importación #1 (CSV con delimitador ';', BOM UTF-8, decimales latinos, nuevas categorías, duplicados y errores)
        String csv1 = "\uFEFFcodigo;nombre;categoria;unidad_base;costo_usd;margen_pct;precio_venta_usd;oferta_usd;stock_inicial;stock_minimo\r\n"
                + "IMP-001;Conductor importado #10;Material eléctrico;Metro;\"$ 1,00\";40;;1,30;12,5000;8\r\n"
                + ";Llave de paso  1/2;Grifería;;0;;;;0;\r\n"
                + "IMP-002;Pala cuadrada acero;Herramientas;UND;5,00;40;;;10;\r\n"
                + "imp-001;Conductor duplicado en archivo;Material eléctrico;Metro;2,00;;;;5;\r\n"
                + ";llave de paso 1/2;Grifería;;0;;;;;\r\n"
                + "IMP-ERR-1;Tornillo unidad invalida;General;Bulto;1,00;;;;5;\r\n"
                + "IMP-ERR-2;Tornillo fraccion invalida;General;UND;1,00;;;;1,5;\r\n"
                + "IMP-WARN-1;Oferta mayor que regular;General;UND;1,00;40;;1,50;2;\r\n";

        MockMultipartFile file1 = new MockMultipartFile(
                "file", "lote_manana.csv", "text/csv", csv1.getBytes(StandardCharsets.UTF_8));

        MvcResult confirm1Res = mockMvc.perform(multipart("/api/imports/confirm").file(file1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalRows").value(8))
                .andExpect(jsonPath("$.importedCount").value(4))
                .andExpect(jsonPath("$.pricePendingCount").value(1))
                .andExpect(jsonPath("$.skippedDuplicateCount").value(2))
                .andExpect(jsonPath("$.errorCount").value(2))
                .andExpect(jsonPath("$.categoriesCreatedCount").value(1))
                .andExpect(jsonPath("$.createdCategories[0]").value("Grifería"))
                .andReturn();

        JsonNode batch1Json = objectMapper.readTree(confirm1Res.getResponse().getContentAsString());
        long batch1Id = batch1Json.get("id").asLong();

        // Verificar categoría creada, productos, stocks y movimientos EXCEL_IMPORT vinculados al batch1Id
        assertThat(categoryRepository.findByNameIgnoreCase("Grifería")).isPresent();

        Product cable = productRepository.findByCodeIgnoreCase("IMP-001").orElseThrow();
        assertThat(cable.getSalePrice()).isEqualByComparingTo("1.4000");
        assertThat(cable.getOfferPriceUsd()).isEqualByComparingTo("1.3000");
        assertThat(cable.getMinimumStock()).isEqualByComparingTo("8.0000");

        ProductStock cableStock = productStockRepository.findByProductId(cable.getId()).orElseThrow();
        assertThat(cableStock.getQuantityBase()).isEqualByComparingTo("12.5000");

        List<InventoryMovement> allMovements = inventoryMovementRepository.findAll();
        List<InventoryMovement> batch1Movements = allMovements.stream()
                .filter(m -> m.getReferenceType() == MovementReferenceType.EXCEL_IMPORT
                        && Long.valueOf(batch1Id).equals(m.getReferenceId()))
                .toList();
        // Solo IMP-001 (12.5), IMP-002 (10) e IMP-WARN-1 (2) tenían stock inicial > 0; Llave de paso (stock 0) no genera movimiento
        assertThat(batch1Movements).hasSize(3);

        // Verificar que IMP-WARN-1 se importó omitiendo oferta $ >= regular sin bloquear la fila
        Product warnProd = productRepository.findByCodeIgnoreCase("IMP-WARN-1").orElseThrow();
        assertThat(warnProd.getSalePrice()).isEqualByComparingTo("1.4000");
        assertThat(warnProd.getOfferPriceUsd()).isNull();

        // Verificar auditoría del lote
        List<AuditLog> batchAudits = auditLogRepository
                .findByEntityTypeAndEntityIdOrderByCreatedAtDescIdDesc("IMPORT_BATCH", batch1Id);
        assertThat(batchAudits).hasSize(1);
        assertThat(batchAudits.get(0).getAction()).isEqualTo("EXCEL_IMPORT_CONFIRM");

        // Importación #2 (segundo lote diario): re-subida parcial con duplicado por código, duplicado sin código y 1 producto nuevo
        String csv2 = "codigo,nombre,categoria,unidad_base,costo_usd,stock_inicial\r\n"
                + "IMP-001,Conductor importado #10 intento sobrescribir,Material eléctrico,Metro,99.00,500\r\n"
                + ",LLAVE DE PASO 1/2,Grifería,,1.00,10\r\n"
                + "IMP-003,Cinta aislante negra,Material eléctrico,Rollo,0.80,20\r\n";

        MockMultipartFile file2 = new MockMultipartFile(
                "file", "lote_tarde.csv", "text/csv", csv2.getBytes(StandardCharsets.UTF_8));

        MvcResult confirm2Res = mockMvc.perform(multipart("/api/imports/confirm").file(file2)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.importedCount").value(1))
                .andExpect(jsonPath("$.skippedDuplicateCount").value(2))
                .andExpect(jsonPath("$.errorCount").value(0))
                .andReturn();

        long batch2Id = objectMapper
                .readTree(confirm2Res.getResponse().getContentAsString())
                .get("id")
                .asLong();

        // Confirmar que IMP-001 NO fue sobrescrito ni alterado su stock
        Product cableAfterBatch2 = productRepository.findByCodeIgnoreCase("IMP-001").orElseThrow();
        assertThat(cableAfterBatch2.getReferenceUnitCostBaseUsd()).isEqualByComparingTo("1.000000");
        ProductStock cableStockAfterBatch2 = productStockRepository.findByProductId(cable.getId()).orElseThrow();
        assertThat(cableStockAfterBatch2.getQuantityBase()).isEqualByComparingTo("12.5000");

        // Confirmar que IMP-003 se creó con stock mínimo default 5.0000 y movimiento vinculado a batch2Id
        Product cinta = productRepository.findByCodeIgnoreCase("IMP-003").orElseThrow();
        assertThat(cinta.getMinimumStock()).isEqualByComparingTo("5.0000");
        assertThat(productStockRepository.findByProductId(cinta.getId()).orElseThrow().getQuantityBase())
                .isEqualByComparingTo("20.0000");

        // Importación #3 (todo duplicado -> debe rechazarse con 400 Bad Request)
        String csvAllDup = "codigo,nombre\r\nIMP-001,Duplicado\r\n";
        MockMultipartFile file3 = new MockMultipartFile(
                "file", "solo_duplicados.csv", "text/csv", csvAllDup.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/imports/confirm").file(file3)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // Historial y detalle de lotes
        mockMvc.perform(get("/api/imports/batches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(batch2Id))
                .andExpect(jsonPath("$[1].id").value(batch1Id));

        mockMvc.perform(get("/api/imports/batches/" + batch1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(8))
                .andExpect(jsonPath("$.items[0].status").value("IMPORTED"))
                .andExpect(jsonPath("$.items[0].resolvedCode").value("IMP-001"))
                .andExpect(jsonPath("$.items[3].status").value("SKIPPED_DUPLICATE"))
                .andExpect(jsonPath("$.items[5].status").value("ERROR"));
    }

    private byte[] buildClientStyleWorkbook() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet summary = wb.createSheet("Resumen");
            summary.createRow(0).createCell(0).setCellValue("Portada del archivo");

            Sheet ventas = wb.createSheet("ventas");
            ventas.createRow(0).createCell(0).setCellValue("LISTA DE PRECIOS 2026");

            Row header = ventas.createRow(1);
            header.createCell(0).setCellValue("cod");
            header.createCell(1).setCellValue("Productos");
            header.createCell(2).setCellValue("compra");
            header.createCell(3).setCellValue("utilidad");
            header.createCell(4).setCellValue("venta bcv");
            header.createCell(5).setCellValue("oferta $");
            header.createCell(6).setCellValue("bcv dia");
            header.createCell(7).setCellValue("bcv $");
            header.createCell(8).setCellValue("total bs");
            header.createCell(9).setCellValue("venta en $");
            header.createCell(10).setCellValue("total $ bcv");

            Row row1 = ventas.createRow(2);
            row1.createCell(0).setCellValue(10016);
            row1.createCell(1).setCellValue("Manguera 1/2 pulgada");
            row1.createCell(2).setCellValue(2.0);
            row1.createCell(3).setCellValue(0.8);
            row1.createCell(4).setCellFormula("C3+D3");
            row1.createCell(5).setCellValue(2.5);
            row1.createCell(6).setCellValue(60.0);
            row1.createCell(7).setCellValue(168.0);
            row1.createCell(8).setCellValue(168.0);
            row1.createCell(9).setCellValue(2.5);
            row1.createCell(10).setCellValue(2.8);

            // Fila separadora vacía en índice 3
            ventas.createRow(3);

            Row row2 = ventas.createRow(4);
            row2.createCell(1).setCellValue("Tornillo sin codigo ni precio");
            row2.createCell(2).setCellValue(0);

            wb.write(out);
            return out.toByteArray();
        }
    }

    @Test
    void rejectsDecimalStockMinimoForNonFractionableUnitAndAcceptsForLitro() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        String csv = "codigo,nombre,categoria,unidad_base,costo_usd,stock_inicial,stock_minimo\r\n"
                + "GAL-MIN-ERR,Pintura Galon Error Minimo,Pinturas,GAL,10.00,2,1.5\r\n"
                + "LIT-MIN-OK,Thinner Litro Valido,Pinturas,L,4.00,5.5,2.5\r\n";

        MockMultipartFile file = new MockMultipartFile(
                "file", "stock_minimo.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/imports/preview").file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(2))
                .andExpect(jsonPath("$.errorCount").value(1))
                .andExpect(jsonPath("$.readyCount").value(1))
                .andExpect(jsonPath("$.rows[0].status").value("ERROR"))
                .andExpect(jsonPath("$.rows[1].status").value("READY"));
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
