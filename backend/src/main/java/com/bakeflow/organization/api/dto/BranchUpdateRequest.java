package com.bakeflow.organization.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code PUT /api/v1/branches/{branchId}}. The branch code is immutable (ADR-045): a {@code code} property is
 * rejected with a field error instead of being silently ignored.
 */
public record BranchUpdateRequest(
        @Null(message = "cannot be changed") @Nullable String code,
        @NotBlank @Size(max = 100) String name,
        @NotNull @Valid AddressRequest address,

        @NotBlank @Pattern(regexp = ValidationPatterns.E164, message = ValidationPatterns.E164_MESSAGE)
        String phone,

        @NotNull Boolean hasPickup,
        @NotNull Boolean hasDelivery,
        @NotNull @PositiveOrZero Long version) {}
