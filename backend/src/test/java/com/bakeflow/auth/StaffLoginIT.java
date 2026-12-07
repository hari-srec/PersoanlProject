package com.bakeflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.audit.domain.AuditLogEntry;
import com.bakeflow.audit.infrastructure.persistence.AuditLogRepository;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** POST /api/v1/auth/staff/login end to end (auth-api.md §4, ADR-040, OQ-33 = No). */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class StaffLoginIT {

    private static final String PASSWORD = "tray of warm buns at six";
    private static final String GENERIC =
            "Invalid username or password, or the account is temporarily locked. Try again later or contact your manager.";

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

    private StaffUser staff() {
        return AuthApi.createStaff(staffUsers, roles, encoder, "BRANCH_MANAGER", "karthik", PASSWORD, false);
    }

    private List<AuditLogEntry> audits(StaffUser staff) {
        return auditLog.findByEntityTypeAndEntityIdOrderByIdAsc("STAFF_USER", String.valueOf(staff.getId()));
    }

    private StaffUser reload(StaffUser staff) {
        return staffUsers.findById(staff.getId()).orElseThrow();
    }

    @Test
    void successReturnsTokensSetsTheCookieCreatesASessionAndAudits(CapturedOutput output) throws Exception {
        StaffUser staff = staff();

        MvcResult result = api.login(staff.getUsername(), PASSWORD);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
        JsonNode body = api.body(result);
        assertThat(body.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(body.get("expiresIn").asLong()).isEqualTo(900);
        assertThat(body.get("accessToken").asString()).isNotBlank();
        assertThat(body.get("accessTokenExpiresAt").asString()).endsWith("Z");
        assertThat(body.get("sessionExpiresAt").asString()).endsWith("Z");
        JsonNode user = body.get("user");
        assertThat(user.get("id").asLong()).isEqualTo(staff.getId());
        assertThat(user.get("username").asString()).isEqualTo(staff.getUsername());
        assertThat(user.get("role").get("code").asString()).isEqualTo("BRANCH_MANAGER");
        assertThat(user.get("role").get("scope").asString()).isEqualTo("BRANCH");
        assertThat(user.get("organizationId").asLong()).isEqualTo(1);
        assertThat(user.get("passwordChangeRequired").asBoolean()).isFalse();
        assertThat(user.get("permissions").toString()).contains("AUTH_PROFILE_VIEW_OWN");
        assertThat(body.toString()).doesNotContain("passwordHash").doesNotContain("bcrypt");

        String setCookie = AuthApi.setCookieHeader(result);
        assertThat(setCookie)
                .contains("bakeflow_staff_refresh=")
                .contains("Path=/api/v1/auth/staff")
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=Strict")
                .contains("Max-Age=43200");
        String refreshToken = AuthApi.refreshCookie(result);
        assertThat(refreshToken).hasSize(43);

        Integer sessions = jdbc.queryForObject(
                "SELECT COUNT(*) FROM staff_session WHERE staff_user_id = ? AND revoked_at IS NULL",
                Integer.class,
                staff.getId());
        assertThat(sessions).isEqualTo(1);
        assertThat(jdbc.queryForList(
                        "SELECT t.token_hash FROM staff_refresh_token t JOIN staff_session s ON s.id = t.staff_session_id"
                                + " WHERE s.staff_user_id = ?",
                        String.class,
                        staff.getId()))
                .hasSize(1)
                .allMatch(h -> h.matches("^[0-9a-f]{64}$"))
                .doesNotContain(refreshToken);
        assertThat(reload(staff).getLastLoginAt()).isNotNull();

        AuditLogEntry audit = audits(staff).getLast();
        assertThat(audit.getAction()).isEqualTo("LOGIN_SUCCEEDED");
        assertThat(audit.getCreatedBy()).isEqualTo("STAFF:" + staff.getId());
        assertThat(audit.getActorRole()).isEqualTo("BRANCH_MANAGER");

        assertThat(output.getAll()).doesNotContain(PASSWORD).doesNotContain(refreshToken);
    }

    @Test
    void usernameIsCaseInsensitive() throws Exception {
        StaffUser staff = staff();
        assertThat(api.login("  " + staff.getUsername().toUpperCase() + " ", PASSWORD)
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
    }

    @Test
    void wrongPasswordIsGenericCountsAndIsAuditedEvenThoughTheRequestFails() throws Exception {
        StaffUser staff = staff();

        MvcResult result = api.login(staff.getUsername(), "wrong password here");

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
        JsonNode body = api.body(result);
        assertThat(body.get("code").asString()).isEqualTo("AUTH_LOGIN_FAILED");
        assertThat(body.get("detail").asString()).isEqualTo(GENERIC);
        assertThat(AuthApi.refreshCookie(result)).isNull();
        assertThat(reload(staff).getFailedLoginCount()).isEqualTo(1);

        AuditLogEntry audit = audits(staff).getLast();
        assertThat(audit.getAction()).isEqualTo("LOGIN_FAILED");
        assertThat(audit.getCreatedBy()).isEqualTo("ANONYMOUS");
        assertThat(audit.getAfterState()).contains("WRONG_PASSWORD").contains("\"failedLoginCount\": 1");
    }

    @Test
    void fiveFailuresLockTheAccountAndACorrectPasswordThenChangesNothing() throws Exception {
        StaffUser staff = staff();
        for (int i = 0; i < 5; i++) {
            assertThat(api.login(staff.getUsername(), "wrong password " + i)
                            .getResponse()
                            .getStatus())
                    .isEqualTo(401);
        }
        StaffUser locked = reload(staff);
        assertThat(locked.getFailedLoginCount()).isEqualTo(5);
        assertThat(locked.getLockedUntil()).isNotNull();
        assertThat(audits(staff)).extracting(AuditLogEntry::getAction).contains("ACCOUNT_LOCKED");

        // the owner's requirement: a CORRECT password on a locked account
        MvcResult correct = api.login(staff.getUsername(), PASSWORD);

        assertThat(correct.getResponse().getStatus()).isEqualTo(401);
        assertThat(api.body(correct).get("code").asString()).isEqualTo("AUTH_LOGIN_FAILED");
        assertThat(api.body(correct).get("detail").asString()).isEqualTo(GENERIC);
        assertThat(AuthApi.refreshCookie(correct)).isNull();
        StaffUser after = reload(staff);
        assertThat(after.getFailedLoginCount()).as("counter not reset").isEqualTo(5);
        assertThat(after.getLockedUntil()).as("not unlocked").isEqualTo(locked.getLockedUntil());
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM staff_session WHERE staff_user_id = ?", Integer.class, staff.getId()))
                .as("no session created")
                .isZero();
        AuditLogEntry last = audits(staff).getLast();
        assertThat(last.getAction()).isEqualTo("LOGIN_FAILED");
        assertThat(last.getAfterState()).contains("ACCOUNT_LOCKED");
    }

    @Test
    void loginWorksAgainAfterTheLockExpiresAndResetsTheCounter() throws Exception {
        StaffUser staff = staff();
        jdbc.update(
                "UPDATE staff_user SET failed_login_count = 5, locked_until = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND"
                        + " WHERE id = ?",
                staff.getId());

        assertThat(api.login(staff.getUsername(), PASSWORD).getResponse().getStatus())
                .isEqualTo(200);
        assertThat(reload(staff).getFailedLoginCount()).isZero();
        assertThat(reload(staff).getLockedUntil()).isNull();
    }

    @Test
    void aLoginPathLockDoesNotEndExistingSessions() throws Exception {
        StaffUser staff = staff();
        String refreshToken = AuthApi.refreshCookie(api.login(staff.getUsername(), PASSWORD));
        for (int i = 0; i < 5; i++) {
            api.login(staff.getUsername(), "wrong password " + i);
        }
        assertThat(reload(staff).getLockedUntil()).isNotNull();

        assertThat(api.refresh(refreshToken).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void unknownWrongLockedAndInactiveAllLookIdenticalAndOnlyTheAuditKnowsWhy() throws Exception {
        StaffUser wrong = staff();
        StaffUser locked = staff();
        StaffUser inactive = staff();
        jdbc.update(
                "UPDATE staff_user SET locked_until = UTC_TIMESTAMP(6) + INTERVAL 10 MINUTE WHERE id = ?",
                locked.getId());
        jdbc.update("UPDATE staff_user SET is_active = FALSE WHERE id = ?", inactive.getId());
        String unknownUsername =
                "nobody." + java.util.UUID.randomUUID().toString().substring(0, 8);

        List<String> bodies = new ArrayList<>();
        bodies.add(failureBody(api.login(unknownUsername, PASSWORD)));
        bodies.add(failureBody(api.login(wrong.getUsername(), "not the password")));
        bodies.add(failureBody(api.login(locked.getUsername(), PASSWORD)));
        bodies.add(failureBody(api.login(inactive.getUsername(), PASSWORD)));

        assertThat(bodies).allMatch(b -> b.equals(bodies.getFirst()));
        assertThat(audits(wrong).getLast().getAfterState()).contains("WRONG_PASSWORD");
        assertThat(audits(locked).getLast().getAfterState()).contains("ACCOUNT_LOCKED");
        assertThat(audits(inactive).getLast().getAfterState()).contains("ACCOUNT_INACTIVE");
        Integer mentions = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE summary LIKE ? OR CAST(after_state AS CHAR) LIKE ?"
                        + " OR entity_id = ?",
                Integer.class,
                "%" + unknownUsername + "%",
                "%" + unknownUsername + "%",
                unknownUsername);
        assertThat(mentions).as("typed unknown username is never stored").isZero();
    }

    private String failureBody(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        return result.getResponse().getContentAsString().replaceAll("\"traceId\":\"[^\"]*\"", "");
    }

    @Test
    void originIsRequiredAndMustBeAllowed() throws Exception {
        StaffUser staff = staff();
        for (String origin : new String[] {null, "http://evil.example", "null"}) {
            MvcResult result = api.login(staff.getUsername(), PASSWORD, origin, AuthApi.newCorrelationId());
            assertThat(result.getResponse().getStatus())
                    .as(String.valueOf(origin))
                    .isEqualTo(403);
            assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
            assertThat(api.body(result).get("code").asString()).isEqualTo("AUTH_ORIGIN_REJECTED");
            assertThat(api.body(result).get("type").asString()).isEqualTo("urn:bakeflow:problem:auth-origin-rejected");
        }
        assertThat(reload(staff).getFailedLoginCount())
                .as("rejected before any password check")
                .isZero();
    }

    @Test
    void overlongPasswordIsAValidationError() throws Exception {
        StaffUser staff = staff();
        MvcResult result = api.login(staff.getUsername(), "x".repeat(65));
        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(api.body(result).get("code").asString()).isEqualTo("SHARED_VALIDATION_FAILED");
    }

    @Test
    void passwordOver72BytesButUnder64CharactersSimplyFails() throws Exception {
        StaffUser staff = staff();
        MvcResult result = api.login(staff.getUsername(), "அ".repeat(25));
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(api.body(result).get("code").asString()).isEqualTo("AUTH_LOGIN_FAILED");
    }
}
