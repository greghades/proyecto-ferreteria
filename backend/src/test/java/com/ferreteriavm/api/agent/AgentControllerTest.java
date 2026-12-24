package com.ferreteriavm.api.agent;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ferreteriavm.api.security.AgentApiKeyFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AgentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String VALID_API_KEY = "ferreteria-vm-local-agent-key-2026";

    @Test
    void shouldRejectRequestWithoutApiKey() throws Exception {
        mockMvc.perform(get("/api/agent/products"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectRequestWithInvalidApiKey() throws Exception {
        mockMvc.perform(
                        get("/api/agent/products")
                                .header(AgentApiKeyFilter.HEADER_NAME, "wrong-key"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnPublicProductsWithoutCostFields() throws Exception {
        mockMvc.perform(
                        get("/api/agent/products")
                                .header(AgentApiKeyFilter.HEADER_NAME, VALID_API_KEY))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("costUsd"))))
                .andExpect(content().string(not(containsString("cost_usd"))))
                .andExpect(content().string(not(containsString("referenceUnitCostBaseUsd"))));
    }

    @Test
    void shouldRejectEmptyQuoteRequest() throws Exception {
        mockMvc.perform(
                        post("/api/agent/quote")
                                .header(AgentApiKeyFilter.HEADER_NAME, VALID_API_KEY)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnAdminSummaryWithoutCostFields() throws Exception {
        mockMvc.perform(
                        get("/api/agent/admin-summary")
                                .header(AgentApiKeyFilter.HEADER_NAME, VALID_API_KEY))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("confirmedSalesCount")))
                .andExpect(content().string(not(containsString("costUsd"))));
    }

    @Test
    void shouldRecordWhatsappMessageWithEscalationAndDeduplicateNotification() throws Exception {
        mockMvc.perform(
                        post("/api/agent/whatsapp/messages")
                                .header(AgentApiKeyFilter.HEADER_NAME, VALID_API_KEY)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "remoteJid": "584121234567@s.whatsapp.net",
                                          "contactName": "Carlos Perez",
                                          "senderRole": "USER",
                                          "body": "Quiero hablar con un vendedor",
                                          "escalateToHuman": true
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"status\":\"NEEDS_HUMAN\"")))
                .andExpect(content().string(containsString("\"botPaused\":false")));

        String notifPayload =
                """
                {
                  "type": "LOW_STOCK",
                  "severity": "WARNING",
                  "title": "Stock bajo en cemento",
                  "message": "Quedan 2 sacos",
                  "dedupeKey": "LOW_STOCK:TEST_1"
                }
                """;
        mockMvc.perform(
                        post("/api/agent/notifications")
                                .header(AgentApiKeyFilter.HEADER_NAME, VALID_API_KEY)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(notifPayload))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"created\":true")));

        mockMvc.perform(
                        post("/api/agent/notifications")
                                .header(AgentApiKeyFilter.HEADER_NAME, VALID_API_KEY)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(notifPayload))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"created\":false")));
    }
}
