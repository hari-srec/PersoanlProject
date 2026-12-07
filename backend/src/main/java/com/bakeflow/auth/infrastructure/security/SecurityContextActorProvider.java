package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.shared.security.CurrentActor;
import com.bakeflow.shared.security.CurrentActorProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * The real actor (replaces the Phase 2 {@code SystemActorProvider}, TD-03): {@code STAFF:<id>} with the role code for
 * an authenticated staff request, otherwise {@code SYSTEM} (scheduled jobs, start-up tasks). ADR-043.
 */
@Component
public class SecurityContextActorProvider implements CurrentActorProvider {

    @Override
    public CurrentActor currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedStaff staff) {
            return CurrentActor.staff(staff.staffUserId(), staff.roleCode());
        }
        return CurrentActor.SYSTEM;
    }
}
