package com.bakeflow.shared.error;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** TEST ONLY: endpoints that throw each kind of error so GlobalExceptionHandler can be verified. */
@RestController
@RequestMapping("/test/errors")
class ErrorTriggerController {

    enum TestErrorCode implements ErrorCode {
        STOCK_CONFLICT(HttpStatus.CONFLICT, "Stock conflict"),
        REFUND_WINDOW_EXPIRED(HttpStatus.UNPROCESSABLE_CONTENT, "Refund window expired");

        private final HttpStatus status;
        private final String title;

        TestErrorCode(HttpStatus status, String title) {
            this.status = status;
            this.title = title;
        }

        @Override
        public String code() {
            return "TEST_" + name();
        }

        @Override
        public HttpStatus status() {
            return status;
        }

        @Override
        public String title() {
            return title;
        }
    }

    record CreateThingRequest(
            @NotBlank String name, @Positive int quantity) {}

    @PostMapping("/validate")
    String validate(@Valid @RequestBody CreateThingRequest request) {
        return "ok";
    }

    @GetMapping("/not-found")
    String notFound() {
        throw new ResourceNotFoundException("Product", 42);
    }

    @GetMapping("/conflict")
    String conflict() {
        throw new BusinessRuleException(TestErrorCode.STOCK_CONFLICT, "Only 3 units are available.");
    }

    @GetMapping("/rule")
    String rule() {
        throw new BusinessRuleException(TestErrorCode.REFUND_WINDOW_EXPIRED, "The 7-day refund window has passed.");
    }

    @GetMapping("/forbidden")
    String forbidden() {
        throw new AccessDeniedException("internal reason that must not leak");
    }

    @GetMapping("/fields")
    String fields() {
        throw new FieldProblemException();
    }

    static class FieldProblemException extends BakeFlowException {
        FieldProblemException() {
            super(
                    TestErrorCode.STOCK_CONFLICT,
                    "Two fields are wrong.",
                    java.util.List.of(
                            new FieldErrorItem("newPassword", "must be at least 12 characters"),
                            new FieldErrorItem("newPassword", "must not contain your username")));
        }
    }

    @GetMapping("/data-conflict")
    String dataConflict() {
        throw new org.springframework.dao.DuplicateKeyException(
                "PreparedStatementCallback; SQL [INSERT INTO staff_user (username) VALUES (?)];"
                        + " Duplicate entry 'karthik.tn' for key 'staff_user.uk_staff_user_username'",
                new java.sql.SQLIntegrityConstraintViolationException(
                        "Duplicate entry 'karthik.tn' for key 'staff_user.uk_staff_user_username'", "23000", 1062));
    }

    @GetMapping("/optimistic-lock")
    String optimisticLock() {
        throw new org.springframework.orm.ObjectOptimisticLockingFailureException("com.bakeflow.Secret", 7L);
    }

    @GetMapping("/stale")
    String stale() {
        StaleVersionException.requireVersion(4, 3);
        return "unreachable";
    }

    @GetMapping("/validation-exception")
    String validationException() {
        throw ValidationException.of("gstin", "is not a valid Tamil Nadu GSTIN");
    }

    @GetMapping("/boom")
    String boom() {
        throw new IllegalStateException("db password=secret123 at com.bakeflow.Internal");
    }
}
