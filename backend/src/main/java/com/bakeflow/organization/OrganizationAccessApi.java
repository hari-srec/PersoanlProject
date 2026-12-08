package com.bakeflow.organization;

/**
 * Organization status for other modules (ADR-060), read from current data on every call.
 */
public interface OrganizationAccessApi {

    /**
     * Returns normally when the organization exists and is active.
     *
     * @throws com.bakeflow.shared.error.ResourceNotFoundException unknown organization
     * @throws com.bakeflow.shared.error.ForbiddenException {@code ORGANIZATION_INACTIVE}
     */
    void requireActive(long organizationId);
}
