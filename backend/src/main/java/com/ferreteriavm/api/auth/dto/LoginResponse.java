package com.ferreteriavm.api.auth.dto;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        UserInfoResponse user
) {}
