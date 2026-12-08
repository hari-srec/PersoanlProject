package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Every category of the organization, exactly once, in the new order. */
public record CategoryOrderRequest(@NotEmpty List<@NotNull Long> categoryIds) {}
