package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferreteriavm.api.audit.AuditLog;
import com.ferreteriavm.api.audit.AuditLogRepository;
import com.ferreteriavm.api.exchangerate.BcvRateClient;
import com.ferreteriavm.api.exchangerate.ExchangeRateRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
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

    @MockitoBean
    private BcvRateClient bcvRateClient;

    @Test
    void authenticatedUsersCanReadCurrentRateAndHistory() throws Exception {
        String operatorToken = loginAndGetToken("operador", "Operador123*");

        mockMvc.perform(get("/api/exchange-rates/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rateVesPerUsd").value(60.0))
                .andExpect(jsonPath("$.source").value("MANUAL"));

        mockMvc.perform(get("/api/exchange-rates/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rateVesPerUsd").isNumber());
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
    void syncBcvSavesRateWhenOnlineAndFallsBackSilentlyWhenOffline() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin123*");

        when(bcvRateClient.fetchCurrentUsdRate())
                .thenReturn(Optional.of(new BigDecimal("251.3456")));

        mockMvc.perform(post("/api/exchange-rates/sync-bcv")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(true))
                .andExpect(jsonPath("$.offlineFallback").value(false))
                .andExpect(jsonPath("$.currentRate.source").value("BCV"))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(251.3456));

        long countBeforeOffline = exchangeRateRepository.count();

        when(bcvRateClient.fetchCurrentUsdRate())
                .thenThrow(new RuntimeException("Timeout BCV"));

        mockMvc.perform(post("/api/exchange-rates/sync-bcv")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.synced").value(false))
                .andExpect(jsonPath("$.offlineFallback").value(true))
                .andExpect(jsonPath("$.currentRate.rateVesPerUsd").value(251.3456));

        assertThat(exchangeRateRepository.count()).isEqualTo(countBeforeOffline);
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
