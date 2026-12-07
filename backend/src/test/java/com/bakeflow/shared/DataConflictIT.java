package com.bakeflow.shared;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.auth.TestStaff;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * MySQL 1062 (duplicate key) and 3819 (check constraint) become {@link DataIntegrityViolationException} on both data
 * access paths (JdbcTemplate and JPA), so the API answers 409 SHARED_DATA_CONFLICT instead of 500.
 */
@IntegrationTest
class DataConflictIT {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    StaffUserRepository staffUsers;

    @Autowired
    RoleRepository roles;

    @Test
    void jdbcDuplicateKeyIsTranslated() {
        String username = TestStaff.uniqueUsername("dup");
        insertWithJdbc(username);
        assertThatThrownBy(() -> insertWithJdbc(username)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void jdbcCheckConstraintViolationIsTranslated() {
        assertThatThrownBy(() -> insertWithJdbc("Upper.Case"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_staff_user_username_format")
                .cause()
                .isInstanceOfSatisfying(
                        java.sql.SQLException.class,
                        sql -> org.assertj.core.api.Assertions.assertThat(sql.getErrorCode())
                                .isEqualTo(3819));
    }

    @Test
    void jpaDuplicateKeyIsTranslated() {
        StaffUser existing = TestStaff.create(staffUsers, roles, "BRANCH_STAFF", "jpadup");
        StaffUser duplicate = StaffUser.create(
                1L,
                roles.findByCode("BRANCH_STAFF").orElseThrow(),
                existing.getUsername(),
                "Duplicate",
                null,
                TestStaff.PLACEHOLDER_HASH,
                TestStaff.now(),
                false);
        assertThatThrownBy(() -> staffUsers.save(duplicate)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void jpaCheckConstraintViolationIsTranslated() {
        StaffUser invalid = StaffUser.create(
                1L,
                roles.findByCode("BRANCH_STAFF").orElseThrow(),
                TestStaff.uniqueUsername("check"),
                "Check",
                null,
                TestStaff.PLACEHOLDER_HASH,
                TestStaff.now(),
                false);
        // bypass the domain validation to reach the database check constraint
        ReflectionTestUtils.setField(invalid, "username", "Upper.Case.JPA");
        assertThatThrownBy(() -> staffUsers.save(invalid)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertWithJdbc(String username) {
        jdbc.update(
                "INSERT INTO staff_user (organization_id, role_id, username, full_name, password_hash,"
                        + " password_changed_at, created_at, created_by, updated_at, updated_by)"
                        + " SELECT 1, id, ?, 'Test', 'x', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 'SYSTEM',"
                        + " UTC_TIMESTAMP(6), 'SYSTEM' FROM role WHERE code = 'BRANCH_STAFF'",
                username);
    }
}
