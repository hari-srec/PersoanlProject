package com.bakeflow.organization.application;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.OrganizationErrorCode;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.shared.error.ForbiddenException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import org.springframework.stereotype.Component;

/**
 * Resolves the caller's own organization from current data (ADR-048/049): the ID comes from the access token, the
 * active flag from the database on every request, so deactivation takes effect on the next request.
 */
@Component
class OwnOrganization {

    static final String INACTIVE_DETAIL = "Your organization is inactive. Contact the platform administrator.";

    private final OrganizationRepository organizations;

    OwnOrganization(OrganizationRepository organizations) {
        this.organizations = organizations;
    }

    /** The caller's organization, which must exist and be active. Call inside a transaction. */
    Organization requireActive(AuthenticatedStaff caller) {
        Long organizationId = caller.organizationId();
        if (organizationId == null) {
            // SUPER_ADMIN has no organization (it never holds the own-organization permissions either)
            throw new ResourceNotFoundException("Organization", "of this account");
        }
        Organization organization = organizations
                .findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", "of this account"));
        if (!organization.isActive()) {
            throw new ForbiddenException(OrganizationErrorCode.INACTIVE, INACTIVE_DETAIL);
        }
        return organization;
    }
}
