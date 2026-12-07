package com.bakeflow.organization.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code POST /api/v1/staff} (staff-api.md §4). The username is stored in lower case and never changes;
 * {@code organizationId} is for SUPER_ADMIN only.
 */
public record StaffCreateRequest(
        @NotBlank
        @Pattern(
                regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{2,49}$",
                message = "must be 3-50 letters, digits, '.', '_' or '-'")
        String username,

        @NotBlank @Size(max = 150) String fullName,

        @Size(max = 254)
        @Pattern(regexp = ValidationPatterns.EMAIL, message = ValidationPatterns.EMAIL_MESSAGE)
        @Nullable
        String email,

        @NotBlank @Pattern(regexp = ValidationPatterns.ROLE, message = ValidationPatterns.ROLE_MESSAGE)
        String roleCode,

        @Nullable List<@NotNull Long> branchIds,
        @Nullable Long organizationId) {}
