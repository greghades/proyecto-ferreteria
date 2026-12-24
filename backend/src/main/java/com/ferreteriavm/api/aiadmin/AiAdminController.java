package com.ferreteriavm.api.aiadmin;

import com.ferreteriavm.api.aiadmin.dto.AdminChatRequest;
import com.ferreteriavm.api.aiadmin.dto.AdminChatResponse;
import com.ferreteriavm.api.aiadmin.dto.AdminNotificationDto;
import com.ferreteriavm.api.aiadmin.dto.AdminNotificationsResponse;
import com.ferreteriavm.api.aiadmin.dto.WhatsappConversationDto;
import com.ferreteriavm.api.aiadmin.dto.WhatsappMessageDto;
import com.ferreteriavm.api.aiadmin.dto.WhatsappReplyRequest;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/ai")
public class AiAdminController {

    private final AiAdminService aiAdminService;

    public AiAdminController(AiAdminService aiAdminService) {
        this.aiAdminService = aiAdminService;
    }

    @PostMapping("/chat")
    public AdminChatResponse chat(
            @Valid @RequestBody AdminChatRequest request, Principal principal) {
        String username = principal != null ? principal.getName() : "admin";
        return aiAdminService.chat(request, username);
    }

    @GetMapping("/conversations")
    public List<WhatsappConversationDto> listConversations(
            @RequestParam(name = "status", required = false) ConversationStatus status) {
        return aiAdminService.listConversations(status);
    }

    @GetMapping("/conversations/{id}/messages")
    public List<WhatsappMessageDto> listMessages(@PathVariable("id") Long id) {
        return aiAdminService.listMessages(id);
    }

    @PostMapping("/conversations/{id}/reply")
    public WhatsappMessageDto reply(
            @PathVariable("id") Long id, @Valid @RequestBody WhatsappReplyRequest request) {
        return aiAdminService.replyToConversation(id, request);
    }

    @PostMapping("/conversations/{id}/takeover")
    public WhatsappConversationDto takeOver(@PathVariable("id") Long id) {
        return aiAdminService.takeOverConversation(id);
    }

    @PostMapping("/conversations/{id}/release")
    public WhatsappConversationDto release(@PathVariable("id") Long id) {
        return aiAdminService.releaseConversation(id);
    }

    @PostMapping("/conversations/{id}/close")
    public WhatsappConversationDto close(@PathVariable("id") Long id) {
        return aiAdminService.closeConversation(id);
    }

    @GetMapping("/notifications")
    public AdminNotificationsResponse listNotifications(
            @RequestParam(name = "unreadOnly", defaultValue = "false") boolean unreadOnly) {
        return aiAdminService.listNotifications(unreadOnly);
    }

    @PostMapping("/notifications/{id}/read")
    public AdminNotificationDto markRead(@PathVariable("id") Long id) {
        return aiAdminService.markNotificationRead(id);
    }

    @PostMapping("/notifications/read-all")
    public void markAllRead() {
        aiAdminService.markAllNotificationsRead();
    }
}
