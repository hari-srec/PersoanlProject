package com.bakeflow.organization.domain;

/**
 * The four staff roles with their rank (ADR-047; {@code role.display_order}): a lower number ranks higher. Mirrors
 * the auth module's reference table, which only migrations change.
 */
public enum StaffRole {
    SUPER_ADMIN(1),
    ORG_ADMIN(2),
    BRANCH_MANAGER(3),
    BRANCH_STAFF(4);

    private final int rank;

    StaffRole(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    /** True when this role ranks strictly below {@code other} (has less authority). */
    public boolean ranksBelow(StaffRole other) {
        return rank > other.rank;
    }

    /** BRANCH_MANAGER and BRANCH_STAFF work in branches and need at least one. */
    public boolean isBranchRole() {
        return this == BRANCH_MANAGER || this == BRANCH_STAFF;
    }

    public static StaffRole of(String code) {
        return StaffRole.valueOf(code);
    }
}
