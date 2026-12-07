package com.bakeflow.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.shared.security.AuthenticatedOnly;
import com.bakeflow.shared.security.PublicEndpoint;
import com.bakeflow.shared.security.RequiresPermission;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Proves that ArchitectureTest's access rule (ADR-042) really fails for endpoints without exactly one access
 * annotation, so a passing build means something.
 */
class AccessRuleSelfTest {

    @RestController
    static class CompliantController {
        @GetMapping("/a")
        @PublicEndpoint
        public String publicEndpoint() {
            return "a";
        }

        @GetMapping("/b")
        @AuthenticatedOnly
        public String authenticated() {
            return "b";
        }

        @PostMapping("/c")
        @RequiresPermission("TEST_PERMISSION")
        public String permission() {
            return "c";
        }

        public String notAnEndpoint() {
            return "helper";
        }
    }

    @RestController
    static class MissingAnnotationController {
        @GetMapping("/forgotten")
        public String forgotten() {
            return "oops";
        }
    }

    @RestController
    static class DoubleAnnotationController {
        @GetMapping("/confused")
        @PublicEndpoint
        @RequiresPermission("TEST_PERMISSION")
        public String confused() {
            return "?";
        }
    }

    @Test
    void passesForCompliantController() {
        assertThat(evaluate(CompliantController.class).hasViolation()).isFalse();
    }

    @Test
    void failsWhenAnEndpointHasNoAccessAnnotation() {
        EvaluationResult result = evaluate(MissingAnnotationController.class);
        assertThat(result.hasViolation()).isTrue();
        assertThat(result.getFailureReport().toString()).contains("forgotten()").contains("has 0 access annotations");
    }

    @Test
    void failsWhenAnEndpointHasTwoAccessAnnotations() {
        EvaluationResult result = evaluate(DoubleAnnotationController.class);
        assertThat(result.hasViolation()).isTrue();
        assertThat(result.getFailureReport().toString()).contains("has 2 access annotations");
    }

    private static EvaluationResult evaluate(Class<?> controller) {
        JavaClasses classes = new ClassFileImporter().importClasses(controller);
        return ArchitectureRules.EVERY_ENDPOINT_DECLARES_EXACTLY_ONE_ACCESS_RULE.evaluate(classes);
    }
}
