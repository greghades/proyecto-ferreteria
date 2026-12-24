package com.ferreteriavm.api.aiadmin.dto;

import java.util.List;

public record AdminNotificationsResponse(long unreadCount, List<AdminNotificationDto> items) {}
