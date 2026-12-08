package com.bakeflow.inventory.application;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.inventory.domain.InventoryErrorCode;
import com.bakeflow.organization.OrganizationAccessApi;
import com.bakeflow.organization.OrganizationDirectoryApi;
import com.bakeflow.organization.OrganizationDirectoryApi.BranchRef;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import org.springframework.stereotype.Component;

/** The caller's organization (must be active) and branch look-ups from current data (ADR-049, ADR-060). */
@Component
class InventoryScope {

    private final OrganizationAccessApi organizationAccess;
    private final OrganizationDirectoryApi directory;

    InventoryScope(OrganizationAccessApi organizationAccess, OrganizationDirectoryApi directory) {
        this.organizationAccess = organizationAccess;
        this.directory = directory;
    }

    long organizationOf(AuthenticatedStaff caller) {
        Long organizationId = caller.organizationId();
        if (organizationId == null) {
            throw new ResourceNotFoundException("Organization", "of this account");
        }
        organizationAccess.requireActive(organizationId);
        return organizationId;
    }

    /** The branch of the organization; unknown or another organization's → 404. */
    BranchRef branchOf(long organizationId, long branchId) {
        return directory.branchesOf(organizationId).stream()
                .filter(b -> b.id() == branchId)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Branch", branchId));
    }

    /** As {@link #branchOf}, and the branch must be active (stock writes through {@code InventoryApi}). */
    BranchRef activeBranchOf(long organizationId, long branchId) {
        BranchRef branch = branchOf(organizationId, branchId);
        if (!branch.active()) {
            throw new BusinessRuleException(
                    InventoryErrorCode.BRANCH_INACTIVE, "Branch " + branch.code() + " is inactive.");
        }
        return branch;
    }
}
