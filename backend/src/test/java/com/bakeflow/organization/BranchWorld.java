package com.bakeflow.organization;

import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.organization.domain.Branch;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.StaffBranchAssignment;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import java.util.Objects;

/**
 * A fresh organization for branch tests: branches ANN (Anna Nagar), TNG (T. Nagar), VEL (Velachery); an ORG_ADMIN;
 * a manager and a staff member at TNG; a staff member at ANN. Everyone's password is {@link OrganizationApi#PASSWORD}.
 */
public final class BranchWorld {

    public final long organizationId;
    public final Branch ann;
    public final Branch tng;
    public final Branch vel;
    public final StaffUser admin;
    public final StaffUser tngManager;
    public final StaffUser tngStaff;
    public final StaffUser annStaff;
    private final StaffBranchAssignmentRepository assignments;

    private BranchWorld(
            Organization organization,
            OrganizationApi api,
            BranchRepository branches,
            StaffBranchAssignmentRepository assignments) {
        this.organizationId = Objects.requireNonNull(organization.getId());
        this.assignments = assignments;
        this.ann = TestOrganizations.createBranch(branches, organizationId, "ANN", "Anna Nagar");
        this.tng = TestOrganizations.createBranch(branches, organizationId, "TNG", "T. Nagar");
        this.vel = TestOrganizations.createBranch(branches, organizationId, "VEL", "Velachery");
        this.admin = api.staff("ORG_ADMIN", organizationId);
        this.tngManager = api.staff("BRANCH_MANAGER", organizationId);
        this.tngStaff = api.staff("BRANCH_STAFF", organizationId);
        this.annStaff = api.staff("BRANCH_STAFF", organizationId);
        assign(tngManager, tng);
        assign(tngStaff, tng);
        assign(annStaff, ann);
    }

    public static BranchWorld create(
            OrganizationApi api,
            OrganizationRepository organizations,
            OrganizationSettingRepository settings,
            BranchRepository branches,
            StaffBranchAssignmentRepository assignments,
            String displayName) {
        return new BranchWorld(
                TestOrganizations.create(organizations, settings, displayName), api, branches, assignments);
    }

    public StaffBranchAssignment assign(StaffUser staff, Branch branch) {
        return assignments.save(StaffBranchAssignment.of(organizationId, staff.getId(), branch));
    }

    public void unassign(StaffUser staff, Branch branch) {
        assignments.findAllByOrganizationIdAndStaffUserId(organizationId, staff.getId()).stream()
                .filter(a -> a.getBranchId().equals(branch.getId()))
                .forEach(assignments::delete);
    }
}
