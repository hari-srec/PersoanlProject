package com.bakeflow.organization.infrastructure.persistence;

import com.bakeflow.organization.domain.Organization;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Organizations (the tenant root, so look-up by ID is allowed). Platform-wide queries are used only by SUPER_ADMIN
 * endpoints.
 */
public interface OrganizationRepository extends Repository<Organization, Long> {

    Organization save(Organization organization);

    Optional<Organization> findById(Long id);

    /**
     * Locks the organization row ({@code SELECT … FOR UPDATE}) so that concurrent role changes and deactivations
     * inside one organization are serialised (ADR-047: the last active ORG_ADMIN rule is race-safe).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Organization o where o.id = :id")
    Optional<Organization> findByIdForUpdate(@Param("id") Long id);

    boolean existsByGstin(String gstin);

    boolean existsByGstinAndIdNot(String gstin, Long id);

    List<Organization> findAllByOrderByDisplayNameAsc();
}
