package com.bakeflow.organization.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Postal address in a request (organization-api.md §4). */
public record AddressRequest(
        @NotBlank @Size(max = 150) String line1,
        @Size(max = 150) @Nullable String line2,
        @NotBlank @Size(max = 80) String city,

        @NotBlank @Pattern(regexp = "^[1-9][0-9]{5}$", message = "must be six digits and not start with 0")
        String pincode) {}
