package com.ferreteriavm.api.auth.dto;

import java.util.List;

public record DemoConfigResponse(boolean demoMode, List<DemoAccount> accounts) {

    public record DemoAccount(
            String role,
            String label,
            String username,
            String password) {}
}
