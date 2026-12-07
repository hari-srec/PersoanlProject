package com.bakeflow.shared.security;

import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Who is performing the current operation: the actor key stored in {@code created_by}/{@code updated_by} and in the
 * audit log, plus the actor's role code at that moment (NFR-29, ADR-043).
 *
 * @param key actor key: {@code SYSTEM}, {@code ANONYMOUS}, {@code STAFF:<id>} or {@code CUSTOMER:<id>}
 * @param role role code such as {@code BRANCH_MANAGER}; {@code null} for {@code SYSTEM}, {@code ANONYMOUS} and
 *     customers
 */
public record CurrentActor(String key, @Nullable String role) {

    // Declared before the constants below: static fields initialise in order, and the constants use them.
    private static final Pattern KEY = Pattern.compile("^(SYSTEM|ANONYMOUS|STAFF:[1-9][0-9]*|CUSTOMER:[1-9][0-9]*)$");
    private static final Pattern ROLE = Pattern.compile("^[A-Z][A-Z0-9_]{0,29}$");

    /** Scheduled jobs, start-up tasks and anything else without a signed-in user. */
    public static final CurrentActor SYSTEM = new CurrentActor(ActorKeys.SYSTEM, null);

    /** Unauthenticated requests whose outcome is audited, for example a failed login. */
    public static final CurrentActor ANONYMOUS = new CurrentActor(ActorKeys.ANONYMOUS, null);

    public CurrentActor {
        Objects.requireNonNull(key, "key");
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid actor key: " + key);
        }
        if (role != null && !ROLE.matcher(role).matches()) {
            throw new IllegalArgumentException("role must be UPPER_SNAKE_CASE (max 30 characters): " + role);
        }
    }

    /** A signed-in staff user with their role code. */
    public static CurrentActor staff(long staffUserId, String roleCode) {
        return new CurrentActor(ActorKeys.staff(staffUserId), Objects.requireNonNull(roleCode, "roleCode"));
    }
}
