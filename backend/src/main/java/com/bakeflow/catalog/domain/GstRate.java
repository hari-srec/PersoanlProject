package com.bakeflow.catalog.domain;

import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Total GST percentage of an HSN code for the IST business days {@code [effectiveFrom, effectiveTo)} (ADR-006,
 * ADR-056). Rates are data entered by the admin, never decided by BakeFlow (AS-05).
 */
@Entity
@Table(name = "gst_rate")
public class GstRate extends BaseEntity implements OrganizationOwned {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "hsn_code_id", nullable = false, updatable = false)
    private Long hsnCodeId;

    @Column(name = "rate", nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal rate;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private @Nullable LocalDate effectiveTo;

    protected GstRate() {
        this.organizationId = 0L;
        this.hsnCodeId = 0L;
        this.rate = BigDecimal.ZERO;
        this.effectiveFrom = LocalDate.EPOCH;
    }

    private GstRate(Long organizationId, Long hsnCodeId, BigDecimal rate, LocalDate effectiveFrom) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.hsnCodeId = Objects.requireNonNull(hsnCodeId, "hsnCodeId");
        BigDecimal scaled = rate.setScale(2, RoundingMode.HALF_UP);
        if (scaled.signum() < 0 || scaled.compareTo(HUNDRED) >= 0) {
            throw new IllegalArgumentException("rate must be at least 0 and below 100");
        }
        this.rate = scaled;
        this.effectiveFrom = Objects.requireNonNull(effectiveFrom, "effectiveFrom");
    }

    /** A new open period; the caller has validated it with {@link Periods#requireNewStart}. */
    public static GstRate open(Long organizationId, Long hsnCodeId, BigDecimal rate, LocalDate effectiveFrom) {
        return new GstRate(organizationId, hsnCodeId, rate, effectiveFrom);
    }

    /** Ends this period where the next one starts. */
    public void closeAt(LocalDate nextStart) {
        if (!nextStart.isAfter(effectiveFrom)) {
            throw new IllegalArgumentException("a period must end after it starts");
        }
        this.effectiveTo = nextStart;
    }

    /** Makes this period open-ended again (its successor was cancelled before it started). */
    public void reopen() {
        this.effectiveTo = null;
    }

    public boolean appliesOn(LocalDate businessDate) {
        return Periods.contains(effectiveFrom, effectiveTo, businessDate);
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getHsnCodeId() {
        return hsnCodeId;
    }

    public BigDecimal getRate() {
        return rate;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public @Nullable LocalDate getEffectiveTo() {
        return effectiveTo;
    }
}
