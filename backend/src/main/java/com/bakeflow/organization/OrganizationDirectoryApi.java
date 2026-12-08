package com.bakeflow.organization;

import java.util.List;
import java.util.Optional;

/** Read-only directory of organizations and their branches (ADR-060): dev seeders, later reports. */
public interface OrganizationDirectoryApi {

    record OrganizationRef(long id, String displayName, boolean active) {}

    record BranchRef(long id, String code, String name, boolean active) {}

    Optional<OrganizationRef> findByDisplayName(String displayName);

    /** All branches (active and inactive), sorted by code. */
    List<BranchRef> branchesOf(long organizationId);
}
