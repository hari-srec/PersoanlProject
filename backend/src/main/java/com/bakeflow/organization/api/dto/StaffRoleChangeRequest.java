package com.bakeflow.organization.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code PUT /api/v1/staff/{staffId}/role}. {@code branchIds} replaces the assignments when present (required
 * when the new role needs a different set, for example {@code []} for ORG_ADMIN); omitted = keep the current ones.
 */
public record StaffRoleChangeRequest(
        @NotBlank @Pattern(regexp = ValidationPatterns.ROLE, message = ValidationPatterns.ROLE_MESSAGE)
        String roleCode,

        @Nullable List<@NotNull Long> branchIds,
        @NotNull @PositiveOrZero Long version) {}
