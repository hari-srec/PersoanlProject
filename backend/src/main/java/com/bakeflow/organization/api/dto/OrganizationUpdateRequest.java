package com.bakeflow.organization.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Body of {@code PUT /api/v1/platform/organizations/{id}} and {@code PUT /api/v1/organization}. */
public record OrganizationUpdateRequest(
        @NotBlank @Size(max = 200) String legalName,
        @NotBlank @Size(max = 150) String displayName,
        @NotBlank @Size(max = 20) String gstin,
        @NotNull @Valid AddressRequest address,

        @NotBlank @Pattern(regexp = ValidationPatterns.E164, message = ValidationPatterns.E164_MESSAGE)
        String phone,

        @NotBlank
        @Size(max = 254)
        @Pattern(regexp = ValidationPatterns.EMAIL, message = ValidationPatterns.EMAIL_MESSAGE)
        String email,

        @NotNull @PositiveOrZero Long version) {}
