package com.bakeflow.catalog.domain;

import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import com.bakeflow.shared.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * An amount of a variant valid for the UTC instants {@code [effectiveFrom, effectiveTo)} (ADR-056): base of
 * {@link VariantPrice} and {@link VariantCost}. Only {@code effectiveTo} ever changes.
 */
@MappedSuperclass
public abstract class InstantPeriod extends BaseEntity implements OrganizationOwned {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private Instant effectiveFrom;

    @Column(name = "effective_to")
    private @Nullable Instant effectiveTo;

    protected InstantPeriod() {
        this.organizationId = 0L;
        this.variantId = 0L;
        this.amount = BigDecimal.ZERO;
        this.effectiveFrom = Instant.EPOCH;
    }

    protected InstantPeriod(Long organizationId, Long variantId, BigDecimal amount, Instant effectiveFrom) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.variantId = Objects.requireNonNull(variantId, "variantId");
        this.amount = Money.round(amount);
        this.effectiveFrom = Objects.requireNonNull(effectiveFrom, "effectiveFrom");
    }

    public void closeAt(Instant nextStart) {
        if (!nextStart.isAfter(effectiveFrom)) {
            throw new IllegalArgumentException("a period must end after it starts");
        }
        this.effectiveTo = nextStart;
    }

    public void reopen() {
        this.effectiveTo = null;
    }

    public boolean appliesAt(Instant at) {
        return Periods.contains(effectiveFrom, effectiveTo, at);
    }

    public PeriodStatus statusAt(Instant now) {
        return Periods.status(effectiveFrom, effectiveTo, now);
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getVariantId() {
        return variantId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Instant getEffectiveFrom() {
        return effectiveFrom;
    }

    public @Nullable Instant getEffectiveTo() {
        return effectiveTo;
    }
}
