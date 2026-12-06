package com.ferreteriavm.api.auth.dto;

public record UserInfoResponse(
        Long id,
        String username,
        String fullName,
        String role
) {}
