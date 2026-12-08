package com.bakeflow.catalog.api.dto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** A variant with its current and next price. Never contains cost data (ADR-057). */
public record VariantResponse(
        Long id,
        Long productId,
        String sku,
        String name,
        int displayOrder,
        boolean active,
        @Nullable PriceResponse currentPrice,
        @Nullable PriceResponse nextPrice,
        long version,
        Instant createdAt,
        Instant updatedAt) {}
