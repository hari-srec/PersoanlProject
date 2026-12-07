package com.bakeflow.auth;

import java.time.Instant;

/**
 * A freshly generated temporary password (ADR-051). Return it to the caller <b>once</b>; never log, audit or store
 * it. {@code toString} masks the password.
 */
public record IssuedTemporaryPassword(
        StaffAccountView account, String temporaryPassword, Instant expiresAt, int sessionsRevoked) {

    @Override
    public String toString() {
        return "IssuedTemporaryPassword[account=" + account.id() + ", temporaryPassword=***, expiresAt=" + expiresAt
                + ", sessionsRevoked=" + sessionsRevoked + "]";
    }
}
