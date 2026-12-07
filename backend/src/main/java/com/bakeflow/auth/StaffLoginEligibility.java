package com.bakeflow.auth;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Service-provider interface (ADR-050): other modules can refuse login and refresh for reasons auth does not know,
 * without auth depending on them. The organization module refuses staff of an inactive organization.
 *
 * <p>Called inside the login/refresh transaction. A refusal returns the generic login or refresh failure to the
 * client; the reason goes to the audit log only.
 */
public interface StaffLoginEligibility {

    /**
     * Why the staff member may not log in or refresh now, for example {@code ORGANIZATION_INACTIVE}, or empty when
     * this check allows it.
     *
     * @param organizationId the staff member's organization; {@code null} for SUPER_ADMIN
     */
    Optional<String> refusalReason(@Nullable Long organizationId);
}
