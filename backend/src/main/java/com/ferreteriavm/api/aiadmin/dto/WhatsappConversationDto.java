package com.ferreteriavm.api.aiadmin.dto;

import com.ferreteriavm.api.aiadmin.ConversationStatus;
import java.time.Instant;

public record WhatsappConversationDto(
        Long id,
        String remoteJid,
        String contactName,
        String instanceName,
        ConversationStatus status,
        String lastMessagePreview,
        Instant lastMessageAt) {}
