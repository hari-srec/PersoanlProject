package com.bakeflow.support;

import com.bakeflow.shared.config.JacksonConfig;
import com.bakeflow.shared.security.ProblemDetailsSecurityHandler;
import com.bakeflow.shared.security.SecurityConfig;
import com.bakeflow.shared.security.SystemActorProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Beans a {@code @WebMvcTest} slice needs so requests behave like the real app: temporary security, Problem
 * Details security handler, JSON conventions and a fixed clock.
 */
@TestConfiguration(proxyBeanMethods = false)
@Import({SecurityConfig.class, ProblemDetailsSecurityHandler.class, JacksonConfig.class, SystemActorProvider.class})
public class WebLayerTestConfig {

    public static final Instant FIXED_NOW = Instant.parse("2026-12-06T10:00:00Z");

    @Bean
    Clock clock() {
        return Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    }
}
