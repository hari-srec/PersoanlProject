package com.bakeflow.organization;

import java.util.List;

/**
 * Branch access of the current caller (ADR-048), from <b>current database data</b> on every request (organization
 * status, branch, assignments), cached at most for one request. Never accepts a staff or organization ID: the caller
 * comes from the security context. Bean name {@code branchAccess} (used by the branch access annotations).
 *
 * <p>Failures throw: unknown branch or another organization's → {@code 404}; own organization but not assigned or
 * (branch roles) inactive → {@code 403 ORGANIZATION_BRANCH_ACCESS_DENIED}; caller's organization inactive →
 * {@code 403 ORGANIZATION_INACTIVE}; write to an inactive branch → {@code 409 ORGANIZATION_BRANCH_INACTIVE}.
 */
public interface BranchAccessApi {

    /** Reads: ORG_ADMIN may read inactive branches of its organization. Returns {@code true} or throws. */
    boolean canRead(long branchId);

    /** Writes: as {@link #canRead}, and the branch must be active. Returns {@code true} or throws. */
    boolean canWrite(long branchId);

    /** For application services called by other modules (defence in depth); same rules as {@link #canRead}. */
    void requireAccess(long branchId);

    /**
     * Branches the caller may use, sorted by code: ORG_ADMIN all branches of its organization (active and inactive),
     * branch roles their assigned active branches. Empty for callers without an organization.
     */
    List<AccessibleBranch> accessibleBranches();
}
