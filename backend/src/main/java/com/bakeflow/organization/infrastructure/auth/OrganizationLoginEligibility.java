package com.bakeflow.organization.infrastructure.auth;

import com.bakeflow.auth.StaffLoginEligibility;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** Staff of an inactive organization cannot log in or refresh (ADR-050, OQ-46). Runs in auth's transaction. */
@Component
class OrganizationLoginEligibility implements StaffLoginEligibility {

    static final String ORGANIZATION_INACTIVE = "ORGANIZATION_INACTIVE";

    private final OrganizationRepository organizations;

    OrganizationLoginEligibility(OrganizationRepository organizations) {
        this.organizations = organizations;
    }

    @Override
    public Optional<String> refusalReason(@Nullable Long organizationId) {
        if (organizationId == null) {
            return Optional.empty(); // SUPER_ADMIN
        }
        boolean active = organizations
                .findById(organizationId)
                .map(Organization::isActive)
                .orElse(false);
        return active ? Optional.empty() : Optional.of(ORGANIZATION_INACTIVE);
    }
}
