package com.bakeflow.organization.api.dto;

/** Item of {@code GET /api/v1/branches} (list and header branch switcher). */
public record BranchSummaryResponse(long id, String code, String name, boolean active) {}
