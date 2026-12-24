package com.ferreteriavm.api.aiadmin.dto;

import com.ferreteriavm.api.aiadmin.MessageSenderRole;
import java.time.Instant;

public record WhatsappMessageDto(
        Long id, Long conversationId, MessageSenderRole senderRole, String body, Instant createdAt) {}
