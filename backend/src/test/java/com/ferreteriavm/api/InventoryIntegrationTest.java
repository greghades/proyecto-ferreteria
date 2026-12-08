package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferreteriavm.api.audit.AuditLog;
import com.ferreteriavm.api.audit.AuditLogRepository;
import com.ferreteriavm.api.catalog.Category;
import com.ferreteriavm.api.catalog.CategoryRepository;
import com.ferreteriavm.api.catalog.Unit;
import com.ferreteriavm.api.catalog.UnitRepository;
import com.ferreteriavm.api.inventory.ProductStock;
import com.ferreteriavm.api.inventory.ProductStockRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class InventoryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UnitRepository unitRepository;

    @Autowired
    private ProductStockRepository productStockRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void fullInventoryLifecycleConversionValidationLowStockKardexAndRbac() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        Category general = categoryRepository.findByNameIgnoreCase("General").orElseThrow();
        Category electrico =
                categoryRepository.findByNameIgnoreCase("Material eléctrico").orElseThrow();
        Unit unidad = unitRepository.findByNameIgnoreCase("Unidad").orElseThrow();
        Unit metro = unitRepository.findByNameIgnoreCase("Metro").orElseThrow();
        Unit caja = unitRepository.findByNameIgnoreCase("Caja").orElseThrow();

        // 1. Crear producto no fraccionable (UND) con presentación Caja (100 UND) y producto fraccionable (m)
        MvcResult screwRes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "INV-TORN-01",
                                  "name": "Tornillo Hexagonal 1/4",
                                  "referenceUnitCostBaseUsd": 0.100000,
                                  "minimumStock": 50
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currentStock").value(0.0))
                .andExpect(jsonPath("$.lowStock").value(true))
                .andReturn();
        long screwId = objectMapper
                .readTree(screwRes.getResponse().getContentAsString())
                .get("id")
                .asLong();

        MvcResult boxAdded = mockMvc.perform(post("/api/products/" + screwId + "/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "unitId": %d,
                                  "conversionFactorToBase": 100.0000,
                                  "canPurchase": true,
                                  "canSell": true,
                                  "allowsFraction": false
                                }
                                """.formatted(caja.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long boxUnitId = objectMapper
                .readTree(boxAdded.getResponse().getContentAsString())
                .get("units")
                .get(0)
                .get("id")
                .asLong();

        MvcResult cableRes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "INV-CAB-01",
                                  "name": "Conductor Duplex #14",
                                  "referenceUnitCostBaseUsd": 0.500000,
                                  "minimumStock": 20
                                }
                                """.formatted(electrico.getId(), metro.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currentStock").value(0.0))
                .andReturn();
        long cableId = objectMapper
                .readTree(cableRes.getResponse().getContentAsString())
                .get("id")
                .asLong();

        // Inicialización en 0.0000 sin movimientos ficticios
        ProductStock initialScrewStock = productStockRepository.findByProductId(screwId).orElseThrow();
        assertThat(initialScrewStock.getQuantityBase()).isEqualByComparingTo("0.0000");
        mockMvc.perform(get("/api/inventory/movements?productId=" + screwId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 2. Bloqueo RBAC estricto a OPERATOR
        mockMvc.perform(get("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/inventory/low-stock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ENTRY",
                                  "quantity": 10,
                                  "reason": "Intento operador"
                                }
                                """.formatted(screwId)))
                .andExpect(status().isForbidden());

        // 3. Validaciones de allows_fraction y motivo
        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ENTRY",
                                  "quantity": 1.5,
                                  "reason": "Fracción inválida UND"
                                }
                                """.formatted(screwId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ENTRY",
                                  "productUnitId": %d,
                                  "quantity": 1.5,
                                  "reason": "Fracción inválida CAJ"
                                }
                                """.formatted(screwId, boxUnitId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ENTRY",
                                  "quantity": 5,
                                  "reason": "   "
                                }
                                """.formatted(screwId)))
                .andExpect(status().isBadRequest());

        // 4. Entrada en presentación Caja (2 * 100 = 200.0000 UND)
        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ENTRY",
                                  "productUnitId": %d,
                                  "quantity": 2,
                                  "reason": "Conteo físico inicial"
                                }
                                """.formatted(screwId, boxUnitId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.movementType").value("ENTRY"))
                .andExpect(jsonPath("$.referenceType").value("MANUAL"))
                .andExpect(jsonPath("$.quantityBefore").value(0.0))
                .andExpect(jsonPath("$.quantityBaseSigned").value(200.0))
                .andExpect(jsonPath("$.quantityAfter").value(200.0));

        // 5. Entrada fraccionada válida en Metro (12.7500 m)
        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ENTRY",
                                  "quantity": 12.7500,
                                  "reason": "Ingreso rollo parcial"
                                }
                                """.formatted(cableId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantityBaseSigned").value(12.75))
                .andExpect(jsonPath("$.quantityAfter").value(12.75));

        // 6. Bloqueo de salida que excede stock (12.75 m disponibles, intenta sacar 15 m)
        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "EXIT",
                                  "quantity": 15,
                                  "reason": "Merma excesiva"
                                }
                                """.formatted(cableId)))
                .andExpect(status().isBadRequest());

        ProductStock cableAfterFailedExit = productStockRepository.findByProductId(cableId).orElseThrow();
        assertThat(cableAfterFailedExit.getQuantityBase()).isEqualByComparingTo("12.7500");

        // 7. Salida exacta a 0.0000 válida y ajuste por conteo físico (200 -> 185 = -15)
        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "EXIT",
                                  "quantity": 12.75,
                                  "reason": "Daño en punta"
                                }
                                """.formatted(cableId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantityBaseSigned").value(-12.75))
                .andExpect(jsonPath("$.quantityAfter").value(0.0));

        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ADJUSTMENT",
                                  "quantity": 185,
                                  "reason": "Conteo físico: merma detectada"
                                }
                                """.formatted(screwId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.movementType").value("ADJUSTMENT"))
                .andExpect(jsonPath("$.quantityBefore").value(200.0))
                .andExpect(jsonPath("$.quantityBaseSigned").value(-15.0))
                .andExpect(jsonPath("$.quantityAfter").value(185.0));

        // Ajuste sin variación, negativo o con presentación debe fallar 400
        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ADJUSTMENT",
                                  "quantity": 185,
                                  "reason": "Sin cambios"
                                }
                                """.formatted(screwId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ADJUSTMENT",
                                  "quantity": -1,
                                  "reason": "Negativo"
                                }
                                """.formatted(screwId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ADJUSTMENT",
                                  "productUnitId": %d,
                                  "quantity": 2,
                                  "reason": "Con presentación"
                                }
                                """.formatted(screwId, boxUnitId)))
                .andExpect(status().isBadRequest());

        // 8. Auditoría en audit_logs
        List<AuditLog> stockAudits = auditLogRepository
                .findByEntityTypeAndEntityIdOrderByCreatedAtDescIdDesc("PRODUCT_STOCK", screwId);
        assertThat(stockAudits).hasSize(2);
        assertThat(stockAudits.get(0).getAction()).isEqualTo("MANUAL_ADJUSTMENT");
        assertThat(stockAudits.get(1).getAction()).isEqualTo("MANUAL_ENTRY");

        // 9. Consulta de Kardex filtrable y alertas de stock bajo
        mockMvc.perform(get("/api/inventory/movements?q=Tornillo&movementType=ADJUSTMENT&referenceType=MANUAL")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productCode").value("INV-TORN-01"))
                .andExpect(jsonPath("$[0].quantityBaseSigned").value(-15.0));

        mockMvc.perform(get("/api/inventory/low-stock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].productCode", hasItem("INV-CAB-01")))
                .andExpect(jsonPath("$[*].productCode", not(hasItem("INV-TORN-01"))));

        mockMvc.perform(get("/api/products?lowStock=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", hasItem("INV-CAB-01")))
                .andExpect(jsonPath("$[*].code", not(hasItem("INV-TORN-01"))));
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
