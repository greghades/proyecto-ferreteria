package com.ferreteriavm.api.auth;

import com.ferreteriavm.api.auth.dto.DemoConfigResponse;
import com.ferreteriavm.api.auth.dto.DemoConfigResponse.DemoAccount;
import com.ferreteriavm.api.auth.dto.LoginRequest;
import com.ferreteriavm.api.auth.dto.LoginResponse;
import com.ferreteriavm.api.auth.dto.UserInfoResponse;
import com.ferreteriavm.api.config.AppProperties;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AppProperties appProperties;

    public AuthController(AuthService authService, AppProperties appProperties) {
        this.authService = authService;
        this.appProperties = appProperties;
    }

    @GetMapping("/demo-config")
    public DemoConfigResponse demoConfig() {
        if (!appProperties.getDemo().isEnabled()) {
            return new DemoConfigResponse(false, List.of());
        }
        return new DemoConfigResponse(
                true,
                List.of(
                        new DemoAccount("ADMIN", "Administrador", "admin", "Admin123*"),
                        new DemoAccount("OPERATOR", "Operador", "operador", "Operador123*")));
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public UserInfoResponse me(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return authService.toUserInfo(currentUser);
    }
}
