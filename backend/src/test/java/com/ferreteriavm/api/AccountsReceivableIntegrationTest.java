package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferreteriavm.api.ar.AccountReceivableRepository;
import com.ferreteriavm.api.ar.AccountReceivableStatus;
import com.ferreteriavm.api.catalog.Category;
import com.ferreteriavm.api.catalog.CategoryRepository;
import com.ferreteriavm.api.catalog.Unit;
import com.ferreteriavm.api.catalog.UnitRepository;
import com.ferreteriavm.api.inventory.ProductStock;
import com.ferreteriavm.api.inventory.ProductStockRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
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
class AccountsReceivableIntegrationTest {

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
    private AccountReceivableRepository accountReceivableRepository;

    @Test
    void fullCustomersCreditSalesPaymentsCurrencyLockCancellationAndCashSummary() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        // Tasa determinística 60.0000 VES/USD
        mockMvc.perform(post("/api/exchange-rates/manual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rateVesPerUsd": 60.0000,
                                  "reason": "Tasa base test CxC"
                                }
                                """))
                .andExpect(status().isCreated());

        // Métodos de pago
        MvcResult pmResult = mockMvc.perform(get("/api/payment-methods")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, Long> methodIdsByName = new HashMap<>();
        for (JsonNode node : objectMapper.readTree(pmResult.getResponse().getContentAsString())) {
            methodIdsByName.put(node.get("name").asText(), node.get("id").asLong());
        }
        long efectivoUsdId = methodIdsByName.get("Efectivo USD");
        long puntoVentaId = methodIdsByName.get("Punto de Venta");
        long transferenciaVesId = methodIdsByName.get("Transferencia VES");

        // Producto de prueba: salePrice = 10.00, offerPriceUsd = 8.00, stock = 30
        Category general = categoryRepository.findByNameIgnoreCase("General").orElseThrow();
        Unit unidad = unitRepository.findByNameIgnoreCase("Unidad").orElseThrow();

        MvcResult prodRes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "sku": "CXC-PROD-01",
                                  "name": "Taladro Percutor",
                                  "costBaseUsd": 6.000000,
                                  "marginPct": 66.6667,
                                  "salePrice": 10.0000,
                                  "offerPriceUsd": 8.0000,
                                  "minStockBase": 2.0000
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long productId = objectMapper.readTree(prodRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": %d,
                                  "movementType": "ENTRY",
                                  "quantity": 30.0000,
                                  "reason": "Stock inicial test CxC"
                                }
                                """.formatted(productId)))
                .andExpect(status().isCreated());

        // 1. CRUD Clientes (OPERATOR crea, busca y edita; solo ADMIN cambia status)
        MvcResult custRes = mockMvc.perform(post("/api/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Constructora Los Andes C.A.",
                                  "documentId": "J-12345678-9",
                                  "phone": "0414-1234567"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Constructora Los Andes C.A."))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        long customerId = objectMapper.readTree(custRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/customers?q=Andes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(put("/api/customers/" + customerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Constructora Los Andes C.A.",
                                  "documentId": "J-12345678-9",
                                  "phone": "0414-9999999",
                                  "address": "Av. Principal"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("0414-9999999"));

        // OPERATOR no puede desactivar cliente
        mockMvc.perform(patch("/api/customers/" + customerId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "active": false }
                                """))
                .andExpect(status().isForbidden());

        // 2. Rechazos de venta CREDIT inválida (sin cliente, MIXED, o con pagos iniciales)
        mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentCondition": "CREDIT",
                                  "currency": "USD",
                                  "items": [{ "productId": %d, "quantity": 1 }]
                                }
                                """.formatted(productId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentCondition": "CREDIT",
                                  "customerId": %d,
                                  "currency": "MIXED",
                                  "items": [{ "productId": %d, "quantity": 1 }]
                                }
                                """.formatted(customerId, productId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentCondition": "CREDIT",
                                  "customerId": %d,
                                  "currency": "USD",
                                  "items": [{ "productId": %d, "quantity": 1 }],
                                  "payments": [{ "paymentMethodId": %d, "amount": 8.00 }]
                                }
                                """.formatted(customerId, productId, efectivoUsdId)))
                .andExpect(status().isBadRequest());

        // 3. Venta CREDIT en USD aplica offerPriceUsd (2 * 8.00 = 16.00 USD)
        MvcResult creditUsdSaleRes = mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentCondition": "CREDIT",
                                  "customerId": %d,
                                  "currency": "USD",
                                  "dueDate": "%s",
                                  "items": [{ "productId": %d, "quantity": 2 }]
                                }
                                """.formatted(customerId, LocalDate.now().plusDays(7), productId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentCondition").value("CREDIT"))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.totalAmountUsd").value(16.0))
                .andExpect(jsonPath("$.customerName").value("Constructora Los Andes C.A."))
                .andReturn();
        long creditUsdSaleId =
                objectMapper.readTree(creditUsdSaleRes.getResponse().getContentAsString()).get("id").asLong();

        // 4. Venta CREDIT en VES NO aplica oferta (2 * 10.00 * 60.00 = 1200.00 VES)
        MvcResult creditVesSaleRes = mockMvc.perform(post("/api/sales")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentCondition": "CREDIT",
                                  "customerId": %d,
                                  "currency": "VES",
                                  "items": [{ "productId": %d, "quantity": 2 }]
                                }
                                """.formatted(customerId, productId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentCondition").value("CREDIT"))
                .andExpect(jsonPath("$.currency").value("VES"))
                .andExpect(jsonPath("$.totalAmountUsd").value(20.0))
                .andExpect(jsonPath("$.totalOriginalAmount").value(1200.0))
                .andReturn();
        long creditVesSaleId =
                objectMapper.readTree(creditVesSaleRes.getResponse().getContentAsString()).get("id").asLong();

        // Stock quedó en 30 - 2 - 2 = 26
        ProductStock stockAfterSales = productStockRepository.findById(productId).orElseThrow();
        assertThat(stockAfterSales.getQuantityBase()).isEqualByComparingTo(new BigDecimal("26.0000"));

        long arUsdId = accountReceivableRepository.findBySaleId(creditUsdSaleId).orElseThrow().getId();
        long arVesId = accountReceivableRepository.findBySaleId(creditVesSaleId).orElseThrow().getId();

        // 5. Bloqueo estricto de mezcla de monedas en abonos (método USD sobre deuda VES)
        mockMvc.perform(post("/api/accounts-receivable/" + arVesId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentMethodId": %d,
                                  "amount": 5.00
                                }
                                """.formatted(efectivoUsdId)))
                .andExpect(status().isBadRequest());

        // 6. Rechazo de abono mayor al saldo pendiente
        mockMvc.perform(post("/api/accounts-receivable/" + arVesId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentMethodId": %d,
                                  "amount": 1300.00
                                }
                                """.formatted(puntoVentaId)))
                .andExpect(status().isBadRequest());

        // 7. Abono parcial (500 VES -> PARTIALLY_PAID, saldo 700 VES)
        mockMvc.perform(post("/api/accounts-receivable/" + arVesId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentMethodId": %d,
                                  "amount": 500.00,
                                  "reference": "PV-001"
                                }
                                """.formatted(puntoVentaId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.outstandingAmount").value(700.0))
                .andExpect(jsonPath("$.payments", hasSize(1)));

        // Bloqueo de anulación de venta con abonos
        mockMvc.perform(post("/api/sales/" + creditVesSaleId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "reason": "Intento anulación con abono" }
                                """))
                .andExpect(status().isBadRequest());

        // 8. Liquidación total (700 VES -> PAID, saldo 0)
        mockMvc.perform(post("/api/accounts-receivable/" + arVesId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentMethodId": %d,
                                  "amount": 700.00,
                                  "reference": "TRF-002"
                                }
                                """.formatted(transferenciaVesId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.outstandingAmount").value(0.0))
                .andExpect(jsonPath("$.payments", hasSize(2)));

        // Rechazo de abono sobre cuenta ya pagada
        mockMvc.perform(post("/api/accounts-receivable/" + arVesId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentMethodId": %d,
                                  "amount": 10.00
                                }
                                """.formatted(puntoVentaId)))
                .andExpect(status().isBadRequest());

        // 9. Anulación exitosa de venta CREDIT sin abonos (USD): restaura stock a 28 y cancela CxC
        mockMvc.perform(post("/api/sales/" + creditUsdSaleId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "reason": "Cliente desistió antes de abonar" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saleStatus").value("CANCELLED"));

        assertThat(accountReceivableRepository.findById(arUsdId).orElseThrow().getStatus())
                .isEqualTo(AccountReceivableStatus.CANCELLED);
        assertThat(productStockRepository.findById(productId).orElseThrow().getQuantityBase())
                .isEqualByComparingTo(new BigDecimal("28.0000"));

        // 10. Resumen Diario de Caja consolida las cobranzas de CxC
        mockMvc.perform(get("/api/cash-summary?date=" + LocalDate.now())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectionsCount").value(2))
                .andExpect(jsonPath("$.collectionsCollectedVes").value(1200.0))
                .andExpect(jsonPath("$.totalCollectedVes").value(1200.0))
                .andExpect(jsonPath("$.totalCollectedReferenceUsd").value(20.0));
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
