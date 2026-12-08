package com.bakeflow.catalog.infrastructure.persistence;

import com.bakeflow.catalog.domain.BranchVariantAvailability;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Branch availability, scoped by organization (and branch). */
public interface BranchVariantAvailabilityRepository extends Repository<BranchVariantAvailability, Long> {

    BranchVariantAvailability save(BranchVariantAvailability availability);

    BranchVariantAvailability saveAndFlush(BranchVariantAvailability availability);

    Optional<BranchVariantAvailability> findByOrganizationIdAndBranchIdAndVariantId(
            Long organizationId, Long branchId, Long variantId);

    List<BranchVariantAvailability> findAllByOrganizationIdAndBranchId(Long organizationId, Long branchId);
}
