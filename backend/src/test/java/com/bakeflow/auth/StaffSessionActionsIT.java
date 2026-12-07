package com.bakeflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.audit.domain.AuditLogEntry;
import com.bakeflow.audit.infrastructure.persistence.AuditLogRepository;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Logout, /me and change own password end to end, including who is audited (owner requirement, Slice 5). */
@IntegrationTest
class StaffSessionActionsIT {

    private static final String PASSWORD = "tray of warm buns at six";
    private static final String NEW_PASSWORD = "cardamom rusk for the night shift";

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    StaffUserRepository staffUsers;

    @Autowired
    RoleRepository roles;

    @Autowired
    PasswordEncoder encoder;

    @Autowired
    AuditLogRepository auditLog;

    @Autowired
    JdbcTemplate jdbc;

    AuthApi api;

    @BeforeEach
    void setUp() {
        api = new AuthApi(mvc, json);
    }

    private StaffUser staff(boolean passwordChangeRequired) {
        return AuthApi.createStaff(
                staffUsers, roles, encoder, "BRANCH_MANAGER", "karthik", PASSWORD, passwordChangeRequired);
    }

    // ---------- logout ----------

    @Test
    void logoutRevokesTheSessionAndIsAuditedAsTheUserWithRoleAndCorrelationId() throws Exception {
        StaffUser staff = staff(false);
        String token = AuthApi.refreshCookie(api.login(staff.getUsername(), PASSWORD));
        Long sessionId = jdbc.queryForObject(
                "SELECT MAX(id) FROM staff_session WHERE staff_user_id = ?", Long.class, staff.getId());
        String correlationId = AuthApi.newCorrelationId();

        MvcResult result = api.logout(token, correlationId);

        assertThat(result.getResponse().getStatus()).isEqualTo(204);
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
        assertThat(AuthApi.setCookieHeader(result))
                .startsWith("bakeflow_staff_refresh=;")
                .contains("Path=/api/v1/auth/staff")
                .contains("Max-Age=0")
                .contains("HttpOnly")
                .contains("SameSite=Strict")
                .contains("Secure");
        assertThat(jdbc.queryForObject(
                        "SELECT revoked_reason FROM staff_session WHERE id = ?", String.class, sessionId))
                .isEqualTo("LOGOUT");

        AuditLogEntry audit = auditLog.findByEntityTypeAndEntityIdOrderByIdAsc(
                        "STAFF_SESSION", String.valueOf(sessionId))
                .getLast();
        assertThat(audit.getAction()).isEqualTo("LOGOUT");
        assertThat(audit.getCreatedBy()).isEqualTo("STAFF:" + staff.getId());
        assertThat(audit.getActorRole()).isEqualTo("BRANCH_MANAGER");
        assertThat(audit.getCorrelationId()).isEqualTo(correlationId);

        assertThat(api.refresh(token).getResponse().getStatus())
                .as("refresh after logout")
                .isEqualTo(401);
        assertThat(api.logout(token, AuthApi.newCorrelationId()).getResponse().getStatus())
                .as("second logout is a no-op")
                .isEqualTo(204);
        assertThat(api.logout(null, AuthApi.newCorrelationId()).getResponse().getStatus())
                .as("logout without cookie")
                .isEqualTo(204);
        assertThat(auditLog.findByEntityTypeAndEntityIdOrderByIdAsc("STAFF_SESSION", String.valueOf(sessionId)))
                .extracting(AuditLogEntry::getAction)
                .containsExactly("LOGOUT");
    }

    // ---------- /me ----------

    @Test
    void meReturnsTheProfileAndPcrShowsOnlyTheOwnPermissions() throws Exception {
        StaffUser normal = staff(false);
        MvcResult me = api.me(api.accessToken(api.login(normal.getUsername(), PASSWORD)));
        assertThat(me.getResponse().getStatus()).isEqualTo(200);
        assertThat(me.getResponse().getHeader("Cache-Control")).contains("no-store");
        assertThat(api.body(me).get("username").asString()).isEqualTo(normal.getUsername());

        StaffUser mustChange = staff(true);
        JsonNode profile = api.body(api.me(api.accessToken(api.login(mustChange.getUsername(), PASSWORD))));
        assertThat(profile.get("passwordChangeRequired").asBoolean()).isTrue();
        assertThat(profile.get("permissions").toString())
                .isEqualTo("[\"AUTH_PASSWORD_CHANGE_OWN\",\"AUTH_PROFILE_VIEW_OWN\"]");
    }

    // ---------- change own password ----------

    @Test
    void changingThePasswordRevokesAllSessionsStartsANewOneAndIsAuditedAsTheUser() throws Exception {
        StaffUser staff = staff(true);
        String otherDevice = AuthApi.refreshCookie(api.login(staff.getUsername(), PASSWORD));
        MvcResult login = api.login(staff.getUsername(), PASSWORD);
        String correlationId = AuthApi.newCorrelationId();

        MvcResult result = api.changePassword(api.accessToken(login), PASSWORD, NEW_PASSWORD, correlationId);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
        JsonNode body = api.body(result);
        assertThat(body.get("user").get("passwordChangeRequired").asBoolean()).isFalse();
        String newCookie = AuthApi.refreshCookie(result);
        assertThat(newCookie).isNotNull();

        StaffUser reloaded = staffUsers.findById(staff.getId()).orElseThrow();
        assertThat(encoder.matches(NEW_PASSWORD, reloaded.getPasswordHash())).isTrue();
        assertThat(encoder.matches(PASSWORD, reloaded.getPasswordHash())).isFalse();
        assertThat(reloaded.isPasswordChangeRequired()).isFalse();
        assertThat(reloaded.getUpdatedBy()).isEqualTo("STAFF:" + staff.getId());

        assertThat(jdbc.queryForList(
                        "SELECT revoked_reason FROM staff_session WHERE staff_user_id = ? AND revoked_at IS NOT NULL",
                        String.class,
                        staff.getId()))
                .containsExactly("PASSWORD_CHANGED", "PASSWORD_CHANGED");
        assertThat(api.refresh(otherDevice).getResponse().getStatus()).isEqualTo(401);
        assertThat(api.refresh(newCookie).getResponse().getStatus()).isEqualTo(200);
        assertThat(api.login(staff.getUsername(), NEW_PASSWORD).getResponse().getStatus())
                .isEqualTo(200);

        AuditLogEntry audit =
                auditLog.findByEntityTypeAndEntityIdOrderByIdAsc("STAFF_USER", String.valueOf(staff.getId())).stream()
                        .filter(a -> a.getAction().equals("PASSWORD_CHANGED"))
                        .findFirst()
                        .orElseThrow();
        assertThat(audit.getCreatedBy()).isEqualTo("STAFF:" + staff.getId());
        assertThat(audit.getActorRole()).isEqualTo("BRANCH_MANAGER");
        assertThat(audit.getCorrelationId()).isEqualTo(correlationId);
        assertThat(audit.getBeforeState()).contains("\"passwordChangeRequired\": true");
        assertThat(audit.getAfterState()).contains("\"sessionsRevoked\": 2");
    }

    @Test
    void policyViolationsAreReportedPerRuleAndChangeNothing() throws Exception {
        StaffUser staff = staff(false);
        String access = api.accessToken(api.login(staff.getUsername(), PASSWORD));

        MvcResult tamil = api.changePassword(access, PASSWORD, "அ".repeat(25), AuthApi.newCorrelationId());
        assertThat(tamil.getResponse().getStatus()).isEqualTo(400);
        JsonNode body = api.body(tamil);
        assertThat(body.get("code").asString()).isEqualTo("AUTH_PASSWORD_POLICY_VIOLATION");
        assertThat(body.get("errors").toString())
                .contains("newPassword")
                .contains("72 bytes")
                .contains("repeated");

        MvcResult blocked = api.changePassword(access, PASSWORD, "Bakery@2026!!", AuthApi.newCorrelationId());
        assertThat(api.body(blocked).get("errors").toString()).contains("easy-to-guess word");

        MvcResult same = api.changePassword(access, PASSWORD, PASSWORD, AuthApi.newCorrelationId());
        assertThat(api.body(same).get("errors").toString()).contains("different from your current password");

        assertThat(encoder.matches(
                        PASSWORD,
                        staffUsers.findById(staff.getId()).orElseThrow().getPasswordHash()))
                .isTrue();
        assertThat(staffUsers.findById(staff.getId()).orElseThrow().getFailedLoginCount())
                .as("policy failures do not count towards lockout")
                .isZero();
    }

    @Test
    void wrongCurrentPasswordCountsAndTheFifthLocksAndRevokesAllSessions() throws Exception {
        StaffUser staff = staff(false);
        MvcResult login = api.login(staff.getUsername(), PASSWORD);
        String access = api.accessToken(login);
        String cookie = AuthApi.refreshCookie(login);

        for (int i = 1; i <= 5; i++) {
            MvcResult result =
                    api.changePassword(access, "wrong current " + i, NEW_PASSWORD, AuthApi.newCorrelationId());
            assertThat(result.getResponse().getStatus()).isEqualTo(422);
            assertThat(api.body(result).get("code").asString()).isEqualTo("AUTH_CURRENT_PASSWORD_INCORRECT");
        }
        StaffUser locked = staffUsers.findById(staff.getId()).orElseThrow();
        assertThat(locked.getFailedLoginCount()).isEqualTo(5);
        assertThat(locked.getLockedUntil()).isNotNull();
        assertThat(jdbc.queryForObject(
                        "SELECT revoked_reason FROM staff_session WHERE staff_user_id = ?",
                        String.class,
                        staff.getId()))
                .isEqualTo("ACCOUNT_LOCKED");
        assertThat(api.refresh(cookie).getResponse().getStatus()).isEqualTo(401);

        List<String> actions =
                auditLog.findByEntityTypeAndEntityIdOrderByIdAsc("STAFF_USER", String.valueOf(staff.getId())).stream()
                        .map(AuditLogEntry::getAction)
                        .toList();
        assertThat(actions).contains("PASSWORD_CHANGE_FAILED", "ACCOUNT_LOCKED");

        // even the right current password is refused while locked
        assertThat(api.changePassword(access, PASSWORD, NEW_PASSWORD, AuthApi.newCorrelationId())
                        .getResponse()
                        .getStatus())
                .isEqualTo(422);
    }

    @Test
    void aFullSessionCycleLeavesNoSecretsInTheAuditLog() throws Exception {
        StaffUser staff = staff(true);
        MvcResult login = api.login(staff.getUsername(), PASSWORD);
        String firstCookie = AuthApi.refreshCookie(login);
        String firstAccess = api.accessToken(login);
        MvcResult refreshed = api.refresh(firstCookie);
        MvcResult changed =
                api.changePassword(api.accessToken(refreshed), PASSWORD, NEW_PASSWORD, AuthApi.newCorrelationId());
        String lastCookie = AuthApi.refreshCookie(changed);
        api.refresh(firstCookie); // reuse, audited
        api.logout(lastCookie, AuthApi.newCorrelationId());

        List<String> rows = jdbc.queryForList(
                "SELECT CONCAT_WS('|', action, summary, CAST(before_state AS CHAR), CAST(after_state AS CHAR))"
                        + " FROM audit_log WHERE created_at >= UTC_TIMESTAMP(6) - INTERVAL 5 MINUTE",
                String.class);
        String hash = staffUsers.findById(staff.getId()).orElseThrow().getPasswordHash();
        assertThat(rows).isNotEmpty();
        assertThat(String.join("\n", rows))
                .doesNotContain(PASSWORD)
                .doesNotContain(NEW_PASSWORD)
                .doesNotContain("{bcrypt}")
                .doesNotContain(hash)
                .doesNotContain(firstCookie)
                .doesNotContain(lastCookie)
                .doesNotContain(firstAccess)
                .doesNotContain(api.accessToken(changed));
    }
}
