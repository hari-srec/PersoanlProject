package com.bakeflow.shared.config;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.databind.cfg.DateTimeFeature;

/**
 * JSON conventions (ADR-028):
 *
 * <ul>
 *   <li>{@link BigDecimal} (money, percentages) is written as a plain string, for example {@code "180.00"}, so
 *       JavaScript never loses precision.
 *   <li>{@code java.time} values are ISO-8601 strings; {@code Instant} is UTC with a {@code Z} suffix.
 * </ul>
 */
@Configuration
public class JacksonConfig {

    @Bean
    JsonMapperBuilderCustomizer bakeFlowJsonConventions() {
        return builder -> builder.withConfigOverride(
                        BigDecimal.class, o -> o.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.STRING)))
                .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN)
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS);
    }
}
