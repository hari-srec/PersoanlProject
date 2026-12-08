package com.bakeflow.shared.config;

import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * ShedLock for every scheduled job (ADR-025, NFR-35): a job method annotated {@code @SchedulerLock} runs only on the
 * instance that holds its row in {@code shedlock}. Lock times use the database clock ({@code usingDbTime()}), so
 * instance clocks do not matter. Always active, also when scheduling is off ({@code bakeflow.jobs.enabled=false}):
 * tests call job methods directly and the lock still applies. Every job sets {@code lockAtMostFor} (crash safety)
 * and {@code lockAtLeastFor} (no immediate second run on another instance); see each job's Javadoc.
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
public class SchedulerLockConfig {

    @Bean
    LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }
}
