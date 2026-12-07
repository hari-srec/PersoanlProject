package com.bakeflow.auth.domain;

/** Why a staff session ended early ({@code staff_session.revoked_reason}, ADR-037). */
public enum SessionRevocationReason {
    LOGOUT,
    REUSE_DETECTED,
    PASSWORD_CHANGED,
    /** The lockout limit was reached on "change own password" (ADR-040). */
    ACCOUNT_LOCKED,
    /** Module 3.2. */
    ACCOUNT_DEACTIVATED,
    /** Module 3.2. */
    ROLE_CHANGED,
    /** Module 3.2. */
    ADMIN_REVOKED
}
