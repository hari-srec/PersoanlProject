package com.bakeflow.inventory.api.dto;

/** Alert counts for the header badge (ADR-068). */
public record AlertSummaryResponse(
        int nearExpiry, int expired, int lowStock, int blocked, int pendingAdjustments, int total) {}
