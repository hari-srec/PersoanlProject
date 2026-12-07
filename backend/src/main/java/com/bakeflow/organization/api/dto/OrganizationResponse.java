package com.bakeflow.organization.api.dto;

import java.time.Instant;

/** organization-api.md §3. */
public record OrganizationResponse(
        Long id,
        String legalName,
        String displayName,
        String gstin,
        String stateCode,
        String stateName,
        AddressResponse address,
        String phone,
        String email,
        boolean active,
        long version,
        Instant createdAt,
        Instant updatedAt) {}
