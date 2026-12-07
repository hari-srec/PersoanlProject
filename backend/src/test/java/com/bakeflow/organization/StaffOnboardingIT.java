package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.AuthApi;
import com.bakeflow.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * Temporary passwords end to end (ADR-051): one-time display, forced change, 72-hour expiry, reset (unlock + revoke),
 * and the password never appears in the audit log or the application log.
 */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class StaffOnboardingIT extends StaffItSupport {

    private static final String NEW_PASSWORD = "evening tea with cardamom rusk";

    OrganizationApi api;
    BranchWorld world;
    String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Onboarding Bakery");
        adminToken = api.accessTokenOf(world.admin);
    }

    private JsonNode create(String username) throws Exception {
        MvcResult result = api.call(
                HttpMethod.POST,
                "/api/v1/staff",
                adminToken,
                Map.of(
                        "username",
                        username,
                        "fullName",
                        "Meena V",
                        "roleCode",
                        "BRANCH_STAFF",
                        "branchIds",
                        List.of(world.tng.getId())));
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(201);
        return api.body(result);
    }

    @Test
    void temporaryPasswordWorksOnceAndForcesAChange(CapturedOutput output) throws Exception {
        String username = TestStaffNames.unique("meena");
        JsonNode created = create(username);
        String temporary = created.get("temporaryPassword").asString();
        long staffId = created.at("/staff/id").asLong();

        MvcResult login = api.auth().login(username, temporary);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        assertThat(api.auth().body(login).at("/user/passwordChangeRequired").asBoolean())
                .isTrue();
        String token = api.auth().accessToken(login);
        MvcResult blocked = api.call(HttpMethod.GET, "/api/v1/branches", token, null);
        assertThat(api.body(blocked).get("code").asString()).isEqualTo("AUTH_PASSWORD_CHANGE_REQUIRED");

        MvcResult changed = api.auth().changePassword(token, temporary, NEW_PASSWORD, AuthApi.newCorrelationId());
        assertThat(changed.getResponse().getStatus()).isEqualTo(200);
        String normal = api.auth().accessToken(changed);
        assertThat(api.call(HttpMethod.GET, "/api/v1/branches", normal, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        assertThat(api.auth().login(username, temporary).getResponse().getStatus())
                .as("old password gone")
                .isEqualTo(401);
        assertThat(jdbc.queryForObject(
                        "SELECT temporary_password_expires_at FROM staff_user WHERE id = ?", Object.class, staffId))
                .isNull();

        assertNowhere(temporary, output);
    }

    @Test
    void expiredTemporaryPasswordFailsGenericallyAndIsAudited() throws Exception {
        String username = TestStaffNames.unique("late");
        JsonNode created = create(username);
        long staffId = created.at("/staff/id").asLong();
        jdbc.update(
                "UPDATE staff_user SET temporary_password_expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 MINUTE WHERE id = ?",
                staffId);

        MvcResult login =
                api.auth().login(username, created.get("temporaryPassword").asString());

        assertThat(login.getResponse().getStatus()).isEqualTo(401);
        assertThat(api.auth().body(login).get("code").asString()).isEqualTo("AUTH_LOGIN_FAILED");
        Map<String, Object> audit = api.auditRows("STAFF_USER", staffId).getFirst();
        assertThat(audit).containsEntry("action", "LOGIN_FAILED");
        assertThat(api.jsonOf(audit.get("after_state")).get("reason").asString())
                .isEqualTo("TEMPORARY_PASSWORD_EXPIRED");
        assertThat(jdbc.queryForObject(
                        "SELECT failed_login_count FROM staff_user WHERE id = ?", Integer.class, staffId))
                .isZero();
    }

    @Test
    void resetUnlocksRevokesSessionsAndRequiresAChange(CapturedOutput output) throws Exception {
        String refresh = AuthApi.refreshCookie(api.login(world.tngStaff));
        jdbc.update(
                "UPDATE staff_user SET failed_login_count = 5, locked_until = UTC_TIMESTAMP(6) + INTERVAL 10 MINUTE"
                        + " WHERE id = ?",
                world.tngStaff.getId());

        MvcResult reset =
                api.call(HttpMethod.POST, staffPath(world.tngStaff.getId()) + "/password-reset", adminToken, null);

        assertThat(reset.getResponse().getStatus())
                .as(reset.getResponse().getContentAsString())
                .isEqualTo(200);
        assertThat(reset.getResponse().getHeader("Cache-Control")).contains("no-store");
        JsonNode body = api.body(reset);
        String temporary = body.get("temporaryPassword").asString();
        assertThat(body.at("/staff/locked").asBoolean()).isFalse();
        assertThat(body.at("/staff/passwordChangeRequired").asBoolean()).isTrue();
        assertThat(api.auth().refresh(refresh).getResponse().getStatus()).isEqualTo(401);
        assertThat(api.login(world.tngStaff).getResponse().getStatus())
                .as("old password replaced")
                .isEqualTo(401);
        assertThat(api.auth()
                        .login(world.tngStaff.getUsername(), temporary)
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        Map<String, Object> audit = api.auditRows("STAFF_USER", world.tngStaff.getId()).stream()
                .filter(r -> "STAFF_PASSWORD_RESET".equals(r.get("action")))
                .findFirst()
                .orElseThrow();
        assertThat(api.jsonOf(audit.get("after_state")).get("sessionsRevoked").asInt())
                .isEqualTo(1);

        assertNowhere(temporary, output);
    }

    @Test
    void unlockClearsTheLockAndIsAudited() throws Exception {
        jdbc.update(
                "UPDATE staff_user SET failed_login_count = 5, locked_until = UTC_TIMESTAMP(6) + INTERVAL 10 MINUTE"
                        + " WHERE id = ?",
                world.tngStaff.getId());
        assertThat(api.login(world.tngStaff).getResponse().getStatus()).isEqualTo(401);

        MvcResult unlocked = api.call(HttpMethod.POST, staffPath(world.tngStaff.getId()) + "/unlock", adminToken, null);

        assertThat(api.body(unlocked).get("locked").asBoolean()).isFalse();
        assertThat(api.login(world.tngStaff).getResponse().getStatus()).isEqualTo(200);
        Map<String, Object> audit = api.auditRows("STAFF_USER", world.tngStaff.getId()).stream()
                .filter(r -> "STAFF_UNLOCKED".equals(r.get("action")))
                .findFirst()
                .orElseThrow();
        assertThat(api.jsonOf(audit.get("before_state")).get("failedLoginCount").asInt())
                .isEqualTo(5);
    }

    /** The temporary password is in no audit row and no log line. */
    private void assertNowhere(String temporary, CapturedOutput output) {
        List<String> audit = jdbc.queryForList(
                "SELECT CONCAT_WS(' ', summary, CAST(before_state AS CHAR), CAST(after_state AS CHAR)) FROM audit_log"
                        + " WHERE created_at >= UTC_TIMESTAMP(6) - INTERVAL 10 MINUTE",
                String.class);
        assertThat(String.join("\n", audit)).doesNotContain(temporary);
        assertThat(output.getAll()).doesNotContain(temporary);
    }
}
