package com.ferreteriavm.api.exchangerate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferreteriavm.api.config.AppProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class HttpBcvRateClient implements BcvRateClient {

    private static final Logger log = LoggerFactory.getLogger(HttpBcvRateClient.class);
    private static final Pattern BCV_DOLAR_BLOCK =
            Pattern.compile(
                    "id\\s*=\\s*[\"']dolar[\"'][\\s\\S]{0,600}?<strong>\\s*([0-9.,]+)\\s*</strong>",
                    Pattern.CASE_INSENSITIVE);

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public HttpBcvRateClient(AppProperties appProperties, ObjectMapper objectMapper) {
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<BigDecimal> fetchCurrentUsdRate() {
        int timeoutMs = Math.max(500, appProperties.getBcv().getTimeoutMs());
        Duration timeout = Duration.ofMillis(timeoutMs);

        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(timeout)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(appProperties.getBcv().getUrl()))
                    .timeout(timeout)
                    .header("User-Agent", "FerreteriaVM/1.0")
                    .GET()
                    .build();

            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Consulta BCV respondió HTTP {}", response.statusCode());
                return Optional.empty();
            }

            return parseRate(response.body());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Consulta BCV interrumpida: {}", ex.getMessage());
            return Optional.empty();
        } catch (Exception ex) {
            log.warn("No se pudo consultar la tasa BCV (modo offline o error remoto): {}", ex.getMessage());
            return Optional.empty();
        }
    }

    Optional<BigDecimal> parseRate(String body) {
        if (body == null || body.isBlank()) {
            return Optional.empty();
        }

        String trimmed = body.trim();
        if (trimmed.startsWith("{")) {
            Optional<BigDecimal> fromJson = parseJsonRate(trimmed);
            if (fromJson.isPresent()) {
                return fromJson;
            }
        }

        Matcher matcher = BCV_DOLAR_BLOCK.matcher(body);
        if (matcher.find()) {
            return normalizePositiveDecimal(matcher.group(1));
        }
        return Optional.empty();
    }

    private Optional<BigDecimal> parseJsonRate(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            for (String field : new String[] {"rateVesPerUsd", "promedio", "usd", "rate"}) {
                JsonNode node = root.get(field);
                if (node != null && !node.isNull()) {
                    Optional<BigDecimal> parsed = normalizePositiveDecimal(node.asText());
                    if (parsed.isPresent()) {
                        return parsed;
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("Respuesta JSON BCV no parseable: {}", ex.getMessage());
        }
        return Optional.empty();
    }

    private Optional<BigDecimal> normalizePositiveDecimal(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String clean = raw.trim();
        if (clean.contains(",") && clean.contains(".")) {
            clean = clean.replace(".", "").replace(",", ".");
        } else if (clean.contains(",")) {
            clean = clean.replace(",", ".");
        }
        try {
            BigDecimal value = new BigDecimal(clean).setScale(4, RoundingMode.HALF_UP);
            return value.compareTo(BigDecimal.ZERO) > 0 ? Optional.of(value) : Optional.empty();
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }
}
