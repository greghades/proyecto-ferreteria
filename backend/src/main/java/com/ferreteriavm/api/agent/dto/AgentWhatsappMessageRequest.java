package com.ferreteriavm.api.agent.dto;

import com.ferreteriavm.api.aiadmin.MessageSenderRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AgentWhatsappMessageRequest(
        @NotBlank String remoteJid,
        String contactName,
        String instanceName,
        @NotNull MessageSenderRole senderRole,
        @NotBlank String body,
        String externalId,
        boolean escalateToHuman) {}
