package com.ferreteriavm.api.exchangerate;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferreteriavm.api.config.AppProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class HttpBcvRateClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesOfficialDolarApiPayloadWithExactBigDecimalAndCaracasDate() {
        AppProperties props = new AppProperties();
        HttpBcvRateClient client = new HttpBcvRateClient(props, objectMapper);

        // 2026-04-10T01:30:00Z in UTC is 2026-04-09 21:30 in America/Caracas (UTC-4)
        String payload = """
                {
                  "fuente": "oficial",
                  "nombre": "Oficial",
                  "compra": null,
                  "venta": null,
                  "promedio": 64.5189,
                  "fechaActualizacion": "2026-04-10T01:30:00.000Z"
                }
                """;

        Optional<BcvQuote> result = client.parseQuote(payload);

        assertThat(result).isPresent();
        assertThat(result.get().rateVesPerUsd()).isEqualByComparingTo(new BigDecimal("64.5189"));
        assertThat(result.get().referenceDate()).isEqualTo(LocalDate.of(2026, 4, 9));
        assertThat(result.get().sourceUpdatedAt()).isEqualTo(Instant.parse("2026-04-10T01:30:00.000Z"));
    }

    @Test
    void rejectsZeroOrNegativeDolarApiRate() {
        HttpBcvRateClient client = new HttpBcvRateClient(new AppProperties(), objectMapper);

        assertThat(client.parseQuote("{\"promedio\": 0, \"fechaActualizacion\": \"2026-04-09T14:30:00.000Z\"}"))
                .isEmpty();
        assertThat(client.parseQuote("{\"promedio\": -15.25}")).isEmpty();
        assertThat(client.parseQuote("{\"promedio\": null}")).isEmpty();
    }

    @Test
    void fallsBackToBcvHtmlBlockWhenResponseIsHtml() {
        HttpBcvRateClient client = new HttpBcvRateClient(new AppProperties(), objectMapper);
        String html = "<div id=\"dolar\"><div><strong> 65,4321 </strong></div></div>";

        Optional<BcvQuote> result = client.parseQuote(html);

        assertThat(result).isPresent();
        assertThat(result.get().rateVesPerUsd()).isEqualByComparingTo(new BigDecimal("65.4321"));
        assertThat(result.get().referenceDate()).isEqualTo(LocalDate.now(HttpBcvRateClient.CARACAS_ZONE));
    }

    @Test
    void returnsEmptySilentlyWhenRemoteEndpointIsUnreachable() {
        AppProperties props = new AppProperties();
        props.getBcv().setUrl("http://127.0.0.1:59999/unreachable");
        props.getBcv().setTimeoutMs(500);
        HttpBcvRateClient client = new HttpBcvRateClient(props, objectMapper);

        Optional<BcvQuote> result = client.fetchCurrentUsdQuote();

        assertThat(result).isEmpty();
    }
}
