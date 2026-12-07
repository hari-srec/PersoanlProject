package com.bakeflow.organization.domain;

import com.bakeflow.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.LocalTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/** One weekday row of a branch's schedule (seven per branch, updated in place; ADR-046). Managed by {@link Branch}. */
@Entity
@Table(name = "branch_opening_hours")
public class BranchOpeningHours extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false, updatable = false)
    private @Nullable Branch branch;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "day_of_week", nullable = false, updatable = false)
    private int dayOfWeek;

    @Column(name = "is_closed", nullable = false)
    private boolean closed;

    @Column(name = "opens_at")
    private @Nullable LocalTime opensAt;

    @Column(name = "closes_at")
    private @Nullable LocalTime closesAt;

    protected BranchOpeningHours() {
        // for JPA
    }

    BranchOpeningHours(Branch branch, DailyHours hours) {
        this.branch = branch;
        this.dayOfWeek = hours.day().getValue();
        apply(hours);
    }

    /** Copies times from an already validated value; the weekday stays the same. */
    final void apply(DailyHours hours) {
        if (hours.day().getValue() != dayOfWeek) {
            throw new IllegalArgumentException("hours for " + hours.day() + " applied to day " + dayOfWeek);
        }
        this.closed = hours.closed();
        this.opensAt = hours.opensAt();
        this.closesAt = hours.closesAt();
    }

    public DayOfWeek getDayOfWeek() {
        return DayOfWeek.of(dayOfWeek);
    }

    public DailyHours toDailyHours() {
        return new DailyHours(getDayOfWeek(), closed, opensAt, closesAt);
    }

    public boolean isClosed() {
        return closed;
    }

    public @Nullable LocalTime getOpensAt() {
        return opensAt;
    }

    public @Nullable LocalTime getClosesAt() {
        return closesAt;
    }
}
