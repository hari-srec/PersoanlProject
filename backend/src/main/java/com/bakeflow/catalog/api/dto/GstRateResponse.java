package com.bakeflow.catalog.api.dto;

import com.bakeflow.catalog.domain.PeriodStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

public record GstRateResponse(
        Long id,
        BigDecimal rate,
        LocalDate effectiveFrom,
        @Nullable LocalDate effectiveTo,
        PeriodStatus status) {}
