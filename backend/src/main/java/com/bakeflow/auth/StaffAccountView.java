package com.bakeflow.auth;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** A staff account as other modules see it: never a password, hash or token. {@code locked} is computed for now. */
public record StaffAccountView(
        long id,
        @Nullable Long organizationId,
        String username,
        String fullName,
        @Nullable String email,
        RoleView role,
        boolean active,
        boolean locked,
        @Nullable Instant lockedUntil,
        int failedLoginCount,
        boolean passwordChangeRequired,
        @Nullable Instant temporaryPasswordExpiresAt,
        @Nullable Instant lastLoginAt,
        long activeSessionCount,
        long version,
        Instant createdAt,
        Instant updatedAt) {}
