package com.bakeflow.organization.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;

/** Body of {@code PUT /api/v1/staff/{staffId}/branches}: the complete new set. */
public record StaffBranchesRequest(
        @NotNull List<@NotNull Long> branchIds,
        @NotNull @PositiveOrZero Long version) {}
