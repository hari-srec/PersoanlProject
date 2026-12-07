package com.bakeflow.organization.infrastructure.persistence;

import com.bakeflow.organization.domain.Branch;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Branches; every look-up takes the organization ID (ADR-049), so another organization's branch is never found. */
public interface BranchRepository extends Repository<Branch, Long> {

    Branch save(Branch branch);

    Optional<Branch> findByIdAndOrganizationId(Long id, Long organizationId);

    List<Branch> findAllByOrganizationIdOrderByNameAsc(Long organizationId);

    List<Branch> findAllByOrganizationIdOrderByCodeAsc(Long organizationId);

    /** Saves and flushes, so the response carries the new {@code version} and timestamps. */
    Branch saveAndFlush(Branch branch);

    List<Branch> findAllByOrganizationIdAndIdIn(Long organizationId, Collection<Long> ids);

    /** Includes deactivated branches: codes are never reused (ADR-045). */
    boolean existsByOrganizationIdAndCode(Long organizationId, String code);

    boolean existsByOrganizationIdAndName(Long organizationId, String name);

    boolean existsByOrganizationIdAndNameAndIdNot(Long organizationId, String name, Long id);
}
