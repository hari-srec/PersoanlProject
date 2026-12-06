package com.bakeflow;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * BakeFlow – multi-branch bakery management platform (modular monolith, ADR-001).
 *
 * <p>Each top-level package below {@code com.bakeflow} is an application module (ADR-020).
 */
@SpringBootApplication
public class BakeFlowApplication {

    public static void main(String[] args) {
        // All instants are handled and stored in UTC (ADR-005); IST is applied only for display.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(BakeFlowApplication.class, args);
    }
}
