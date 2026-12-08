package com.bakeflow.shared.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Converts every exception thrown while handling a request into the standard Problem Details body (ADR-028,
 * NFR-38). Client errors explain what was wrong; server errors (500) never reveal exception messages or stack
 * traces – the {@code traceId} lets operators find the full error in the logs.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    static final String VALIDATION_DETAIL = "One or more fields are invalid.";
    static final String MALFORMED_DETAIL = "The request body is missing or is not valid JSON.";
    static final String INTERNAL_DETAIL = "An unexpected error occurred. Quote the traceId when reporting it.";
    static final String DATA_CONFLICT_DETAIL =
            "The change conflicts with existing data. Refresh the page and try again, or quote the traceId.";

    // ---------- BakeFlow exceptions ----------

    @ExceptionHandler(BakeFlowException.class)
    ResponseEntity<ProblemDetail> handleBakeFlow(BakeFlowException ex, HttpServletRequest request) {
        ErrorCode code = ex.getErrorCode();
        log.debug("Request rejected with {}: {}", code.code(), ex.getMessage());
        return respond(ProblemDetailFactory.create(
                code, code.status(), ex.getMessage(), request.getRequestURI(), ex.getFieldErrors()));
    }

    // ---------- Security exceptions thrown inside controllers / method security ----------

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return respond(ProblemDetailFactory.create(
                SharedErrorCode.FORBIDDEN,
                "You do not have permission to perform this action.",
                request.getRequestURI()));
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return respond(ProblemDetailFactory.create(
                SharedErrorCode.UNAUTHORIZED, "Authentication is required.", request.getRequestURI()));
    }

    // ---------- Bean Validation on @Validated service/controller parameters ----------

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<FieldErrorItem> errors = ex.getConstraintViolations().stream()
                .map(v -> new FieldErrorItem(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return respond(ProblemDetailFactory.create(
                SharedErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                VALIDATION_DETAIL,
                request.getRequestURI(),
                errors));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return respond(ProblemDetailFactory.create(
                SharedErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                VALIDATION_DETAIL,
                request.getRequestURI(),
                List.of(new FieldErrorItem(ex.getName(), "has an invalid value"))));
    }

    // ---------- Database constraint violations: 409 without SQL details ----------

    /**
     * Duplicate keys (MySQL 1062) and check constraints (MySQL 3819) arrive here as
     * {@link DataIntegrityViolationException} (see {@code MySqlConstraintTranslationConfig}). The message contains
     * SQL, table, constraint and the offending value, possibly personal data, so neither the response nor the log
     * includes it; the log records the exception type and the database error code only.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn(
                "Data conflict on {} {}: {} (database error code {})",
                request.getMethod(),
                request.getRequestURI(),
                ex.getClass().getSimpleName(),
                databaseErrorCode(ex));
        return respond(ProblemDetailFactory.create(
                SharedErrorCode.DATA_CONFLICT, DATA_CONFLICT_DETAIL, request.getRequestURI()));
    }

    // ---------- Concurrent update detected by @Version (ADR-008) ----------

    /** Two requests changed the same row; the later commit fails here. Same response as a stale client version. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handleOptimisticLock(
            OptimisticLockingFailureException ex, HttpServletRequest request) {
        log.info("Optimistic lock conflict on {} {}", request.getMethod(), request.getRequestURI());
        return respond(ProblemDetailFactory.create(
                SharedErrorCode.CONFLICT, StaleVersionException.DETAIL, request.getRequestURI()));
    }

    // ---------- Anything else: 500 without details ----------

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return respond(
                ProblemDetailFactory.create(SharedErrorCode.INTERNAL_ERROR, INTERNAL_DETAIL, request.getRequestURI()));
    }

    // ---------- Spring MVC standard exceptions (overrides of ResponseEntityExceptionHandler) ----------

    /** Multipart uploads above {@code spring.servlet.multipart.max-file-size}: 413 in our format. */
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            org.springframework.web.multipart.MaxUploadSizeExceededException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return objectResponse(ProblemDetailFactory.create(
                SharedErrorCode.PAYLOAD_TOO_LARGE, "The file is larger than allowed.", path(request)));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldErrorItem> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::toItem)
                .toList();
        List<FieldErrorItem> globalErrors = ex.getBindingResult().getGlobalErrors().stream()
                .map(e -> new FieldErrorItem(e.getObjectName(), e.getDefaultMessage()))
                .toList();
        List<FieldErrorItem> all = new java.util.ArrayList<>(errors);
        all.addAll(globalErrors);
        return objectResponse(ProblemDetailFactory.create(
                SharedErrorCode.VALIDATION_FAILED, status, VALIDATION_DETAIL, path(request), all));
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldErrorItem> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldErrorItem(
                                result.getMethodParameter().getParameterName(), error.getDefaultMessage())))
                .toList();
        return objectResponse(ProblemDetailFactory.create(
                SharedErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, VALIDATION_DETAIL, path(request), errors));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return objectResponse(ProblemDetailFactory.create(
                SharedErrorCode.MALFORMED_REQUEST, status, MALFORMED_DETAIL, path(request), List.of()));
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return objectResponse(ProblemDetailFactory.create(
                SharedErrorCode.VALIDATION_FAILED,
                status,
                VALIDATION_DETAIL,
                path(request),
                List.of(new FieldErrorItem(ex.getParameterName(), "is required"))));
    }

    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
            HttpRequestMethodNotSupportedException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = objectResponse(ProblemDetailFactory.create(
                SharedErrorCode.METHOD_NOT_ALLOWED,
                status,
                "Method " + ex.getMethod() + " is not supported for this endpoint.",
                path(request),
                List.of()));
        HttpHeaders allowed = new HttpHeaders();
        allowed.putAll(response.getHeaders());
        if (ex.getSupportedHttpMethods() != null) {
            allowed.setAllow(ex.getSupportedHttpMethods());
        }
        return new ResponseEntity<>(response.getBody(), allowed, response.getStatusCode());
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return objectResponse(ProblemDetailFactory.create(
                SharedErrorCode.UNSUPPORTED_MEDIA_TYPE,
                status,
                "Content type is not supported. Use application/json.",
                path(request),
                List.of()));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotAcceptable(
            HttpMediaTypeNotAcceptableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return objectResponse(ProblemDetailFactory.create(
                SharedErrorCode.NOT_ACCEPTABLE,
                status,
                "The requested response type is not available.",
                path(request),
                List.of()));
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return objectResponse(ProblemDetailFactory.create(
                SharedErrorCode.RESOURCE_NOT_FOUND,
                status,
                "No endpoint exists at this path.",
                path(request),
                List.of()));
    }

    /** Fallback for any other Spring MVC exception: keep Spring's status, apply our shape. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (body instanceof ProblemDetail problem
                && problem.getProperties() != null
                && problem.getProperties().containsKey("code")) {
            return super.handleExceptionInternal(ex, body, headers, status, request);
        }
        ErrorCode code = status.is5xxServerError() ? SharedErrorCode.INTERNAL_ERROR : SharedErrorCode.MALFORMED_REQUEST;
        String detail = status.is5xxServerError() ? INTERNAL_DETAIL : "The request could not be processed.";
        if (status.is5xxServerError()) {
            log.error("Unexpected MVC error on {}", path(request), ex);
        }
        ProblemDetail problem = ProblemDetailFactory.create(code, status, detail, path(request), List.of());
        return super.handleExceptionInternal(ex, problem, headers, status, request);
    }

    // ---------- helpers ----------

    private static String databaseErrorCode(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof java.sql.SQLException sql) {
                return String.valueOf(sql.getErrorCode());
            }
        }
        return "unknown";
    }

    private static FieldErrorItem toItem(FieldError error) {
        return new FieldErrorItem(error.getField(), error.getDefaultMessage());
    }

    private static @Nullable String path(WebRequest request) {
        return request instanceof ServletWebRequest servlet
                ? servlet.getRequest().getRequestURI()
                : null;
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    private static ResponseEntity<Object> objectResponse(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }
}
