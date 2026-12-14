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
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class HttpBcvRateClient implements BcvRateClient {

    public static final ZoneId CARACAS_ZONE = ZoneId.of("America/Caracas");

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
    public Optional<BcvQuote> fetchCurrentUsdQuote() {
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
                    .header("Accept", "application/json, text/html;q=0.8")
                    .GET()
                    .build();

            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Consulta BCV respondió HTTP {}", response.statusCode());
                return Optional.empty();
            }

            return parseQuote(response.body());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Consulta BCV interrumpida: {}", ex.getMessage());
            return Optional.empty();
        } catch (Exception ex) {
            log.warn("No se pudo consultar la tasa BCV (modo offline o error remoto): {}", ex.getMessage());
            return Optional.empty();
        }
    }

    Optional<BcvQuote> parseQuote(String body) {
        if (body == null || body.isBlank()) {
            return Optional.empty();
        }

        String trimmed = body.trim();
        if (trimmed.startsWith("{")) {
            Optional<BcvQuote> fromJson = parseJsonQuote(trimmed);
            if (fromJson.isPresent()) {
                return fromJson;
            }
        }

        Matcher matcher = BCV_DOLAR_BLOCK.matcher(body);
        if (matcher.find()) {
            return normalizePositiveDecimal(matcher.group(1))
                    .map(rate -> new BcvQuote(rate, LocalDate.now(CARACAS_ZONE), null));
        }
        return Optional.empty();
    }

    private Optional<BcvQuote> parseJsonQuote(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            Optional<BigDecimal> rate = Optional.empty();
            for (String field : new String[] {"promedio", "rateVesPerUsd", "usd", "rate"}) {
                JsonNode node = root.get(field);
                if (node != null && !node.isNull()) {
                    Optional<BigDecimal> parsed = parseJsonDecimal(node);
                    if (parsed.isPresent()) {
                        rate = parsed;
                        break;
                    }
                }
            }

            if (rate.isEmpty()) {
                return Optional.empty();
            }

            ParsedTimestamp ts = parseTimestamp(root);
            return Optional.of(new BcvQuote(rate.get(), ts.referenceDate(), ts.sourceUpdatedAt()));
        } catch (Exception ex) {
            log.warn("Respuesta JSON BCV no parseable: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private Optional<BigDecimal> parseJsonDecimal(JsonNode node) {
        if (node.isNumber()) {
            BigDecimal value = node.decimalValue().setScale(4, RoundingMode.HALF_UP);
            return value.compareTo(BigDecimal.ZERO) > 0 ? Optional.of(value) : Optional.empty();
        }
        return normalizePositiveDecimal(node.asText());
    }

    private ParsedTimestamp parseTimestamp(JsonNode root) {
        for (String field : new String[] {"fechaActualizacion", "referenceDate", "fecha"}) {
            JsonNode node = root.get(field);
            if (node != null && !node.isNull() && !node.asText().isBlank()) {
                String raw = node.asText().trim();
                try {
                    Instant instant = Instant.parse(raw);
                    return new ParsedTimestamp(instant.atZone(CARACAS_ZONE).toLocalDate(), instant);
                } catch (Exception ignored) {
                    // Try OffsetDateTime / LocalDate
                }
                try {
                    OffsetDateTime odt = OffsetDateTime.parse(raw);
                    Instant instant = odt.toInstant();
                    return new ParsedTimestamp(instant.atZone(CARACAS_ZONE).toLocalDate(), instant);
                } catch (Exception ignored) {
                    // Try LocalDate
                }
                try {
                    LocalDate date = LocalDate.parse(raw);
                    return new ParsedTimestamp(date, null);
                } catch (Exception ignored) {
                    // Continue fallback
                }
            }
        }
        return new ParsedTimestamp(LocalDate.now(CARACAS_ZONE), null);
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

    private record ParsedTimestamp(LocalDate referenceDate, Instant sourceUpdatedAt) {}
}
