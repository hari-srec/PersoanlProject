package com.bakeflow.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables {@code @Scheduled} jobs (first job: reservation release, ADR-065). {@code bakeflow.jobs.enabled=false}
 * switches every job off (tests). A single application instance is assumed in the MVP; jobs lock their rows, so a
 * second instance would only do duplicate, harmless work.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "bakeflow.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {}
