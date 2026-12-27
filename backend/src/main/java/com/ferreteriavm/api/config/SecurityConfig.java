package com.ferreteriavm.api.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferreteriavm.api.common.ApiErrorResponse;
import com.ferreteriavm.api.security.AgentApiKeyFilter;
import com.ferreteriavm.api.security.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final AgentApiKeyFilter agentApiKeyFilter;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            AgentApiKeyFilter agentApiKeyFilter,
            AppProperties appProperties,
            ObjectMapper objectMapper) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.agentApiKeyFilter = agentApiKeyFilter;
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(
                        exceptions -> exceptions
                                .authenticationEntryPoint(
                                        (request, response, authException) -> writeError(
                                                response,
                                                HttpStatus.UNAUTHORIZED,
                                                "UNAUTHORIZED",
                                                "Autenticación requerida o token inválido",
                                                request.getRequestURI()))
                                .accessDeniedHandler(
                                        (request, response, accessDeniedException) -> writeError(
                                                response,
                                                HttpStatus.FORBIDDEN,
                                                "FORBIDDEN",
                                                "No tiene permisos para ejecutar esta acción",
                                                request.getRequestURI())))
                .authorizeHttpRequests(
                        auth -> auth.dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD)
                                .permitAll()
                                .requestMatchers("/error").permitAll()
                                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/",
                                        "/index.html",
                                        "/assets/**",
                                        "/logo-vm.png",
                                        "/favicon.ico",
                                        "/robots.txt",
                                        "/login",
                                        "/catalogo",
                                        "/pos",
                                        "/cobrar",
                                        "/inventario",
                                        "/importar",
                                        "/compras",
                                        "/asistente")
                                .permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                                .requestMatchers(HttpMethod.GET, "/api/auth/demo-config").permitAll()
                                .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/exchange-rates/manual")
                                .hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/exchange-rates/sync-bcv")
                                .hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/categories/**", "/api/units/**", "/api/products/**")
                                .hasRole("ADMIN")
                                .requestMatchers(HttpMethod.PUT, "/api/categories/**", "/api/units/**", "/api/products/**")
                                .hasRole("ADMIN")
                                .requestMatchers(HttpMethod.PATCH, "/api/products/**")
                                .hasRole("ADMIN")
                                .requestMatchers(HttpMethod.DELETE, "/api/products/**")
                                .hasRole("ADMIN")
                                .requestMatchers("/api/inventory/**")
                                .hasRole("ADMIN")
                                .requestMatchers("/api/imports/**")
                                .hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/sales/*/cancel")
                                .hasRole("ADMIN")
                                .requestMatchers("/api/cash-summary/**")
                                .hasRole("ADMIN")
                                .requestMatchers("/api/suppliers/**", "/api/purchases/**", "/api/accounts-payable/**")
                                .hasRole("ADMIN")
                                .requestMatchers("/api/admin/ai/**")
                                .hasRole("ADMIN")
                                .requestMatchers("/api/agent/**")
                                .hasRole("AGENT")
                                .requestMatchers("/api/**").authenticated()
                                .anyRequest().authenticated())
                .addFilterBefore(agentApiKeyFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(appProperties.getCors().getAllowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private void writeError(
            HttpServletResponse response,
            HttpStatus status,
            String error,
            String message,
            String path)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(
                response.getWriter(), ApiErrorResponse.of(status.value(), error, message, path));
    }
}
