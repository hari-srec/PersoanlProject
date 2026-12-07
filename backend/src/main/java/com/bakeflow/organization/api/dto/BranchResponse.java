package com.bakeflow.organization.api.dto;

import java.time.Instant;
import java.util.List;

/** branch-api.md §3. */
public record BranchResponse(
        Long id,
        String code,
        String name,
        AddressResponse address,
        String phone,
        boolean hasPickup,
        boolean hasDelivery,
        boolean active,
        List<OpeningHoursDto> openingHours,
        long version,
        Instant createdAt,
        Instant updatedAt) {}
