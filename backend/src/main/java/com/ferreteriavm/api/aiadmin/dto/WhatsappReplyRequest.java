package com.ferreteriavm.api.aiadmin.dto;

import jakarta.validation.constraints.NotBlank;

public record WhatsappReplyRequest(@NotBlank String message) {}
