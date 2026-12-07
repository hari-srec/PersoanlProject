package com.bakeflow.organization.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code POST /api/v1/branches}. The code is rejected, not converted, when not three capital letters (it
 * becomes the invoice prefix). Missing {@code openingHours} means 07:00–21:00 every day.
 */
public record BranchCreateRequest(
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be exactly three capital letters")
        String code,

        @NotBlank @Size(max = 100) String name,
        @NotNull @Valid AddressRequest address,

        @NotBlank @Pattern(regexp = ValidationPatterns.E164, message = ValidationPatterns.E164_MESSAGE)
        String phone,

        @Nullable Boolean hasPickup,
        @Nullable Boolean hasDelivery,

        @Size(min = 7, max = 7, message = "must contain the seven days") @Nullable
        List<@NotNull @Valid OpeningHoursDto> openingHours) {}
