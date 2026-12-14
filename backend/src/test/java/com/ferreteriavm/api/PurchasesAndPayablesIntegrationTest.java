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
import com.ferreteriavm.api.ap.AccountPayableRepository;
import com.ferreteriavm.api.ap.AccountPayableStatus;
import com.ferreteriavm.api.catalog.Category;
import com.ferreteriavm.api.catalog.CategoryRepository;
import com.ferreteriavm.api.catalog.Product;
import com.ferreteriavm.api.catalog.ProductRepository;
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
class PurchasesAndPayablesIntegrationTest {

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
    private AccountPayableRepository accountPayableRepository;

    @Test
    void fullSuppliersPurchasesWorkflowInventoryUpdatePayablesAlertsAndRbac() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        // 1. OPERATOR bloqueado (403 Forbidden) en todos los endpoints de proveedores, compras y CxP
        mockMvc.perform(get("/api/suppliers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/purchases")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/accounts-payable")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());

        // Tasa determinística 60.0000
        mockMvc.perform(post("/api/exchange-rates/manual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rateVesPerUsd": 60.0000,
                                  "reason": "Tasa base test Compras"
                                }
                                """))
                .andExpect(status().isCreated());

        MvcResult pmResult = mockMvc.perform(get("/api/payment-methods")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, Long> methodIdsByName = new HashMap<>();
        for (JsonNode node : objectMapper.readTree(pmResult.getResponse().getContentAsString())) {
            methodIdsByName.put(node.get("name").asText(), node.get("id").asLong());
        }
        long zelleId = methodIdsByName.get("Zelle");
        long efectivoUsdId = methodIdsByName.get("Efectivo USD");
        long puntoVentaId = methodIdsByName.get("Punto de Venta");

        // 2. CRUD Proveedores
        MvcResult supRes = mockMvc.perform(post("/api/suppliers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Distribuidora Ferretera C.A.",
                                  "documentId": "J-98765432-1",
                                  "contactName": "Carlos Pérez",
                                  "phone": "0412-5550000"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Distribuidora Ferretera C.A."))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        long supplierId = objectMapper.readTree(supRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/suppliers/" + supplierId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Distribuidora Ferretera C.A.",
                                  "documentId": "J-98765432-1",
                                  "contactName": "Carlos Pérez",
                                  "phone": "0412-9998888"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("0412-9998888"));

        // Producto de prueba: cost = 10.00, margin = 40%, salePrice = 14.00, stock inicial = 0
        Category general = categoryRepository.findByNameIgnoreCase("General").orElseThrow();
        Unit unidad = unitRepository.findByNameIgnoreCase("Unidad").orElseThrow();

        MvcResult prodRes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "sku": "CMP-PROD-01",
                                  "name": "Esmeril Angular 4.5",
                                  "costBaseUsd": 10.000000,
                                  "marginPct": 40.0000,
                                  "salePrice": 14.0000,
                                  "minStockBase": 2.0000
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long productId = objectMapper.readTree(prodRes.getResponse().getContentAsString()).get("id").asLong();

        // 3. Rechazar compra CREDIT sin fecha de vencimiento
        mockMvc.perform(post("/api/purchases")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "supplierId": %d,
                                  "supplierReference": "FAC-SIN-FECHA",
                                  "currency": "USD",
                                  "paymentCondition": "CREDIT",
                                  "updateCatalogCost": false,
                                  "confirmImmediately": true,
                                  "items": [
                                    { "productId": %d, "quantity": 1, "unitCost": 12.00 }
                                  ]
                                }
                                """.formatted(supplierId, productId)))
                .andExpect(status().isBadRequest());

        // 4. Crear compra en borrador (DRAFT): NO modifica stock ni crea CxP
        LocalDate dueSoonDate = LocalDate.now().plusDays(3);
        MvcResult draftRes = mockMvc.perform(post("/api/purchases")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "supplierId": %d,
                                  "supplierReference": "FAC-001",
                                  "currency": "USD",
                                  "paymentCondition": "CREDIT",
                                  "updateCatalogCost": true,
                                  "dueDate": "%s",
                                  "confirmImmediately": false,
                                  "items": [
                                    { "productId": %d, "quantity": 10, "unitCost": 12.00 }
                                  ]
                                }
                                """.formatted(supplierId, dueSoonDate, productId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.purchaseStatus").value("DRAFT"))
                .andExpect(jsonPath("$.totalAmountUsd").value(120.0))
                .andReturn();
        long draftPurchaseId =
                objectMapper.readTree(draftRes.getResponse().getContentAsString()).get("id").asLong();

        ProductStock stockWhileDraft = productStockRepository.findById(productId).orElseThrow();
        assertThat(stockWhileDraft.getQuantityBase()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(accountPayableRepository.findByPurchaseId(draftPurchaseId)).isEmpty();

        // 4. Confirmar borrador: incrementa stock a 10, actualiza costo a 12.000000 y precio a 16.8000, crea CxP
        mockMvc.perform(post("/api/purchases/" + draftPurchaseId + "/confirm")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchaseStatus").value("CONFIRMED"));

        assertThat(productStockRepository.findById(productId).orElseThrow().getQuantityBase())
                .isEqualByComparingTo(new BigDecimal("10.0000"));
        Product updatedProd = productRepository.findById(productId).orElseThrow();
        assertThat(updatedProd.getReferenceUnitCostBaseUsd())
                .isEqualByComparingTo(new BigDecimal("12.000000"));
        assertThat(updatedProd.getSalePrice()).isEqualByComparingTo(new BigDecimal("16.8000"));

        long apId = accountPayableRepository.findByPurchaseId(draftPurchaseId).orElseThrow().getId();

        // 5. Verificar alerta dueSoon = true
        mockMvc.perform(get("/api/accounts-payable?dueSoonOnly=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].dueSoon").value(true))
                .andExpect(jsonPath("$[0].overdue").value(false));

        // 6. Bloqueo de mezcla de monedas en abonos (VES sobre deuda USD)
        mockMvc.perform(post("/api/accounts-payable/" + apId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "paymentMethodId": %d, "amount": 100.00 }
                                """.formatted(puntoVentaId)))
                .andExpect(status().isBadRequest());

        // 7. Abono parcial (50 USD -> PARTIALLY_PAID) y bloqueo de anulación con pagos
        mockMvc.perform(post("/api/accounts-payable/" + apId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "paymentMethodId": %d, "amount": 50.00, "reference": "Z-100" }
                                """.formatted(zelleId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.outstandingAmount").value(70.0));

        mockMvc.perform(post("/api/purchases/" + draftPurchaseId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "reason": "Intento anulación con pago" }
                                """))
                .andExpect(status().isBadRequest());

        // Liquidación total (70 USD -> PAID)
        mockMvc.perform(post("/api/accounts-payable/" + apId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "paymentMethodId": %d, "amount": 70.00 }
                                """.formatted(efectivoUsdId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.outstandingAmount").value(0.0));

        // 8. Compra confirmada vencida sin pagos: overdue = true, y anulación exitosa revierte stock
        LocalDate overdueDate = LocalDate.now().minusDays(2);
        MvcResult overduePurchaseRes = mockMvc.perform(post("/api/purchases")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "supplierId": %d,
                                  "supplierReference": "FAC-002",
                                  "currency": "USD",
                                  "paymentCondition": "CREDIT",
                                  "updateCatalogCost": false,
                                  "dueDate": "%s",
                                  "confirmImmediately": true,
                                  "items": [
                                    { "productId": %d, "quantity": 5, "unitCost": 12.00 }
                                  ]
                                }
                                """.formatted(supplierId, overdueDate, productId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.purchaseStatus").value("CONFIRMED"))
                .andReturn();
        long overduePurchaseId =
                objectMapper.readTree(overduePurchaseRes.getResponse().getContentAsString()).get("id").asLong();

        assertThat(productStockRepository.findById(productId).orElseThrow().getQuantityBase())
                .isEqualByComparingTo(new BigDecimal("15.0000"));

        mockMvc.perform(get("/api/accounts-payable?overdueOnly=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].overdue").value(true));

        mockMvc.perform(post("/api/purchases/" + overduePurchaseId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "reason": "Devolución total al proveedor" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchaseStatus").value("CANCELLED"));

        assertThat(productStockRepository.findById(productId).orElseThrow().getQuantityBase())
                .isEqualByComparingTo(new BigDecimal("10.0000"));
        assertThat(accountPayableRepository.findByPurchaseId(overduePurchaseId).orElseThrow().getStatus())
                .isEqualTo(AccountPayableStatus.CANCELLED);

        // Desactivar proveedor funciona para ADMIN
        mockMvc.perform(patch("/api/suppliers/" + supplierId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "active": false }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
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
