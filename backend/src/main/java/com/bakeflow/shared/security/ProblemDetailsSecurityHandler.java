package com.bakeflow.shared.security;

import com.bakeflow.shared.error.ErrorCode;
import com.bakeflow.shared.error.ProblemDetailFactory;
import com.bakeflow.shared.error.SharedErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes 401 (not authenticated) and 403 (not allowed) responses raised by the security filter chain in the
 * standard Problem Details format, the same as {@code GlobalExceptionHandler} uses for controller errors.
 */
@Component
public class ProblemDetailsSecurityHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    /** The one message for every 401, whatever the reason (missing, invalid, expired or wrong-type token). */
    public static final String UNAUTHORIZED_DETAIL = "Authentication is required.";

    private static final Logger log = LoggerFactory.getLogger(ProblemDetailsSecurityHandler.class);

    private final JsonMapper jsonMapper;

    public ProblemDetailsSecurityHandler(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException authException)
            throws IOException {
        // Token problems (expired, bad signature, wrong type, unknown claim …) are logged at DEBUG only. The client
        // gets the same generic answer every time, and the RFC 6750 challenge carries no error_description.
        log.debug(
                "Authentication failed on {} {}: {}",
                request.getMethod(),
                request.getRequestURI(),
                authException.getMessage());
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        writeProblem(request, response, SharedErrorCode.UNAUTHORIZED, UNAUTHORIZED_DETAIL);
    }

    @Override
    public void handle(
            HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException)
            throws IOException {
        writeProblem(
                request, response, SharedErrorCode.FORBIDDEN, "You do not have permission to access this resource.");
    }

    /**
     * Writes a Problem Details body from a filter (outside Spring MVC), for example the auth module's Origin check and
     * password-change gate. Responses are never cached.
     */
    public void writeProblem(HttpServletRequest request, HttpServletResponse response, ErrorCode code, String detail)
            throws IOException {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        ProblemDetail problem = ProblemDetailFactory.create(code, detail, request.getRequestURI());
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(response.getOutputStream(), problem);
    }
}
