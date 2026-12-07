package com.bakeflow.organization.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** Body of state changes such as deactivate and reactivate: the version from the last read. */
public record VersionRequest(@NotNull @PositiveOrZero Long version) {}
