package com.bakeflow.auth.domain;

import org.springframework.test.util.ReflectionTestUtils;

/** Builds detached Role instances for unit tests (roles normally come only from migrations). */
public final class TestRoles {

    private TestRoles() {}

    public static Role of(long id, String code, RoleScope scope) {
        Role role = new Role();
        ReflectionTestUtils.setField(role, "id", id);
        ReflectionTestUtils.setField(role, "code", code);
        ReflectionTestUtils.setField(role, "name", code);
        ReflectionTestUtils.setField(role, "scope", scope);
        return role;
    }

    public static Role superAdmin() {
        return of(1, "SUPER_ADMIN", RoleScope.SYSTEM);
    }

    public static Role branchStaff() {
        return of(4, "BRANCH_STAFF", RoleScope.BRANCH);
    }
}
