package com.ferreteriavm.api.auth;

import com.ferreteriavm.api.auth.dto.LoginRequest;
import com.ferreteriavm.api.auth.dto.LoginResponse;
import com.ferreteriavm.api.auth.dto.UserInfoResponse;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.validation.Valid;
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

    public AuthController(AuthService authService) {
        this.authService = authService;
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
