package com.ferreteriavm.api.aiadmin.dto;

import com.ferreteriavm.api.aiadmin.NotificationSeverity;
import com.ferreteriavm.api.aiadmin.NotificationType;
import java.time.Instant;

public record AdminNotificationDto(
        Long id,
        NotificationType type,
        NotificationSeverity severity,
        String title,
        String message,
        Long referenceId,
        boolean read,
        Instant readAt,
        Instant createdAt) {}
