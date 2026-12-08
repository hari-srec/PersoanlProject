package com.bakeflow.organization.application;

import com.bakeflow.organization.OrganizationAccessApi;
import com.bakeflow.organization.OrganizationDirectoryApi;
import com.bakeflow.organization.domain.OrganizationErrorCode;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.shared.error.ForbiddenException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implements the published {@link OrganizationAccessApi} and {@link OrganizationDirectoryApi} (ADR-060). */
@Service
public class OrganizationDirectoryService implements OrganizationAccessApi, OrganizationDirectoryApi {

    private final OrganizationRepository organizations;
    private final BranchRepository branches;

    public OrganizationDirectoryService(OrganizationRepository organizations, BranchRepository branches) {
        this.organizations = organizations;
        this.branches = branches;
    }

    @Override
    @Transactional(readOnly = true)
    public void requireActive(long organizationId) {
        boolean active = organizations
                .findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", organizationId))
                .isActive();
        if (!active) {
            throw new ForbiddenException(OrganizationErrorCode.INACTIVE, OwnOrganization.INACTIVE_DETAIL);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OrganizationRef> findByDisplayName(String displayName) {
        return organizations
                .findByDisplayName(displayName)
                .map(o -> new OrganizationRef(Objects.requireNonNull(o.getId()), o.getDisplayName(), o.isActive()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BranchRef> branchesOf(long organizationId) {
        return branches.findAllByOrganizationIdOrderByCodeAsc(organizationId).stream()
                .map(b -> new BranchRef(Objects.requireNonNull(b.getId()), b.getCode(), b.getName(), b.isActive()))
                .toList();
    }
}
