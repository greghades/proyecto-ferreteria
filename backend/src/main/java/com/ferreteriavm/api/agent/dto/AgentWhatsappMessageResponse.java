package com.ferreteriavm.api.agent.dto;

import com.ferreteriavm.api.aiadmin.ConversationStatus;

public record AgentWhatsappMessageResponse(
        Long conversationId,
        Long messageId,
        ConversationStatus status,
        boolean botPaused) {}
