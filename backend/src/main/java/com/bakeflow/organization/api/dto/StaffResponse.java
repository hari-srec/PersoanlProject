package com.bakeflow.organization.api.dto;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** staff-api.md §3. {@code manageable} is cosmetic for the UI; the server checks every action. */
public record StaffResponse(
        long id,
        @Nullable Long organizationId,
        String username,
        String fullName,
        @Nullable String email,
        StaffRoleResponse role,
        List<StaffBranchResponse> branches,
        boolean hasActiveBranch,
        boolean active,
        boolean locked,
        @Nullable Instant lockedUntil,
        boolean passwordChangeRequired,
        @Nullable Instant temporaryPasswordExpiresAt,
        @Nullable Instant lastLoginAt,
        long activeSessionCount,
        boolean manageable,
        long version,
        Instant createdAt,
        Instant updatedAt) {}
