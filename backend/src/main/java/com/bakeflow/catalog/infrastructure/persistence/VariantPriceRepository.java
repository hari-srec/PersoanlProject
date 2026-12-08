package com.bakeflow.catalog.infrastructure.persistence;

import com.bakeflow.catalog.domain.VariantPrice;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Price history of variants, scoped by organization (ADR-056). */
public interface VariantPriceRepository extends Repository<VariantPrice, Long> {

    VariantPrice save(VariantPrice period);

    void delete(VariantPrice period);

    void flush();

    /** Newest first; the first element is the latest period. */
    List<VariantPrice> findAllByOrganizationIdAndVariantIdOrderByEffectiveFromDesc(Long organizationId, Long variantId);

    Optional<VariantPrice> findByIdAndOrganizationId(Long id, Long organizationId);

    /** Locking read of the history (newest first), to be used after the variant row lock (ADR-056). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from VariantPrice p where p.organizationId = :organizationId and p.variantId = :variantId"
            + " order by p.effectiveFrom desc")
    List<VariantPrice> findHistoryForUpdate(
            @Param("organizationId") Long organizationId, @Param("variantId") Long variantId);

    /** Periods of these variants that are in force at {@code at} or start later (current and scheduled). */
    @Query("select p from VariantPrice p where p.organizationId = :organizationId and p.variantId in :variantIds"
            + " and (p.effectiveTo is null or p.effectiveTo > :at)")
    List<VariantPrice> findCurrentAndScheduled(
            @Param("organizationId") Long organizationId,
            @Param("variantIds") Collection<Long> variantIds,
            @Param("at") Instant at);

    /** The period in force at {@code at}: {@code from <= at < to}. */
    @Query("select p from VariantPrice p where p.organizationId = :organizationId and p.variantId = :variantId"
            + " and p.effectiveFrom <= :at and (p.effectiveTo is null or p.effectiveTo > :at)")
    Optional<VariantPrice> findInForceAt(
            @Param("organizationId") Long organizationId, @Param("variantId") Long variantId, @Param("at") Instant at);
}
