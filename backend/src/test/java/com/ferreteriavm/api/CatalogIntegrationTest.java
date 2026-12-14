package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.ferreteriavm.api.catalog.Unit;
import com.ferreteriavm.api.catalog.UnitRepository;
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
class CatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UnitRepository unitRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void seedsAreLoadedAndAuthenticatedUsersCanReadMasterData() throws Exception {
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        mockMvc.perform(get("/api/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThanOrEqualTo(6)))
                .andExpect(jsonPath("$[*].name", hasItem("General")))
                .andExpect(jsonPath("$[*].name", hasItem("Tornillería")));

        mockMvc.perform(get("/api/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThanOrEqualTo(7)))
                .andExpect(jsonPath("$[*].abbreviation", hasItem("UND")))
                .andExpect(jsonPath("$[*].abbreviation", hasItem("m")))
                .andExpect(jsonPath("$[*].abbreviation", hasItem("kg")));
    }

    @Test
    void adminCanManageCategoriesAndUnitsWhileDuplicatesAndOperatorAreRejected() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        mockMvc.perform(post("/api/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Cerrajeria\",\"description\":\"Cerraduras y llaves\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Cerrajeria"));

        mockMvc.perform(post("/api/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"cerrajeria\",\"description\":\"Duplicada\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bloqueada\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Mililitro\",\"abbreviation\":\"mL\",\"allowsFraction\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.abbreviation").value("mL"))
                .andExpect(jsonPath("$.allowsFraction").value(true));

        mockMvc.perform(get("/api/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.abbreviation=='GAL')].allowsFraction").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.abbreviation=='L')].allowsFraction").value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.abbreviation=='1/4 GAL')].allowsFraction").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.abbreviation=='CUN')].allowsFraction").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.abbreviation=='SAC')].allowsFraction").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.abbreviation=='PAR')].allowsFraction").value(hasItem(false)));

        mockMvc.perform(post("/api/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Docena\",\"abbreviation\":\"DOC\",\"allowsFraction\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void productLifecyclePricingManualOverridePendingOfferUnitsSearchAndRbac() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        Category general = categoryRepository.findByNameIgnoreCase("General").orElseThrow();
        Category electrico =
                categoryRepository.findByNameIgnoreCase("Material eléctrico").orElseThrow();
        Unit unidad = unitRepository.findByNameIgnoreCase("Unidad").orElseThrow();
        Unit metro = unitRepository.findByNameIgnoreCase("Metro").orElseThrow();
        Unit rollo = unitRepository.findByNameIgnoreCase("Rollo").orElseThrow();

        // 1. Alta con código manual y cálculo 6 decimales + margen 40%
        MvcResult manualRes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "algx800",
                                  "name": "Cable THW #12",
                                  "referenceUnitCostBaseUsd": 1.234567,
                                  "offerPriceUsd": 1.5000,
                                  "minimumStock": 25
                                }
                                """.formatted(electrico.getId(), metro.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("ALGX800"))
                .andExpect(jsonPath("$.markupPct").value(40.0))
                .andExpect(jsonPath("$.salePrice").value(1.7284))
                .andExpect(jsonPath("$.salePriceVes").value(103.704))
                .andExpect(jsonPath("$.offerPriceUsd").value(1.5))
                .andExpect(jsonPath("$.offerPriceVes").doesNotExist())
                .andExpect(jsonPath("$.pricePending").value(false))
                .andExpect(jsonPath("$.currentStock").value(0.0))
                .andExpect(jsonPath("$.lowStock").value(true))
                .andReturn();

        long cableId = objectMapper
                .readTree(manualRes.getResponse().getContentAsString())
                .get("id")
                .asLong();

        List<AuditLog> createAudits = auditLogRepository
                .findByEntityTypeAndEntityIdOrderByCreatedAtDescIdDesc("PRODUCT", cableId);
        assertThat(createAudits).hasSize(1);
        assertThat(createAudits.get(0).getAction()).isEqualTo("CREATE");

        // 2. Código duplicado -> 409 Conflict
        mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "ALGX800",
                                  "name": "Duplicado"
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isConflict());

        // 2b. Oferta USD mayor o igual al precio regular -> 400 Bad Request
        mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "BAD-OFFER",
                                  "name": "Oferta invalida",
                                  "salePrice": 10.0000,
                                  "offerPriceUsd": 10.0000
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isBadRequest());

        // 3. Alta sin código (autogeneración INT-XXXX) y precio pendiente (costo 0)
        MvcResult autoRes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "",
                                  "name": "Tornillo drywall 1 pulgada"
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(startsWith("INT-")))
                .andExpect(jsonPath("$.salePrice").value(0.0))
                .andExpect(jsonPath("$.pricePending").value(true))
                .andReturn();

        JsonNode autoJson = objectMapper.readTree(autoRes.getResponse().getContentAsString());
        long autoProductId = autoJson.get("id").asLong();
        String autoCode = autoJson.get("code").asText();

        // 4. Edición con precio manual explícito sin sobrescribir markupPct
        mockMvc.perform(put("/api/products/" + autoProductId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "code": "%s",
                                  "name": "Tornillo drywall 1 pulgada",
                                  "referenceUnitCostBaseUsd": 10.000000,
                                  "markupPct": 40.0000,
                                  "salePrice": 15.0000,
                                  "minimumStock": 50
                                }
                                """.formatted(general.getId(), unidad.getId(), autoCode)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markupPct").value(40.0))
                .andExpect(jsonPath("$.salePrice").value(15.0))
                .andExpect(jsonPath("$.effectiveMarkupPct").value(50.0))
                .andExpect(jsonPath("$.pricePending").value(false));

        // 5. Presentaciones (product_units): alta válida, rechazo <= 0, rechazo duplicado
        MvcResult unitAdded = mockMvc.perform(post("/api/products/" + cableId + "/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "unitId": %d,
                                  "conversionFactorToBase": 100.0000,
                                  "canPurchase": true,
                                  "canSell": true
                                }
                                """.formatted(rollo.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.units.length()").value(1))
                .andExpect(jsonPath("$.units[0].conversionFactorToBase").value(100.0))
                .andReturn();

        long productUnitId = objectMapper
                .readTree(unitAdded.getResponse().getContentAsString())
                .get("units")
                .get(0)
                .get("id")
                .asLong();

        mockMvc.perform(post("/api/products/" + cableId + "/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "unitId": %d,
                                  "conversionFactorToBase": 0
                                }
                                """.formatted(unidad.getId())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/products/" + cableId + "/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "unitId": %d,
                                  "conversionFactorToBase": 50.0000
                                }
                                """.formatted(rollo.getId())))
                .andExpect(status().isConflict());

        // 6. Buscador rápido y ocultamiento estricto de costos/márgenes al OPERATOR
        mockMvc.perform(get("/api/products?q=cable")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].code").value("ALGX800"))
                .andExpect(jsonPath("$[0].salePrice").value(1.7284))
                .andExpect(jsonPath("$[0].currentStock").value(0.0))
                .andExpect(jsonPath("$[0].lowStock").value(true))
                .andExpect(jsonPath("$[0].referenceUnitCostBaseUsd").value(nullValue()))
                .andExpect(jsonPath("$[0].markupPct").value(nullValue()))
                .andExpect(jsonPath("$[0].effectiveMarkupPct").value(nullValue()));

        mockMvc.perform(get("/api/products?lowStock=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", hasItem("ALGX800")))
                .andExpect(jsonPath("$[0].referenceUnitCostBaseUsd").value(nullValue()));

        mockMvc.perform(get("/api/products/" + cableId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStock").value(0.0))
                .andExpect(jsonPath("$.lowStock").value(true))
                .andExpect(jsonPath("$.referenceUnitCostBaseUsd").value(nullValue()))
                .andExpect(jsonPath("$.markupPct").value(nullValue()))
                .andExpect(jsonPath("$.effectiveMarkupPct").value(nullValue()));

        // 7. Bloqueo de mutaciones a OPERATOR (403 Forbidden)
        mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "name": "No permitido"
                                }
                                """.formatted(general.getId(), unidad.getId())))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/products/" + cableId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":false}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/products/" + cableId + "/units/" + productUnitId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isForbidden());

        // 8. Admin puede eliminar presentación y desactivar producto
        mockMvc.perform(delete("/api/products/" + cableId + "/units/" + productUnitId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(patch("/api/products/" + cableId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void strictFractionCongruenceAcrossUnitsProductUnitsAndMinimumStock() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        Category general = categoryRepository.findByNameIgnoreCase("General").orElseThrow();
        Unit galon = unitRepository.findByNameIgnoreCase("Galón").orElseThrow();
        Unit unidad = unitRepository.findByNameIgnoreCase("Unidad").orElseThrow();

        // 1. Stock mínimo decimal en unidad solo entera (Galón) debe fallar con 400
        mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "name": "Pintura Caucho Galón",
                                  "referenceUnitCostBaseUsd": 12.000000,
                                  "minimumStock": 1.5
                                }
                                """.formatted(general.getId(), galon.getId())))
                .andExpect(status().isBadRequest());

        // 2. Crear producto válido con Galón y stock mínimo entero
        MvcResult prodRes = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "baseUnitId": %d,
                                  "name": "Pintura Caucho Galón",
                                  "referenceUnitCostBaseUsd": 12.000000,
                                  "minimumStock": 2
                                }
                                """.formatted(general.getId(), galon.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long prodId = objectMapper.readTree(prodRes.getResponse().getContentAsString()).get("id").asLong();

        // 3. Prohibir agregar presentación con allowsFraction = true sobre unidad entera (Unidad)
        mockMvc.perform(post("/api/products/" + prodId + "/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "unitId": %d,
                                  "conversionFactorToBase": 1.0000,
                                  "canPurchase": true,
                                  "canSell": true,
                                  "allowsFraction": true
                                }
                                """.formatted(unidad.getId())))
                .andExpect(status().isBadRequest());

        // 4. Crear unidad fraccionable, asociar presentación fraccionable y al cambiar unidad a entera sincronizar product_units
        MvcResult unitRes = mockMvc.perform(post("/api/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Yarda\",\"abbreviation\":\"YD\",\"allowsFraction\":true}"))
                .andExpect(status().isCreated())
                .andReturn();
        long yardaId = objectMapper.readTree(unitRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/products/" + prodId + "/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "unitId": %d,
                                  "conversionFactorToBase": 2.0000,
                                  "canPurchase": true,
                                  "canSell": true,
                                  "allowsFraction": true
                                }
                                """.formatted(yardaId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.units[0].allowsFraction").value(true));

        mockMvc.perform(put("/api/units/" + yardaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Yarda\",\"abbreviation\":\"YD\",\"allowsFraction\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowsFraction").value(false));

        mockMvc.perform(get("/api/products/" + prodId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.units[0].allowsFraction").value(false));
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
