package com.bakeflow.auth.api.dto;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The signed-in staff member (auth-api.md §3.2). {@code permissions} are for showing or hiding UI only; the server
 * checks every request.
 */
public record StaffProfileResponse(
        Long id,
        String username,
        String fullName,
        @Nullable String email,
        @Nullable Long organizationId,
        RoleResponse role,
        List<String> permissions,
        boolean passwordChangeRequired) {}
