package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferreteriavm.api.audit.AuditLog;
import com.ferreteriavm.api.audit.AuditLogRepository;
import com.ferreteriavm.api.config.AppProperties;
import com.ferreteriavm.api.exchangerate.BcvQuote;
import com.ferreteriavm.api.exchangerate.BcvRateClient;
import com.ferreteriavm.api.exchangerate.ExchangeRateRepository;
import com.ferreteriavm.api.exchangerate.ExchangeRateService;
import com.ferreteriavm.api.exchangerate.HttpBcvRateClient;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ExchangeRateIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ExchangeRateRepository exchangeRateRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private ExchangeRateService exchangeRateService;

    @Autowired
    private AppProperties appProperties;

    @MockitoBean
    private BcvRateClient bcvRateClient;

    @BeforeEach
    void resetCooldown() {
        appProperties.getBcv().setAutoSyncCooldownSeconds(0L);
        exchangeRateService.resetAutoSyncCooldownForTesting();
        reset(bcvRateClient);
    }

    @Test
    void authenticatedUsersCanReadCurrentRateAndHistory() throws Exception {
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        mockMvc.perform(get("/api/exchange-rates/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rateVesPerUsd").isNumber())
                .andExpect(jsonPath("$.source").isString());

        mockMvc.perform(get("/api/exchange-rates/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rateVesPerUsd").isNumber())
                .andExpect(jsonPath("$[0].referenceDate").isString());
    }

    @Test
    void adminCanRegisterManualRatePreservingHistoryAndWritingAuditLog() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        long initialCount = exchangeRateRepository.count();

        MvcResult created = mockMvc.perform(post("/api/exchange-rates/manual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rateVesPerUsd\":248.5000,\"reason\":\"Ajuste de mostrador\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("MANUAL"))
                .andExpect(jsonPath("$.rateVesPerUsd").value(248.5))
                .andReturn();

        JsonNode createdNode = objectMapper.readTree(created.getResponse().getContentAsString());
        long createdId = createdNode.get("id").asLong();

        assertThat(exchangeRateRepository.count()).isEqualTo(initialCount + 1);

        List<AuditLog> audits = auditLogRepository
                .findByEntityTypeAndEntityIdOrderByCreatedAtDescIdDesc("EXCHANGE_RATE", createdId);
        assertThat(audits).hasSize(1);
        assertThat(audits.get(0).getAction()).isEqualTo("MANUAL_UPDATE");
        assertThat(audits.get(0).getNewValues()).contains("248.5000");

        mockMvc.perform(get("/api/exchange-rates/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(createdId))
                .andExpect(jsonPath("$.rateVesPerUsd").value(248.5));
    }

    @Test
    void invalidManualRatesReturn400BadRequest() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");

        mockMvc.perform(post("/api/exchange-rates/manual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rateVesPerUsd\":0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/exchange-rates/manual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rateVesPerUsd\":-12.5}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void syncBcvSavesRateIdempotentlyAndFallsBackSilentlyWhenOffline() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        LocalDate quoteDate = LocalDate.now(HttpBcvRateClient.CARACAS_ZONE);

        when(bcvRateClient.fetchCurrentUsdQuote())
                .thenReturn(Optional.of(new BcvQuote(new BigDecimal("251.3456"), quoteDate, Instant.now())));

        mockMvc.perform(post("/api/exchange-rates/sync-bcv")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(true))
                .andExpect(jsonPath("$.offlineFallback").value(false))
                .andExpect(jsonPath("$.currentRate.source").value("BCV"))
                .andExpect(jsonPath("$.currentRate.referenceDate").value(quoteDate.toString()))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(251.3456));

        long countAfterFirstSync = exchangeRateRepository.count();

        // Repeated identical quote should be idempotent (no duplicate row)
        mockMvc.perform(post("/api/exchange-rates/sync-bcv")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(true))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(251.3456));

        assertThat(exchangeRateRepository.count()).isEqualTo(countAfterFirstSync);

        // Offline fallback keeps last saved rate without throwing 500
        when(bcvRateClient.fetchCurrentUsdQuote())
                .thenThrow(new RuntimeException("Timeout BCV"));

        mockMvc.perform(post("/api/exchange-rates/sync-bcv")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(false))
                .andExpect(jsonPath("$.offlineFallback").value(true))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(251.3456));

        assertThat(exchangeRateRepository.count()).isEqualTo(countAfterFirstSync);
    }

    @Test
    void autoSyncAllowsOperatorRespectsManualTodayIdempotencyCooldownAndAdminForcedOverride()
            throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");
        String operatorToken = loginAndGetToken("operador", "Operador123*");
        LocalDate today = LocalDate.now(HttpBcvRateClient.CARACAS_ZONE);

        // 1. Admin sets a manual rate for today -> auto-sync must NOT overwrite it
        mockMvc.perform(post("/api/exchange-rates/manual")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rateVesPerUsd\":260.0000,\"reason\":\"Manual del día\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("MANUAL"));

        mockMvc.perform(post("/api/exchange-rates/sync-bcv/auto")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(false))
                .andExpect(jsonPath("$.offlineFallback").value(false))
                .andExpect(jsonPath("$.currentRate.source").value("MANUAL"))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(260.0));

        verifyNoInteractions(bcvRateClient);

        // 2. Admin forces official BCV rate -> overrides manual rate and preserves history
        when(bcvRateClient.fetchCurrentUsdQuote())
                .thenReturn(Optional.of(new BcvQuote(new BigDecimal("262.1234"), today, Instant.now())));

        mockMvc.perform(post("/api/exchange-rates/sync-bcv")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(true))
                .andExpect(jsonPath("$.currentRate.source").value("BCV"))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(262.1234));

        long countAfterForcedBcv = exchangeRateRepository.count();

        // 3. Operator calls auto-sync with same quote -> idempotent (no new row)
        mockMvc.perform(post("/api/exchange-rates/sync-bcv/auto")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(false))
                .andExpect(jsonPath("$.offlineFallback").value(false))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(262.1234));

        assertThat(exchangeRateRepository.count()).isEqualTo(countAfterForcedBcv);

        // 4. Operator calls auto-sync when DolarApi publishes a new rate -> saves new BCV row
        when(bcvRateClient.fetchCurrentUsdQuote())
                .thenReturn(Optional.of(new BcvQuote(new BigDecimal("265.4321"), today, Instant.now())));

        mockMvc.perform(post("/api/exchange-rates/sync-bcv/auto")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(true))
                .andExpect(jsonPath("$.offlineFallback").value(false))
                .andExpect(jsonPath("$.currentRate.source").value("BCV"))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(265.4321));

        assertThat(exchangeRateRepository.count()).isEqualTo(countAfterForcedBcv + 1);

        // 5. Cooldown prevents hammering external API on consecutive auto-sync calls
        reset(bcvRateClient);
        appProperties.getBcv().setAutoSyncCooldownSeconds(300L);
        when(bcvRateClient.fetchCurrentUsdQuote())
                .thenReturn(Optional.of(new BcvQuote(new BigDecimal("270.0000"), today, Instant.now())));

        // First call after reset triggers cooldown window (cooldown already set by previous call above!)
        mockMvc.perform(post("/api/exchange-rates/sync-bcv/auto")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(false))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(265.4321));

        verify(bcvRateClient, times(0)).fetchCurrentUsdQuote();

        // 6. History preserves both previous manual rate and newer BCV rates
        mockMvc.perform(get("/api/exchange-rates/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rateVesPerUsd").value(265.4321))
                .andExpect(jsonPath("$[1].rateVesPerUsd").value(262.1234))
                .andExpect(jsonPath("$[2].rateVesPerUsd").value(260.0));
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                "{\"username\":\"%s\",\"password\":\"%s\"}",
                                username, password)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
