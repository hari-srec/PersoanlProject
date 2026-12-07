package com.bakeflow.auth.infrastructure.bootstrap;

import com.bakeflow.auth.application.BootstrapAdminService;
import com.bakeflow.auth.infrastructure.security.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/**
 * Runs the first-SUPER_ADMIN bootstrap at start-up (ADR-041). An {@link IllegalStateException} from the service
 * stops the application. A duplicate username means another instance created the account at the same moment, which
 * is fine.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE
        + 10) // before the dev data seeder, which would otherwise make the staff table non-empty
public class BootstrapAdminRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

    private final BootstrapAdminService service;
    private final AuthProperties properties;

    public BootstrapAdminRunner(BootstrapAdminService service, AuthProperties properties) {
        this.service = service;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        AuthProperties.Bootstrap bootstrap = properties.bootstrap();
        if (!bootstrap.enabled()) {
            log.debug("Bootstrap administrator disabled (bakeflow.auth.bootstrap.enabled=false)");
            return;
        }
        try {
            service.bootstrapIfNoStaff(bootstrap.username(), bootstrap.password(), bootstrap.fullName());
        } catch (DuplicateKeyException e) {
            log.warn("Bootstrap administrator was created concurrently by another instance; continuing");
        }
    }
}
