package com.bakeflow.catalog.application;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.organization.OrganizationAccessApi;
import com.bakeflow.shared.error.ResourceNotFoundException;
import org.springframework.stereotype.Component;

/** The caller's organization, which must exist and be active (current data, ADR-049/060). */
@Component
class CatalogScope {

    private final OrganizationAccessApi organizationAccess;

    CatalogScope(OrganizationAccessApi organizationAccess) {
        this.organizationAccess = organizationAccess;
    }

    long organizationOf(AuthenticatedStaff caller) {
        Long organizationId = caller.organizationId();
        if (organizationId == null) {
            throw new ResourceNotFoundException("Organization", "of this account");
        }
        organizationAccess.requireActive(organizationId);
        return organizationId;
    }
}
