package com.bakeflow.catalog.api.dto;

import com.bakeflow.catalog.domain.PeriodStatus;
import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Standard cost period; returned only by {@code /variants/{variantId}/costs} (ADR-057). */
public record CostResponse(
        Long id,
        BigDecimal amount,
        Instant effectiveFrom,
        @Nullable Instant effectiveTo,
        PeriodStatus status) {}
