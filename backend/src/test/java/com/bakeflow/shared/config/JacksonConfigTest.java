package com.bakeflow.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** JSON conventions (ADR-028): money as plain strings, ISO-8601 UTC timestamps. */
class JacksonConfigTest {

    record Sample(BigDecimal amount, BigDecimal rate, Instant issuedAt, LocalDate businessDate) {}

    private final JsonMapper mapper = mapper();

    private static JsonMapper mapper() {
        JsonMapper.Builder builder = JsonMapper.builder();
        new JacksonConfig().bakeFlowJsonConventions().customize(builder);
        return builder.build();
    }

    @Test
    void writesMoneyAsPlainStringsAndTimesAsIso() {
        Sample sample = new Sample(
                new BigDecimal("180.00"),
                new BigDecimal("1E+1"),
                Instant.parse("2026-11-24T11:42:07.512Z"),
                LocalDate.of(2026, 11, 24));

        String json = mapper.writeValueAsString(sample);

        assertThat(json)
                .contains("\"amount\":\"180.00\"")
                .contains("\"rate\":\"10\"")
                .contains("\"issuedAt\":\"2026-11-24T11:42:07.512Z\"")
                .contains("\"businessDate\":\"2026-11-24\"");
    }

    @Test
    void readsMoneyFromStringsWithoutLosingScale() {
        Sample sample = mapper.readValue(
                "{\"amount\":\"180.50\",\"rate\":\"18.00\",\"issuedAt\":\"2026-11-24T11:42:07Z\",\"businessDate\":\"2026-11-24\"}",
                Sample.class);

        assertThat(sample.amount()).isEqualTo(new BigDecimal("180.50"));
        assertThat(sample.issuedAt()).isEqualTo(Instant.parse("2026-11-24T11:42:07Z"));
    }
}
