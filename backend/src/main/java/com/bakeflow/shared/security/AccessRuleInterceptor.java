package com.bakeflow.shared.security;

import com.bakeflow.shared.error.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.reflect.Method;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Enforces an endpoint's access annotation <b>before</b> Spring MVC reads and validates the request body (TD-21), in
 * the fixed order of branch-access-control.md §3: authentication → permission → branch scope. So a caller without
 * the permission gets {@code 403} (or {@code 404} for another organization's branch) and never field errors.
 *
 * <p>Method security ({@code @PreAuthorize} meta-annotations) stays as a second layer. Handlers without an access
 * annotation are left alone here (production endpoints always have one: ArchUnit, ADR-042).
 */
public class AccessRuleInterceptor implements HandlerInterceptor {

    static final String BRANCH_ID = "branchId";

    private final ObjectProvider<BranchScopeGuard> branchScopeGuard;

    public AccessRuleInterceptor(ObjectProvider<BranchScopeGuard> branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        Method method = handlerMethod.getMethod();
        if (method.isAnnotationPresent(PublicEndpoint.class)) {
            return true;
        }
        RequiresPermission permission = method.getAnnotation(RequiresPermission.class);
        RequiresBranchPermission branchRead = method.getAnnotation(RequiresBranchPermission.class);
        RequiresBranchWritePermission branchWrite = method.getAnnotation(RequiresBranchWritePermission.class);
        boolean authenticatedOnly = method.isAnnotationPresent(AuthenticatedOnly.class);
        if (permission == null && branchRead == null && branchWrite == null && !authenticatedOnly) {
            return true;
        }

        // 1. authentication
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.isAuthenticated()) {
            throw new AuthenticationCredentialsNotFoundException("Authentication is required.");
        }

        // 2. permission
        String required = permission != null
                ? permission.value()
                : branchRead != null ? branchRead.value() : branchWrite != null ? branchWrite.value() : null;
        if (required != null && !hasAuthority(authentication, required)) {
            throw new AccessDeniedException("missing permission " + required);
        }

        // 3. branch scope (current data, BranchAccessService)
        if (branchRead != null || branchWrite != null) {
            long branchId = branchIdOf(request);
            BranchScopeGuard guard = branchScopeGuard.getIfAvailable();
            if (guard == null) {
                throw new IllegalStateException("No BranchScopeGuard bean: branch-scoped endpoints cannot be checked");
            }
            if (branchWrite != null) {
                guard.checkWrite(branchId);
            } else {
                guard.checkRead(branchId);
            }
        }
        return true;
    }

    private static boolean hasAuthority(Authentication authentication, String authority) {
        for (GrantedAuthority granted : authentication.getAuthorities()) {
            if (authority.equals(granted.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    /** The {@code {branchId}} URI template variable; a non-numeric value cannot name a branch (404). */
    private static long branchIdOf(HttpServletRequest request) {
        @SuppressWarnings("unchecked")
        Map<String, String> variables =
                (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        @Nullable String raw = variables == null ? null : variables.get(BRANCH_ID);
        if (raw == null) {
            throw new IllegalStateException("Branch-scoped endpoint without a {branchId} URI variable");
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new ResourceNotFoundException("Branch", "with this ID");
        }
    }
}
