package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferreteriavm.api.audit.AuditLog;
import com.ferreteriavm.api.audit.AuditLogRepository;
import com.ferreteriavm.api.catalog.Category;
import com.ferreteriavm.api.catalog.CategoryRepository;
import com.ferreteriavm.api.catalog.ProductRepository;
import com.ferreteriavm.api.catalog.Unit;
import com.ferreteriavm.api.catalog.UnitRepository;
import com.ferreteriavm.api.inventory.InventoryMovement;
import com.ferreteriavm.api.inventory.InventoryMovementRepository;
import com.ferreteriavm.api.inventory.MovementReferenceType;
import com.ferreteriavm.api.inventory.MovementType;
import com.ferreteriavm.api.inventory.ProductStock;
import com.ferreteriavm.api.inventory.ProductStockRepository;
import com.ferreteriavm.api.sales.SaleRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
class PosCashSalesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UnitRepository unitRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductStockRepository productStockRepository;

    @Autowired
    private InventoryMovementRepository inventoryMovementRepository;

    @Autowired
    private SaleRepository saleRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void fullPosCashSalesOfferMixedPaymentsNegotiationCancellationAndDailySummary() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        // Establecer tasa fija 60.0000 para cálculos determinísticos
        mockMvc.perform(post("/api/exchange-rates/manual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rateVesPerUsd": 60.0000,
                                  "reason": "Tasa base test POS"
                                }
                                """))
                .andExpect(status().isCreated());

        // 1. Consulta de los 6 métodos de pago activos para OPERATOR
        MvcResult pmResult = mockMvc.perform(get("/api/payment-methods")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andReturn();
        Map<String, Long> methodIdsByName = new HashMap<>();
        for (JsonNode node : objectMapper.readTree(pmResult.getResponse().getContentAsString())) {
            methodIdsByName.put(node.get("name").asText(), node.get("id").asLong());
        }
        long efectivoUsdId = methodIdsByName.get("Efectivo USD");
        long zelleId = methodIdsByName.get("Zelle");
        long puntoVentaId = methodIdsByName.get("Punto de Venta");

        // Preparar productos:
        // A: con precio regular 16.90, oferta 15.00, costo 10.00, presentación Caja (12 UND), stock 50
        // B: precio pendiente (salePrice = 0)
        Category general = categoryRepository.findByNameIgnoreCase("General").orElseThrow();
        Unit unidad = unitRepository.findByNameIgnoreCase("Unidad").orElseThrow();
        Unit caja = unitRepository.findByNameIgnoreCase("Caja").orElseThrow();

        MvcResult prodARes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "POS-PROD-A",
                                  "name": "Taladro Percutor",
                                  "referenceUnitCostBaseUsd": 10.000000,
                                  "salePrice": 16.9000,
                                  "offerPriceUsd": 15.0000,
                                  "minimumStock": 5
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode prodAJson = objectMapper.readTree(prodARes.getResponse().getContentAsString());
        long prodAId = prodAJson.get("id").asLong();

        // Agregar presentación vendible Caja = 12 UND
        MvcResult unitRes = mockMvc.perform(post("/api/products/" + prodAId + "/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "unitId": %d,
                                  "conversionFactorToBase": 12.0000,
                                  "canPurchase": true,
                                  "canSell": true,
                                  "allowsFraction": false
                                }
                                """.formatted(caja.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long cajaUnitId = objectMapper.readTree(unitRes.getResponse().getContentAsString()).get("id").asLong();

        // Cargar stock inicial de 50 UND para prodA
        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ENTRY",
                                  "quantity": 50,
                                  "reason": "Stock inicial test POS"
                                }
                                """.formatted(prodAId)))
                .andExpect(status().isCreated());

        // Producto B con Precio pendiente (salePrice = 0)
        MvcResult prodBRes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "POS-PROD-B",
                                  "name": "Producto Sin Precio",
                                  "referenceUnitCostBaseUsd": 0.000000,
                                  "minimumStock": 0
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pricePending").value(true))
                .andReturn();
        long prodBId = objectMapper.readTree(prodBRes.getResponse().getContentAsString()).get("id").asLong();

        // 2. Bloqueo de producto con Precio pendiente
        mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productId": %d, "quantity": 1}],
                                  "payments": [{"paymentMethodId": %d, "amount": 10.0000}]
                                }
                                """.formatted(prodBId, efectivoUsdId)))
                .andExpect(status().isBadRequest());

        // 3. Bloqueo de fracción inválida (1.5 en unidad que no permite fracciones)
        mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productId": %d, "quantity": 1.5}],
                                  "payments": [{"paymentMethodId": %d, "amount": 30.0000}]
                                }
                                """.formatted(prodAId, efectivoUsdId)))
                .andExpect(status().isBadRequest());

        // 4. Rechazo por stock insuficiente sin dejar registros parciales (rollback completo)
        long salesBeforeFailed = saleRepository.count();
        mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productId": %d, "quantity": 100}],
                                  "payments": [{"paymentMethodId": %d, "amount": 2000.0000}]
                                }
                                """.formatted(prodAId, efectivoUsdId)))
                .andExpect(status().isBadRequest());
        assertThat(saleRepository.count()).isEqualTo(salesBeforeFailed);
        ProductStock stockAfterFail = productStockRepository.findByProductId(prodAId).orElseThrow();
        assertThat(stockAfterFail.getQuantityBase()).isEqualByComparingTo("50.0000");

        // 5. OPERATOR intenta negociar precio -> 403 Forbidden
        mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productId": %d, "quantity": 1, "negotiatedUnitPriceUsd": 14.0000}],
                                  "payments": [{"paymentMethodId": %d, "amount": 14.0000}]
                                }
                                """.formatted(prodAId, efectivoUsdId)))
                .andExpect(status().isForbidden());

        // 6. Venta 100% USD por OPERATOR -> aplica offerPriceUsd (15.0000) y descuenta 2 UND (stock -> 48)
        MvcResult usdSaleRes = mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productId": %d, "quantity": 2}],
                                  "payments": [{"paymentMethodId": %d, "amount": 30.0000, "reference": "Z-1001"}]
                                }
                                """.formatted(prodAId, zelleId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.receiptNumber", org.hamcrest.Matchers.matchesPattern("^VTA-\\d{6}$")))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.totalAmountUsd").value(30.0))
                .andExpect(jsonPath("$.items[0].catalogUnitPrice").value(15.0))
                .andExpect(jsonPath("$.items[0].offerApplied").value(true))
                .andExpect(jsonPath("$.items[0].historicalUnitCostBaseUsd").value(nullValue()))
                .andExpect(jsonPath("$.items[0].effectiveMarkupPct").value(nullValue()))
                .andReturn();
        long usdSaleId = objectMapper.readTree(usdSaleRes.getResponse().getContentAsString()).get("id").asLong();
        assertThat(productStockRepository.findByProductId(prodAId).orElseThrow().getQuantityBase())
                .isEqualByComparingTo("48.0000");

        // 7. Venta MIXED (Efectivo USD + Punto de Venta VES) usando presentación Caja (12 UND) -> NO aplica oferta (usa 16.90 * 12 = 202.80)
        // Pago: 100 USD + 6168 VES (6168 / 60 = 102.80 USD) -> total 202.80 USD, stock 48 - 12 = 36
        MvcResult mixedSaleRes = mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productId": %d, "productUnitId": %d, "quantity": 1}],
                                  "payments": [
                                    {"paymentMethodId": %d, "amount": 100.0000},
                                    {"paymentMethodId": %d, "amount": 6168.0000, "reference": "POS-8821"}
                                  ]
                                }
                                """.formatted(prodAId, cajaUnitId, efectivoUsdId, puntoVentaId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("MIXED"))
                .andExpect(jsonPath("$.totalAmountUsd").value(202.8))
                .andExpect(jsonPath("$.items[0].conversionFactorSnapshot").value(12.0))
                .andExpect(jsonPath("$.items[0].quantityBase").value(12.0))
                .andExpect(jsonPath("$.items[0].catalogUnitPrice").value(202.8))
                .andExpect(jsonPath("$.items[0].offerApplied").value(false))
                .andReturn();
        long mixedSaleId = objectMapper.readTree(mixedSaleRes.getResponse().getContentAsString()).get("id").asLong();
        assertThat(productStockRepository.findByProductId(prodAId).orElseThrow().getQuantityBase())
                .isEqualByComparingTo("36.0000");

        // 8. ADMIN negocia precio especial (14.0000) en venta VES -> no altera catálogo, guarda authorizedByUsername
        MvcResult adminSaleRes = mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [{"productId": %d, "quantity": 1, "negotiatedUnitPriceUsd": 14.0000}],
                                  "payments": [{"paymentMethodId": %d, "amount": 840.0000}]
                                }
                                """.formatted(prodAId, puntoVentaId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("VES"))
                .andExpect(jsonPath("$.totalAmountUsd").value(14.0))
                .andExpect(jsonPath("$.items[0].catalogUnitPrice").value(16.9))
                .andExpect(jsonPath("$.items[0].negotiatedUnitPrice").value(14.0))
                .andExpect(jsonPath("$.items[0].effectiveUnitPrice").value(14.0))
                .andExpect(jsonPath("$.items[0].authorizedByUsername").value("admin"))
                .andExpect(jsonPath("$.items[0].historicalUnitCostBaseUsd").value(10.0))
                .andExpect(jsonPath("$.items[0].effectiveMarkupPct").value(40.0))
                .andReturn();
        long adminSaleId = objectMapper.readTree(adminSaleRes.getResponse().getContentAsString()).get("id").asLong();
        assertThat(productRepository.findById(prodAId).orElseThrow().getSalePrice())
                .isEqualByComparingTo("16.9000");
        assertThat(productStockRepository.findByProductId(prodAId).orElseThrow().getQuantityBase())
                .isEqualByComparingTo("35.0000");

        // 9. OPERATOR consulta GET /api/sales/{id} y no ve costos ni márgenes
        mockMvc.perform(get("/api/sales/" + adminSaleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].historicalUnitCostBaseUsd").value(nullValue()))
                .andExpect(jsonPath("$.items[0].effectiveMarkupPct").value(nullValue()));

        // 10. OPERATOR intenta anular -> 403 Forbidden; ADMIN con motivo vacío -> 400; ADMIN anula venta 100% USD -> devuelve stock (+2 -> 37)
        mockMvc.perform(post("/api/sales/" + usdSaleId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Intento operador"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/sales/" + usdSaleId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "   "}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/sales/" + usdSaleId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Error de facturación en mostrador"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saleStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Error de facturación en mostrador"));

        assertThat(productStockRepository.findByProductId(prodAId).orElseThrow().getQuantityBase())
                .isEqualByComparingTo("37.0000");
        List<InventoryMovement> movements = inventoryMovementRepository.findAll();
        assertThat(movements).anyMatch(m ->
                m.getProduct().getId().equals(prodAId)
                        && m.getMovementType() == MovementType.ENTRY
                        && m.getReferenceType() == MovementReferenceType.CANCELLATION
                        && m.getReferenceId().equals(usdSaleId)
                        && m.getQuantityBaseSigned().compareTo(new BigDecimal("2.0000")) == 0);

        // No se puede anular dos veces
        mockMvc.perform(post("/api/sales/" + usdSaleId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Segundo intento"}
                                """))
                .andExpect(status().isBadRequest());

        // 11. Inmutabilidad histórica al cambiar tasa de cambio y precio en catálogo
        mockMvc.perform(post("/api/exchange-rates/manual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rateVesPerUsd": 95.0000,
                                  "reason": "Cambio de tasa posterior"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/products/" + prodAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "POS-PROD-A",
                                  "name": "Taladro Percutor",
                                  "referenceUnitCostBaseUsd": 15.000000,
                                  "salePrice": 25.0000,
                                  "offerPriceUsd": 22.0000,
                                  "minimumStock": 5
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/sales/" + mixedSaleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exchangeRateValue").value(60.0))
                .andExpect(jsonPath("$.totalAmountUsd").value(202.8))
                .andExpect(jsonPath("$.items[0].catalogUnitPrice").value(202.8));

        // 12. Resumen Diario de Caja: 403 para OPERATOR, consolidado exacto e inmutable para ADMIN
        mockMvc.perform(get("/api/cash-summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());

        String today = LocalDate.now().toString();
        mockMvc.perform(get("/api/cash-summary?date=" + today)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(today))
                .andExpect(jsonPath("$.confirmedSalesCount").value(2))
                .andExpect(jsonPath("$.cancelledSalesCount").value(1))
                .andExpect(jsonPath("$.totalSalesUsd").value(216.8))
                .andExpect(jsonPath("$.totalCollectedUsd").value(100.0))
                .andExpect(jsonPath("$.totalCollectedVes").value(7008.0))
                .andExpect(jsonPath("$.byPaymentMethod", hasSize(6)));

        // Verificar auditoría
        List<AuditLog> logs = auditLogRepository.findAll();
        assertThat(logs).anyMatch(l -> "SALE".equals(l.getEntityType()) && "CREATE_CASH_SALE".equals(l.getAction()));
        assertThat(logs).anyMatch(l -> "SALE".equals(l.getEntityType()) && "CANCEL_SALE".equals(l.getAction()));
    }

    @Test
    void rejectsDecimalQuantityForGalonInSale() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        Category general = categoryRepository.findByNameIgnoreCase("General").orElseThrow();
        Unit galon = unitRepository.findByNameIgnoreCase("Galón").orElseThrow();

        MvcResult prodRes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "POS-GAL-01",
                                  "name": "Pintura Acrílica Galón",
                                  "referenceUnitCostBaseUsd": 15.000000,
                                  "salePrice": 21.0000,
                                  "minimumStock": 2
                                }
                                """.formatted(general.getId(), galon.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long galonProdId = objectMapper.readTree(prodRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ENTRY",
                                  "quantity": 5,
                                  "reason": "Stock inicial galones"
                                }
                                """.formatted(galonProdId)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    {
                                      "productId": %d,
                                      "quantity": 1.37
                                    }
                                  ],
                                  "payments": [
                                    {
                                      "paymentMethod": "USD_CASH",
                                      "currency": "USD",
                                      "amount": 28.77
                                    }
                                  ]
                                }
                                """.formatted(galonProdId)))
                .andExpect(status().isBadRequest());
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "password": "%s"
                                }
                                """.formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
