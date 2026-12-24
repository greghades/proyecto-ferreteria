package com.ferreteriavm.api.aiadmin;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AiAdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WhatsappConversationRepository conversationRepository;

    @Autowired
    private AdminNotificationRepository notificationRepository;

    @Test
    void shouldForbidOperatorOnAdminAiEndpoints() throws Exception {
        mockMvc.perform(
                        get("/api/admin/ai/conversations")
                                .with(user("operador").roles("OPERATOR")))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/admin/ai/chat")
                                .with(user("operador").roles("OPERATOR"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"message\":\"hola\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/admin/ai/notifications")
                                .with(user("operador").roles("OPERATOR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldManageConversationTransitionsForAdmin() throws Exception {
        WhatsappConversation conv = new WhatsappConversation();
        conv.setRemoteJid("584149998877@s.whatsapp.net");
        conv.setContactName("Cliente Test");
        conv.setStatus(ConversationStatus.NEEDS_HUMAN);
        conv = conversationRepository.save(conv);

        mockMvc.perform(
                        get("/api/admin/ai/conversations")
                                .param("status", "NEEDS_HUMAN")
                                .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cliente Test")));

        mockMvc.perform(
                        post("/api/admin/ai/conversations/" + conv.getId() + "/takeover")
                                .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"status\":\"HUMAN_HANDLING\"")));

        mockMvc.perform(
                        post("/api/admin/ai/conversations/" + conv.getId() + "/release")
                                .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"status\":\"BOT_ACTIVE\"")));

        mockMvc.perform(
                        post("/api/admin/ai/conversations/" + conv.getId() + "/close")
                                .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"status\":\"CLOSED\"")));
    }

    @Test
    void shouldMarkNotificationsReadForAdmin() throws Exception {
        mockMvc.perform(
                        post("/api/admin/ai/notifications/read-all")
                                .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        AdminNotification n = new AdminNotification();
        n.setType(NotificationType.SYSTEM);
        n.setSeverity(NotificationSeverity.INFO);
        n.setTitle("Prueba");
        n.setMessage("Mensaje de prueba");
        n = notificationRepository.save(n);

        mockMvc.perform(
                        get("/api/admin/ai/notifications")
                                .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"unreadCount\":1")));

        mockMvc.perform(
                        post("/api/admin/ai/notifications/" + n.getId() + "/read")
                                .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"read\":true")));

        mockMvc.perform(
                        get("/api/admin/ai/notifications")
                                .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"unreadCount\":0")));
    }

    @Test
    void shouldReturnBadGatewayWhenN8nIsOffline() throws Exception {
        mockMvc.perform(
                        post("/api/admin/ai/chat")
                                .with(user("admin").roles("ADMIN"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"message\":\"Resumen del dia\"}"))
                .andExpect(status().isBadGateway());
    }
}
