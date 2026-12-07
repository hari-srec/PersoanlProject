package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.AuthApi;
import com.bakeflow.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Listing and revoking another staff member's sessions (staff-api.md §4, OQ-49 IP masking). */
@IntegrationTest
class StaffSessionsAdminIT extends StaffItSupport {

    OrganizationApi api;
    BranchWorld world;
    String managerToken;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Session Bakery");
        managerToken = api.accessTokenOf(world.tngManager);
    }

    @Test
    void listsActiveSessionsWithMaskedIpAndRevokesOneOrAll() throws Exception {
        String first = AuthApi.refreshCookie(api.login(world.tngStaff));
        String second = AuthApi.refreshCookie(api.login(world.tngStaff));
        String path = staffPath(world.tngStaff.getId()) + "/sessions";

        JsonNode sessions = api.body(api.call(HttpMethod.GET, path, managerToken, null));
        assertThat(sessions).hasSize(2);
        assertThat(sessions.get(0).get("clientIp").asString()).isEqualTo("127.0.0.0/24");
        long newest = sessions.get(0).get("id").asLong();

        MvcResult revoke = api.call(HttpMethod.POST, path + "/" + newest + "/revoke", managerToken, null);
        assertThat(revoke.getResponse().getStatus()).isEqualTo(204);
        assertThat(api.auth().refresh(second).getResponse().getStatus())
                .as("revoked session")
                .isEqualTo(401);
        String firstRotated = AuthApi.refreshCookie(api.auth().refresh(first));
        assertThat(firstRotated).as("other session still works").isNotNull();
        assertThat(api.auditRows("STAFF_SESSION", newest).getFirst()).containsEntry("action", "STAFF_SESSION_REVOKED");

        assertThat(api.call(HttpMethod.POST, path + "/revoke-all", managerToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(204);
        assertThat(api.auth().refresh(firstRotated).getResponse().getStatus()).isEqualTo(401);
        assertThat(api.body(api.call(HttpMethod.GET, path, managerToken, null))).isEmpty();
    }

    @Test
    void revokingThroughAnotherStaffMembersPathOrForInvisibleStaffIs404() throws Exception {
        api.login(world.tngStaff);
        long sessionId = jdbc.queryForObject(
                "SELECT MAX(id) FROM staff_session WHERE staff_user_id = ?", Long.class, world.tngStaff.getId());

        MvcResult wrongPath = api.call(
                HttpMethod.POST,
                staffPath(world.tngManager.getId()) + "/sessions/" + sessionId + "/revoke",
                api.accessTokenOf(world.admin),
                null);
        assertThat(wrongPath.getResponse().getStatus()).isEqualTo(404);

        MvcResult invisible =
                api.call(HttpMethod.GET, staffPath(world.annStaff.getId()) + "/sessions", managerToken, null);
        assertThat(invisible.getResponse().getStatus()).isEqualTo(404);
    }
}
