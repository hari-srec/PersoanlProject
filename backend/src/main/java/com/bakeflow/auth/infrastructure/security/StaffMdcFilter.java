package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.auth.AuthenticatedStaff;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Adds {@code staffId} and {@code sessionId} to the logging context once the request is authenticated (NFR-45), next
 * to {@code correlationId}. Registered inside the security filter chain only (not as a servlet filter bean).
 */
public class StaffMdcFilter extends OncePerRequestFilter {

    public static final String MDC_STAFF_ID = "staffId";
    public static final String MDC_SESSION_ID = "sessionId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean added = false;
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedStaff staff) {
            MDC.put(MDC_STAFF_ID, Long.toString(staff.staffUserId()));
            MDC.put(MDC_SESSION_ID, Long.toString(staff.sessionId()));
            added = true;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            if (added) {
                MDC.remove(MDC_STAFF_ID);
                MDC.remove(MDC_SESSION_ID);
            }
        }
    }
}
