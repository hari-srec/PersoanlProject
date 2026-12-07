package com.bakeflow.organization;

import java.util.UUID;

/** Unique, valid usernames for staff created through the API in tests. */
final class TestStaffNames {

    private TestStaffNames() {}

    static String unique(String prefix) {
        return prefix + "." + UUID.randomUUID().toString().substring(0, 8);
    }
}
