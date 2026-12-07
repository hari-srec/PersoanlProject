package com.bakeflow.organization.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Body of {@code PUT /api/v1/branches/{branchId}/opening-hours}; {@code version} is the branch's version. */
public record OpeningHoursRequest(
        @NotNull @Size(min = 7, max = 7, message = "must contain the seven days")
        List<@NotNull @Valid OpeningHoursDto> openingHours,

        @NotNull @PositiveOrZero Long version) {}
