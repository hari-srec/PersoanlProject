package com.bakeflow.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables {@code @Scheduled} jobs (first job: reservation release, ADR-065). {@code bakeflow.jobs.enabled=false}
 * switches every job off (tests). Several instances are safe: every job runs under ShedLock ({@link SchedulerLockConfig},
 * ADR-025) and is idempotent.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "bakeflow.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {}
