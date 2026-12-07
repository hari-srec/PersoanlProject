package com.bakeflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Database-level guarantees of the auth tables (data-dictionary §4) and the audit check fix. */
@IntegrationTest
class AuthMigrationsIT {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void authTablesExist() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()"
                        + " AND table_name IN ('role','permission','role_permission','staff_user','staff_session',"
                        + "'staff_refresh_token') ORDER BY table_name",
                String.class);
        assertThat(tables)
                .containsExactly(
                        "permission", "role", "role_permission", "staff_refresh_token", "staff_session", "staff_user");
    }

    @Test
    void usernameCheckIsCaseSensitiveAndEnforcesFormat() {
        assertThat(insertStaff("karthik.tn." + shortId())).isEqualTo(1);

        assertCheckViolated(() -> insertStaff("Karthik." + shortId()), "ck_staff_user_username_format");
        assertCheckViolated(() -> insertStaff("ab"), "ck_staff_user_username_format");
        assertCheckViolated(() -> insertStaff("-dash" + shortId()), "ck_staff_user_username_format");
    }

    @Test
    void usernameIsUnique() {
        String username = "dup." + shortId();
        insertStaff(username);
        assertThatThrownBy(() -> insertStaff(username)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sessionRevocationColumnsMustBeConsistentAndUseKnownReasons() {
        long staffId = staffIdFor(insertStaffReturningUsername());

        assertCheckViolated(
                () -> insertSession(staffId, "UTC_TIMESTAMP(6)", "NULL"), "ck_staff_session_revocation_consistent");
        assertCheckViolated(() -> insertSession(staffId, "NULL", "'LOGOUT'"), "ck_staff_session_revocation_consistent");
        assertCheckViolated(
                () -> insertSession(staffId, "UTC_TIMESTAMP(6)", "'BORED'"), "ck_staff_session_revoked_reason");
        assertThat(insertSession(staffId, "UTC_TIMESTAMP(6)", "'ROLE_CHANGED'")).isEqualTo(1);
        assertThat(insertSession(staffId, "NULL", "NULL")).isEqualTo(1);
    }

    /** TD-20: the original IN (...) checks were case-insensitive (fixed by V202612071400). */
    @Test
    void enumChecksRejectLowerCaseValues() {
        long staffId = staffIdFor(insertStaffReturningUsername());

        assertCheckViolated(
                () -> insertSession(staffId, "UTC_TIMESTAMP(6)", "'logout'"), "ck_staff_session_revoked_reason");
        assertCheckViolated(
                () -> insertSession(staffId, "UTC_TIMESTAMP(6)", "'Admin_Revoked'"), "ck_staff_session_revoked_reason");
        assertThat(insertSession(staffId, "UTC_TIMESTAMP(6)", "'ADMIN_REVOKED'"))
                .isEqualTo(1);

        // only rejected rows are attempted: the role table must keep exactly the four seeded roles
        assertCheckViolated(() -> insertRole("branch"), "ck_role_scope");
        assertCheckViolated(() -> insertRole("System"), "ck_role_scope");
        assertCheckViolated(() -> insertRole("BRANCHES"), "ck_role_scope");
    }

    @Test
    void refreshTokenHashMustBeLowerCaseHex() {
        long staffId = staffIdFor(insertStaffReturningUsername());
        insertSession(staffId, "NULL", "NULL");
        Long sessionId =
                jdbc.queryForObject("SELECT MAX(id) FROM staff_session WHERE staff_user_id = ?", Long.class, staffId);

        assertCheckViolated(() -> insertToken(sessionId, "A".repeat(64)), "ck_staff_refresh_token_token_hash_format");
        assertCheckViolated(() -> insertToken(sessionId, "g".repeat(64)), "ck_staff_refresh_token_token_hash_format");
        assertThat(insertToken(
                        sessionId, UUID.randomUUID().toString().replace("-", "").repeat(2)))
                .isEqualTo(1);
    }

    @Test
    void auditLogCodeChecksAreNowCaseSensitive() {
        assertCheckViolated(() -> insertAudit("stock_approved", "STOCK"), "ck_audit_log_action_format");
        assertCheckViolated(() -> insertAudit("STOCK_APPROVED", "stock"), "ck_audit_log_entity_type_format");
        assertThat(insertAudit("STOCK_APPROVED", "STOCK")).isEqualTo(1);
    }

    /**
     * MySQL reports CHECK violations as error 3819 with SQL state HY000, which Spring does not classify as a data
     * integrity violation; asserting on the constraint name is more precise anyway.
     */
    private static void assertCheckViolated(ThrowingCallable insert, String constraintName) {
        assertThatThrownBy(insert)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("Check constraint '" + constraintName + "' is violated");
    }

    private int insertStaff(String username) {
        return jdbc.update(
                "INSERT INTO staff_user (organization_id, role_id, username, full_name, password_hash,"
                        + " password_changed_at, created_at, created_by, updated_at, updated_by)"
                        + " SELECT 1, id, ?, 'Test', 'x', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 'SYSTEM',"
                        + " UTC_TIMESTAMP(6), 'SYSTEM' FROM role WHERE code = 'BRANCH_STAFF'",
                username);
    }

    private String insertStaffReturningUsername() {
        String username = "s." + shortId();
        insertStaff(username);
        return username;
    }

    private long staffIdFor(String username) {
        Long id = jdbc.queryForObject("SELECT id FROM staff_user WHERE username = ?", Long.class, username);
        assertThat(id).isNotNull();
        return id;
    }

    private int insertSession(long staffId, String revokedAtSql, String reasonSql) {
        return jdbc.update("INSERT INTO staff_session (staff_user_id, expires_at, revoked_at, revoked_reason,"
                + " created_at, created_by) VALUES (" + staffId + ", UTC_TIMESTAMP(6), " + revokedAtSql + ", "
                + reasonSql + ", UTC_TIMESTAMP(6), 'SYSTEM')");
    }

    private int insertToken(Long sessionId, String hash) {
        return jdbc.update(
                "INSERT INTO staff_refresh_token (staff_session_id, token_hash, expires_at, created_at, created_by)"
                        + " VALUES (?, ?, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 'SYSTEM')",
                sessionId,
                hash);
    }

    private int insertRole(String scope) {
        return jdbc.update(
                "INSERT INTO role (code, name, scope, display_order, created_at, created_by)"
                        + " VALUES ('TEST_ROLE', 'Test', ?, 99, UTC_TIMESTAMP(6), 'SYSTEM')",
                scope);
    }

    private int insertAudit(String action, String entityType) {
        return jdbc.update(
                "INSERT INTO audit_log (action, entity_type, created_at, created_by) VALUES (?, ?, UTC_TIMESTAMP(6),"
                        + " 'SYSTEM')",
                action,
                entityType);
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
