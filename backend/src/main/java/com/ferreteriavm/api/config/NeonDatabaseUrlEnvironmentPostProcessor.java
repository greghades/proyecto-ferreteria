package com.ferreteriavm.api.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Adapta las variables estándar de Neon ({@code DATABASE_URL} pooled y
 * {@code DATABASE_URL_UNPOOLED} directa) al formato JDBC que requiere Spring Boot:
 * <ul>
 *   <li>{@code spring.datasource.*} usa {@code DATABASE_URL} (pooled / PgBouncer).</li>
 *   <li>{@code spring.flyway.*} usa {@code DATABASE_URL_UNPOOLED} (conexión directa, sin pooler)
 *       para evitar errores de migraciones bajo PgBouncer en modo transacción.</li>
 * </ul>
 * Solo actúa cuando {@code DB_URL} no está definida y el perfil {@code test} no está activo.
 */
public class NeonDatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final String PROPERTY_SOURCE_NAME = "neonDatabaseUrls";

    @Override
    public void postProcessEnvironment(
            ConfigurableEnvironment environment, SpringApplication application) {
        if (Arrays.asList(environment.getActiveProfiles()).contains("test")) {
            return;
        }
        String explicitDbUrl = environment.getProperty("DB_URL");
        if (explicitDbUrl != null && !explicitDbUrl.isBlank()) {
            return;
        }

        String pooledUrl = trimToNull(environment.getProperty("DATABASE_URL"));
        String unpooledUrl = trimToNull(environment.getProperty("DATABASE_URL_UNPOOLED"));
        if (pooledUrl == null && unpooledUrl == null) {
            return;
        }

        Map<String, Object> props = new LinkedHashMap<>();

        String runtimeUrl = pooledUrl != null ? pooledUrl : unpooledUrl;
        ParsedJdbc runtimeJdbc = parsePostgresUrl(runtimeUrl);
        if (runtimeJdbc != null) {
            props.put("spring.datasource.url", runtimeJdbc.jdbcUrl());
            if (runtimeJdbc.username() != null) {
                props.put("spring.datasource.username", runtimeJdbc.username());
            }
            if (runtimeJdbc.password() != null) {
                props.put("spring.datasource.password", runtimeJdbc.password());
            }
        }

        if (unpooledUrl != null) {
            ParsedJdbc flywayJdbc = parsePostgresUrl(unpooledUrl);
            if (flywayJdbc != null) {
                props.put("spring.flyway.url", flywayJdbc.jdbcUrl());
                if (flywayJdbc.username() != null) {
                    props.put("spring.flyway.user", flywayJdbc.username());
                }
                if (flywayJdbc.password() != null) {
                    props.put("spring.flyway.password", flywayJdbc.password());
                }
            }
        }

        if (!props.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, props));
        }
    }

    static ParsedJdbc parsePostgresUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String trimmed = rawUrl.trim();
        if (trimmed.startsWith("jdbc:postgresql://")) {
            return new ParsedJdbc(trimmed, null, null);
        }
        if (!trimmed.startsWith("postgres://") && !trimmed.startsWith("postgresql://")) {
            return null;
        }

        URI uri = URI.create(trimmed);
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return null;
        }
        int port = uri.getPort();
        String path = uri.getRawPath();
        String database = (path != null && !path.isBlank()) ? path : "/postgres";

        String username = null;
        String password = null;
        String rawUserInfo = uri.getRawUserInfo();
        if (rawUserInfo != null && !rawUserInfo.isBlank()) {
            int sep = rawUserInfo.indexOf(':');
            if (sep >= 0) {
                username = decode(rawUserInfo.substring(0, sep));
                password = decode(rawUserInfo.substring(sep + 1));
            } else {
                username = decode(rawUserInfo);
            }
        }

        String normalizedQuery = normalizeQuery(uri.getRawQuery());
        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(host);
        if (port > 0) {
            jdbc.append(':').append(port);
        }
        jdbc.append(database);
        if (!normalizedQuery.isEmpty()) {
            jdbc.append('?').append(normalizedQuery);
        }

        return new ParsedJdbc(jdbc.toString(), username, password);
    }

    private static String normalizeQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return "sslmode=require";
        }
        List<String> params = new ArrayList<>();
        boolean hasSslMode = false;
        for (String pair : rawQuery.split("&")) {
            if (pair.isBlank()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            if ("channel_binding".equalsIgnoreCase(key)) {
                // pgjdbc uses camelCase `channelBinding` instead of libpq's `channel_binding`.
                params.add("channelBinding=" + value);
            } else {
                if ("sslmode".equalsIgnoreCase(key)) {
                    hasSslMode = true;
                }
                params.add(pair);
            }
        }
        if (!hasSslMode) {
            params.add("sslmode=require");
        }
        return String.join("&", params);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    record ParsedJdbc(String jdbcUrl, String username, String password) {}
}
