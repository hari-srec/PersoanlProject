package com.bakeflow.shared.error;

import com.bakeflow.shared.web.CorrelationId;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * Builds the standard error body (RFC 9457 Problem Details, ADR-028), used by the MVC exception handler and by
 * the security entry point / access-denied handler, so every error has the same shape:
 *
 * <pre>{"type","title","status","detail","instance","code","traceId","errors"}</pre>
 */
public final class ProblemDetailFactory {

    private static final String TYPE_PREFIX = "urn:bakeflow:problem:";

    private ProblemDetailFactory() {}

    public static ProblemDetail create(ErrorCode errorCode, String detail, @Nullable String instance) {
        return create(errorCode, errorCode.status(), detail, instance, List.of());
    }

    public static ProblemDetail create(
            ErrorCode errorCode,
            HttpStatusCode status,
            String detail,
            @Nullable String instance,
            @Nullable List<FieldErrorItem> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(
                TYPE_PREFIX + errorCode.code().toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setTitle(errorCode.title());
        if (instance != null) {
            problem.setInstance(URI.create(instance));
        }
        problem.setProperty("code", errorCode.code());
        problem.setProperty("traceId", CorrelationId.current());
        problem.setProperty("errors", errors == null ? List.of() : errors);
        return problem;
    }
}
