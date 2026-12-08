package com.bakeflow.shared.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * The current caller's permissions, as resolved from current data for this request (the granted authorities, ADR-042).
 * For decisions inside a service that an access annotation cannot express, for example "show costs only with
 * {@code CATALOG_COST_VIEW}" (ADR-057). Outside a request (jobs, seeders) the caller has no permissions.
 */
@Component
public class CurrentPermissions {

    public boolean has(String permission) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getAuthorities().stream().anyMatch(a -> permission.equals(a.getAuthority()));
    }
}
