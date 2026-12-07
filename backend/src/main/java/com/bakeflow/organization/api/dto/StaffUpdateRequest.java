package com.bakeflow.organization.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Body of {@code PUT /api/v1/staff/{staffId}}: profile only. */
public record StaffUpdateRequest(
        @NotBlank @Size(max = 150) String fullName,

        @Size(max = 254)
        @Pattern(regexp = ValidationPatterns.EMAIL, message = ValidationPatterns.EMAIL_MESSAGE)
        @Nullable
        String email,

        @NotNull @PositiveOrZero Long version) {}
