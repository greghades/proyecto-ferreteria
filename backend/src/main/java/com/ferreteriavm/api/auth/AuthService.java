package com.ferreteriavm.api.auth;

import com.ferreteriavm.api.auth.dto.LoginRequest;
import com.ferreteriavm.api.auth.dto.LoginResponse;
import com.ferreteriavm.api.auth.dto.UserInfoResponse;
import com.ferreteriavm.api.security.AuthenticatedUser;
import com.ferreteriavm.api.security.JwtService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String INVALID_CREDENTIALS_MSG = "Usuario o contraseña inválidos";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = userRepository
                .findByUsernameIgnoreCase(request.username().trim())
                .orElseThrow(() -> new BadCredentialsException(INVALID_CREDENTIALS_MSG));

        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MSG);
        }

        AuthenticatedUser principal = AuthenticatedUser.fromUser(user);
        String token = jwtService.generateToken(principal);
        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                toUserInfo(principal));
    }

    public UserInfoResponse toUserInfo(AuthenticatedUser user) {
        return new UserInfoResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getRole());
    }
}
