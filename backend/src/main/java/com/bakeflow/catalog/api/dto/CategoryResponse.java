package com.bakeflow.catalog.api.dto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record CategoryResponse(
        Long id,
        String name,
        @Nullable String description,
        int displayOrder,
        boolean active,
        long productCount,
        long version,
        Instant createdAt,
        Instant updatedAt) {}
