package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.auth.domain.AuthErrorCode;
import com.bakeflow.shared.security.ProblemDetailsSecurityHandler;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * ADR-038: {@code POST} login, refresh and logout must carry an allowed {@code Origin}. Otherwise
 * {@code 403 AUTH_ORIGIN_REJECTED} in the standard format with {@code Cache-Control: no-store}.
 */
public class AuthOriginFilter extends OncePerRequestFilter {

    static final Set<String> PROTECTED_PATHS = Set.of(
            RefreshCookieFactory.PATH + "/login",
            RefreshCookieFactory.PATH + "/refresh",
            RefreshCookieFactory.PATH + "/logout");
    static final String DETAIL = "This request must come from the BakeFlow application.";

    private final AllowedOriginVerifier verifier;
    private final ProblemDetailsSecurityHandler problemHandler;

    public AuthOriginFilter(AllowedOriginVerifier verifier, ProblemDetailsSecurityHandler problemHandler) {
        this.verifier = verifier;
        this.problemHandler = problemHandler;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && PROTECTED_PATHS.contains(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!verifier.isAllowed(request.getHeader(HttpHeaders.ORIGIN))) {
            problemHandler.writeProblem(request, response, AuthErrorCode.ORIGIN_REJECTED, DETAIL);
            return;
        }
        chain.doFilter(request, response);
    }
}
