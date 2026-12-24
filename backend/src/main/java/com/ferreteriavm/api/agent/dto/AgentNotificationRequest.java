package com.ferreteriavm.api.agent.dto;

import com.ferreteriavm.api.aiadmin.NotificationSeverity;
import com.ferreteriavm.api.aiadmin.NotificationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AgentNotificationRequest(
        @NotNull NotificationType type,
        NotificationSeverity severity,
        @NotBlank String title,
        @NotBlank String message,
        String dedupeKey,
        Long referenceId) {}
