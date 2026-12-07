package com.bakeflow.organization.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import org.jspecify.annotations.Nullable;

/**
 * One weekday of a branch schedule (branch-api.md §3): ISO day 1 = Monday … 7 = Sunday, local IST times as
 * {@code "HH:mm"}. Consistency (closed without times, {@code opensAt < closesAt}) is checked by the domain.
 */
public record OpeningHoursDto(
        @NotNull @Min(1) @Max(7) Integer dayOfWeek,
        @NotNull Boolean closed,

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") @Nullable
        LocalTime opensAt,

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") @Nullable
        LocalTime closesAt) {}
