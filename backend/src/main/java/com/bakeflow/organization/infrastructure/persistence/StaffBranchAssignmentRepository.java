package com.bakeflow.organization.infrastructure.persistence;

import com.bakeflow.organization.domain.StaffBranchAssignment;
import java.util.Collection;
import java.util.List;
import org.springframework.data.repository.Repository;

/** Staff-to-branch assignments, always scoped by organization (ADR-049). */
public interface StaffBranchAssignmentRepository extends Repository<StaffBranchAssignment, Long> {

    StaffBranchAssignment save(StaffBranchAssignment assignment);

    void delete(StaffBranchAssignment assignment);

    List<StaffBranchAssignment> findAllByOrganizationIdAndStaffUserId(Long organizationId, Long staffUserId);

    List<StaffBranchAssignment> findAllByOrganizationIdAndStaffUserIdIn(
            Long organizationId, Collection<Long> staffUserIds);

    List<StaffBranchAssignment> findAllByOrganizationIdAndBranchId(Long organizationId, Long branchId);

    boolean existsByOrganizationIdAndStaffUserIdAndBranchId(Long organizationId, Long staffUserId, Long branchId);
}
