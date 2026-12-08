package com.bakeflow.catalog.api.dto;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** An HSN code with its rate history (newest first) and the rate in force today (IST). */
public record HsnCodeResponse(
        Long id,
        String code,
        String description,
        @Nullable GstRateResponse currentRate,
        List<GstRateResponse> rates,
        long version,
        Instant createdAt,
        Instant updatedAt) {}
