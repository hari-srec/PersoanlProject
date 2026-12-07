package com.bakeflow.organization.api.dto;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** List item of the staff API (staff-api.md §3). */
public record StaffSummaryResponse(
        long id,
        String username,
        String fullName,
        StaffRoleResponse role,
        List<StaffBranchResponse> branches,
        boolean hasActiveBranch,
        boolean active,
        boolean locked,
        @Nullable Instant lastLoginAt,
        boolean manageable) {}
