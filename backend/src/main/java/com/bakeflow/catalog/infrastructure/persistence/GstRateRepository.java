package com.bakeflow.catalog.infrastructure.persistence;

import com.bakeflow.catalog.domain.GstRate;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** GST rate history, scoped by organization. */
public interface GstRateRepository extends Repository<GstRate, Long> {

    GstRate save(GstRate rate);

    void delete(GstRate rate);

    void flush();

    /** Newest first; the first element is the latest period. */
    List<GstRate> findAllByOrganizationIdAndHsnCodeIdOrderByEffectiveFromDesc(Long organizationId, Long hsnCodeId);

    List<GstRate> findAllByOrganizationIdAndHsnCodeIdIn(Long organizationId, Collection<Long> hsnCodeIds);

    Optional<GstRate> findByIdAndOrganizationId(Long id, Long organizationId);

    /** The rate in force on an IST business date: {@code from <= date < to}. */
    @Query("select r from GstRate r where r.organizationId = :organizationId and r.hsnCodeId = :hsnCodeId"
            + " and r.effectiveFrom <= :date and (r.effectiveTo is null or r.effectiveTo > :date)")
    Optional<GstRate> findInForceOn(
            @Param("organizationId") Long organizationId,
            @Param("hsnCodeId") Long hsnCodeId,
            @Param("date") LocalDate date);
}
