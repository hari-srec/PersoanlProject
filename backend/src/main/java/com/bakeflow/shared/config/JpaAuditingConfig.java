package com.bakeflow.shared.config;

import com.bakeflow.shared.security.CurrentActorProvider;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Fills {@code created_at/by} and {@code updated_at/by} on entities extending {@code BaseEntity}. Times come from
 * the shared UTC {@link Clock}; the actor comes from {@link CurrentActorProvider} ({@code SYSTEM} until 3.1).
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorAware", dateTimeProviderRef = "auditingDateTimeProvider")
public class JpaAuditingConfig {

    @Bean
    AuditorAware<String> auditorAware(CurrentActorProvider actorProvider) {
        return () -> Optional.of(actorProvider.currentActor().key());
    }

    @Bean
    DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(Instant.now(clock));
    }
}
