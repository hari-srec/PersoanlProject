package com.bakeflow.organization.application;

import com.bakeflow.auth.AuthenticatedStaff;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** The signed-in staff member of the current request (from the validated access token). */
final class CurrentCaller {

    static final String ORG_ADMIN = "ORG_ADMIN";

    private CurrentCaller() {}

    static AuthenticatedStaff require() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedStaff staff) {
            return staff;
        }
        throw new AuthenticationCredentialsNotFoundException("Authentication is required.");
    }
}
