package com.bakeflow.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * {@code POST /api/v1/auth/staff/me/password}. {@code newPassword} is checked by the password policy (one
 * {@code AUTH_PASSWORD_POLICY_VIOLATION} entry per rule), so only presence is validated here; the upper bound only
 * stops absurd payloads.
 */
public record ChangePasswordRequest(
        @NotBlank @Size(max = 64) String currentPassword,
        @NotEmpty @Size(max = 1024) String newPassword) {

    /** Never print passwords. */
    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=***, newPassword=***]";
    }
}
