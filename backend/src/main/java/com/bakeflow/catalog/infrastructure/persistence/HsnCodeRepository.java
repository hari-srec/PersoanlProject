package com.bakeflow.catalog.infrastructure.persistence;

import com.bakeflow.catalog.domain.HsnCode;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** HSN codes, scoped by organization. */
public interface HsnCodeRepository extends Repository<HsnCode, Long> {

    HsnCode save(HsnCode hsnCode);

    HsnCode saveAndFlush(HsnCode hsnCode);

    Optional<HsnCode> findByIdAndOrganizationId(Long id, Long organizationId);

    /** Locks the HSN row: serialises rate changes of this code (ADR-056). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from HsnCode h where h.id = :id and h.organizationId = :organizationId")
    Optional<HsnCode> findByIdAndOrganizationIdForUpdate(
            @Param("id") Long id, @Param("organizationId") Long organizationId);

    List<HsnCode> findAllByOrganizationIdOrderByCodeAsc(Long organizationId);

    List<HsnCode> findAllByOrganizationIdAndIdIn(Long organizationId, Collection<Long> ids);

    boolean existsByOrganizationIdAndCode(Long organizationId, String code);
}
