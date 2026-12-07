package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.auth.domain.AuthErrorCode;
import com.bakeflow.shared.security.ProblemDetailsSecurityHandler;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * While a password change is required ({@code pcr} claim, ADR-039), only the staff auth endpoints (own profile, own
 * password, logout, refresh) and public operational endpoints may be called; everything else gets
 * {@code 403 AUTH_PASSWORD_CHANGE_REQUIRED}. The token's authorities are reduced as well (defence in depth).
 */
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    static final String DETAIL = "You must change your password before continuing.";

    private static final List<String> ALLOWED_PREFIXES =
            List.of("/api/v1/auth/staff/", "/api/v1/system/", "/actuator/health");

    private final ProblemDetailsSecurityHandler problemHandler;

    public PasswordChangeRequiredFilter(ProblemDetailsSecurityHandler problemHandler) {
        this.problemHandler = problemHandler;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.getPrincipal() instanceof AuthenticatedStaff staff
                && staff.passwordChangeRequired()
                && !isAllowed(request.getRequestURI())) {
            problemHandler.writeProblem(request, response, AuthErrorCode.PASSWORD_CHANGE_REQUIRED, DETAIL);
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean isAllowed(String path) {
        return ALLOWED_PREFIXES.stream().anyMatch(path::startsWith);
    }
}
