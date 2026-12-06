package com.bakeflow.shared.security;

/**
 * Actor keys stored in {@code created_by}/{@code updated_by} columns and in the audit log (coding conventions
 * §4.2): {@code SYSTEM}, {@code STAFF:<id>} or {@code CUSTOMER:<id>}.
 */
public final class ActorKeys {

    public static final String SYSTEM = "SYSTEM";

    private ActorKeys() {}

    public static String staff(long staffUserId) {
        return "STAFF:" + staffUserId;
    }

    public static String customer(long customerId) {
        return "CUSTOMER:" + customerId;
    }
}
