package com.ferreteriavm.api.aiadmin.dto;

import jakarta.validation.constraints.NotBlank;

public record AdminChatRequest(@NotBlank String message, String sessionId) {}
