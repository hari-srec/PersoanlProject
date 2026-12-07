package com.bakeflow.organization.api.dto;

import java.time.Instant;

/**
 * Create and reset responses: the temporary password is shown <b>once</b> (ADR-051); sent with
 * {@code Cache-Control: no-store}. {@code toString} masks it so it never reaches a log by accident.
 */
public record TemporaryPasswordResponse(StaffResponse staff, String temporaryPassword, Instant expiresAt) {

    @Override
    public String toString() {
        return "TemporaryPasswordResponse[staff=" + staff.id() + ", temporaryPassword=***, expiresAt=" + expiresAt
                + "]";
    }
}
