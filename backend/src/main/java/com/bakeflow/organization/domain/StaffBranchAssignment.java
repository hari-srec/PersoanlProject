package com.bakeflow.organization.domain;

import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.Hibernate;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * A staff member works in a branch (FR-ADM-03, BR-14). Insert-or-delete only (no update, no version); history is in
 * {@code audit_log}. {@code staffUserId} is a plain ID because {@code staff_user} belongs to the auth module (no JPA
 * relation across modules); the composite foreign keys keep staff and branch in the same organization (ADR-049).
 */
@Entity
@Table(name = "staff_branch_assignment")
@EntityListeners(AuditingEntityListener.class)
public class StaffBranchAssignment implements OrganizationOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "staff_user_id", nullable = false, updatable = false)
    private Long staffUserId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private @Nullable Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false, length = 64)
    private @Nullable String createdBy;

    protected StaffBranchAssignment() {
        // for JPA
        this.organizationId = 0L;
        this.staffUserId = 0L;
        this.branchId = 0L;
    }

    private StaffBranchAssignment(Long organizationId, Long staffUserId, Long branchId) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.staffUserId = Objects.requireNonNull(staffUserId, "staffUserId");
        this.branchId = Objects.requireNonNull(branchId, "branchId");
    }

    /** Assigns a staff member to a branch of the same organization. */
    public static StaffBranchAssignment of(Long organizationId, Long staffUserId, Branch branch) {
        if (!organizationId.equals(branch.getOrganizationId())) {
            throw new IllegalArgumentException("branch belongs to another organization");
        }
        return new StaffBranchAssignment(organizationId, staffUserId, Objects.requireNonNull(branch.getId(), "id"));
    }

    public @Nullable Long getId() {
        return id;
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getStaffUserId() {
        return staffUserId;
    }

    public Long getBranchId() {
        return branchId;
    }

    public @Nullable Instant getCreatedAt() {
        return createdAt;
    }

    public @Nullable String getCreatedBy() {
        return createdBy;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || Hibernate.getClass(this) != Hibernate.getClass(other)) {
            return false;
        }
        return id != null && id.equals(((StaffBranchAssignment) other).id);
    }

    @Override
    public int hashCode() {
        return Hibernate.getClass(this).hashCode();
    }
}
