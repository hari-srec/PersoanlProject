package com.bakeflow.catalog.api.dto;

import com.bakeflow.catalog.domain.PeriodStatus;
import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record PriceResponse(
        Long id,
        BigDecimal amount,
        Instant effectiveFrom,
        @Nullable Instant effectiveTo,
        PeriodStatus status) {}
