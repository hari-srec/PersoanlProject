package com.bakeflow.organization.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Body of deactivate / reactivate; the optional reason goes into the audit summary. */
public record StaffStatusRequest(
        @NotNull @PositiveOrZero Long version,
        @Size(max = 200) @Nullable String reason) {}
