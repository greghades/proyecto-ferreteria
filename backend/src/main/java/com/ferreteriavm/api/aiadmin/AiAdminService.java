package com.ferreteriavm.api.aiadmin;

import com.ferreteriavm.api.aiadmin.dto.AdminChatRequest;
import com.ferreteriavm.api.aiadmin.dto.AdminChatResponse;
import com.ferreteriavm.api.aiadmin.dto.AdminNotificationDto;
import com.ferreteriavm.api.aiadmin.dto.AdminNotificationsResponse;
import com.ferreteriavm.api.aiadmin.dto.WhatsappConversationDto;
import com.ferreteriavm.api.aiadmin.dto.WhatsappMessageDto;
import com.ferreteriavm.api.aiadmin.dto.WhatsappReplyRequest;
import com.ferreteriavm.api.config.AppProperties;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AiAdminService {

    private static final String HEADER_WEBHOOK_SECRET = "X-Webhook-Secret";

    private final WhatsappConversationRepository conversationRepository;
    private final WhatsappMessageRepository messageRepository;
    private final AdminNotificationRepository notificationRepository;
    private final AppProperties appProperties;

    public AiAdminService(
            WhatsappConversationRepository conversationRepository,
            WhatsappMessageRepository messageRepository,
            AdminNotificationRepository notificationRepository,
            AppProperties appProperties) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.notificationRepository = notificationRepository;
        this.appProperties = appProperties;
    }

    public AdminChatResponse chat(AdminChatRequest request, String adminUsername) {
        String sessionId =
                request.sessionId() != null && !request.sessionId().isBlank()
                        ? request.sessionId().trim()
                        : "admin-" + (adminUsername != null ? adminUsername : "default");

        RestClient client = buildClient(appProperties.getAi().getChatTimeoutMs());
        try {
            Map<String, Object> response =
                    client.post()
                            .uri("/webhook/admin-assistant")
                            .header(
                                    HEADER_WEBHOOK_SECRET,
                                    appProperties.getAi().getWebhookSecret())
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(
                                    Map.of(
                                            "message",
                                            request.message().trim(),
                                            "sessionId",
                                            sessionId,
                                            "adminUsername",
                                            adminUsername != null ? adminUsername : "admin"))
                            .retrieve()
                            .body(new ParameterizedTypeReference<>() {});

            Object replyObj = response != null ? response.get("reply") : null;
            if (replyObj == null && response != null) {
                replyObj = response.get("output");
            }
            String reply = replyObj != null ? String.valueOf(replyObj) : "";
            if (reply.isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY, "El asistente IA devolvió una respuesta vacía");
            }
            return new AdminChatResponse(reply, sessionId);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "No se pudo conectar con el asistente IA (n8n): " + ex.getMessage(),
                    ex);
        }
    }

    @Transactional(readOnly = true)
    public List<WhatsappConversationDto> listConversations(ConversationStatus status) {
        List<WhatsappConversation> list =
                status != null
                        ? conversationRepository.findByStatusOrderByLastMessageAtDescIdDesc(status)
                        : conversationRepository.findAllByOrderByLastMessageAtDescIdDesc();
        return list.stream().map(this::toConversationDto).toList();
    }

    @Transactional(readOnly = true)
    public List<WhatsappMessageDto> listMessages(Long conversationId) {
        findConversationOrThrow(conversationId);
        return messageRepository
                .findByConversationIdOrderByCreatedAtAscIdAsc(conversationId)
                .stream()
                .map(this::toMessageDto)
                .toList();
    }

    @Transactional
    public WhatsappMessageDto replyToConversation(Long conversationId, WhatsappReplyRequest request) {
        WhatsappConversation conv = findConversationOrThrow(conversationId);
        String text = request.message().trim();

        RestClient client = buildClient(appProperties.getAi().getReplyTimeoutMs());
        try {
            client.post()
                    .uri("/webhook/whatsapp-human-reply")
                    .header(HEADER_WEBHOOK_SECRET, appProperties.getAi().getWebhookSecret())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(
                            Map.of(
                                    "remoteJid",
                                    conv.getRemoteJid(),
                                    "instanceName",
                                    conv.getInstanceName(),
                                    "message",
                                    text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "No se pudo enviar el mensaje por WhatsApp (n8n/Evolution): " + ex.getMessage(),
                    ex);
        }

        Instant now = Instant.now();
        conv.setStatus(ConversationStatus.HUMAN_HANDLING);
        conv.setLastMessagePreview(text.length() > 160 ? text.substring(0, 160) : text);
        conv.setLastMessageAt(now);
        conv.setUpdatedAt(now);
        conversationRepository.save(conv);

        WhatsappMessage msg = new WhatsappMessage();
        msg.setConversation(conv);
        msg.setSenderRole(MessageSenderRole.ADMIN);
        msg.setBody(text);
        msg = messageRepository.save(msg);
        return toMessageDto(msg);
    }

    @Transactional
    public WhatsappConversationDto takeOverConversation(Long conversationId) {
        return updateConversationStatus(conversationId, ConversationStatus.HUMAN_HANDLING);
    }

    @Transactional
    public WhatsappConversationDto releaseConversation(Long conversationId) {
        return updateConversationStatus(conversationId, ConversationStatus.BOT_ACTIVE);
    }

    @Transactional
    public WhatsappConversationDto closeConversation(Long conversationId) {
        return updateConversationStatus(conversationId, ConversationStatus.CLOSED);
    }

    @Transactional(readOnly = true)
    public AdminNotificationsResponse listNotifications(boolean unreadOnly) {
        long unreadCount = notificationRepository.countByReadFalse();
        List<AdminNotificationDto> items =
                (unreadOnly
                                ? notificationRepository.findByReadFalseOrderByCreatedAtDescIdDesc()
                                : notificationRepository.findAllByOrderByCreatedAtDescIdDesc())
                        .stream()
                        .map(this::toNotificationDto)
                        .toList();
        return new AdminNotificationsResponse(unreadCount, items);
    }

    @Transactional
    public AdminNotificationDto markNotificationRead(Long notificationId) {
        AdminNotification n =
                notificationRepository
                        .findById(notificationId)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Notificación no encontrada"));
        if (!n.isRead()) {
            n.setRead(true);
            n.setReadAt(Instant.now());
            n = notificationRepository.save(n);
        }
        return toNotificationDto(n);
    }

    @Transactional
    public void markAllNotificationsRead() {
        List<AdminNotification> unread =
                notificationRepository.findByReadFalseOrderByCreatedAtDescIdDesc();
        Instant now = Instant.now();
        for (AdminNotification n : unread) {
            n.setRead(true);
            n.setReadAt(now);
        }
        notificationRepository.saveAll(unread);
    }

    private WhatsappConversationDto updateConversationStatus(
            Long conversationId, ConversationStatus newStatus) {
        WhatsappConversation conv = findConversationOrThrow(conversationId);
        conv.setStatus(newStatus);
        conv.setUpdatedAt(Instant.now());
        conv = conversationRepository.save(conv);
        return toConversationDto(conv);
    }

    private WhatsappConversation findConversationOrThrow(Long conversationId) {
        return conversationRepository
                .findById(conversationId)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "Conversación no encontrada"));
    }

    private RestClient buildClient(int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        return RestClient.builder()
                .baseUrl(appProperties.getAi().getN8nBaseUrl())
                .requestFactory(factory)
                .build();
    }

    private WhatsappConversationDto toConversationDto(WhatsappConversation c) {
        return new WhatsappConversationDto(
                c.getId(),
                c.getRemoteJid(),
                c.getContactName(),
                c.getInstanceName(),
                c.getStatus(),
                c.getLastMessagePreview(),
                c.getLastMessageAt());
    }

    private WhatsappMessageDto toMessageDto(WhatsappMessage m) {
        return new WhatsappMessageDto(
                m.getId(),
                m.getConversation().getId(),
                m.getSenderRole(),
                m.getBody(),
                m.getCreatedAt());
    }

    private AdminNotificationDto toNotificationDto(AdminNotification n) {
        return new AdminNotificationDto(
                n.getId(),
                n.getType(),
                n.getSeverity(),
                n.getTitle(),
                n.getMessage(),
                n.getReferenceId(),
                n.isRead(),
                n.getReadAt(),
                n.getCreatedAt());
    }
}
