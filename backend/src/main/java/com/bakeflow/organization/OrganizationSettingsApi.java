package com.bakeflow.organization;

/**
 * Published read access to organization settings (ADR-044). Values are read from the database on every call, so a
 * change made through {@code PUT /api/v1/organization/settings} applies from the next operation.
 */
public interface OrganizationSettingsApi {

    /**
     * The current settings of an organization.
     *
     * @throws com.bakeflow.shared.error.ResourceNotFoundException if the organization has no settings row
     */
    OrganizationSettings settingsOf(long organizationId);
}
