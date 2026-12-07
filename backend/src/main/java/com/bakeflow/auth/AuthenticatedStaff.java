package com.bakeflow.auth;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The signed-in staff user of the current request, built from a validated access token (ADR-023, ADR-036). Other
 * modules use it (from 3.2) for organization and branch scope checks.
 *
 * @param staffUserId {@code staff_user.id}
 * @param organizationId the user's organization; {@code null} for SUPER_ADMIN
 * @param roleCode for example {@code BRANCH_MANAGER}
 * @param sessionId {@code staff_session.id} ({@code sid} claim)
 * @param passwordChangeRequired {@code pcr} claim: only own-profile and own-password actions are allowed
 */
public record AuthenticatedStaff(
        long staffUserId,
        @Nullable Long organizationId,
        String roleCode,
        long sessionId,
        boolean passwordChangeRequired) {

    public AuthenticatedStaff {
        Objects.requireNonNull(roleCode, "roleCode");
    }
}
