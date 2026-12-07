package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.AuthApi;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.support.IntegrationTest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Owner's negative cases and the main staff management flows end to end (plan §6.3 StaffManagementIT). */
@IntegrationTest
class StaffManagementIT extends StaffItSupport {

    OrganizationApi api;
    BranchWorld world;
    BranchWorld other;
    String adminToken;
    String managerToken;
    String superToken;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Staff Bakery");
        other = newWorld(api, "Other Staff Bakery");
        adminToken = api.accessTokenOf(world.admin);
        managerToken = api.accessTokenOf(world.tngManager);
        superToken = api.accessTokenOf(api.staff("SUPER_ADMIN", null));
    }

    private Map<String, Object> createBody(String role, List<Long> branchIds) {
        Map<String, Object> body = new HashMap<>();
        body.put("username", TestStaffNames.unique("new"));
        body.put("fullName", "New Person");
        body.put("roleCode", role);
        body.put("branchIds", branchIds);
        return body;
    }

    private void expect(MvcResult result, int status, String code) throws Exception {
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(status);
        assertThat(api.body(result).get("code").asString()).isEqualTo(code);
    }

    // ---------- privilege escalation ----------

    @Test
    void branchManagerCannotCreateAnOrgAdminOrPromoteStaffToManager() throws Exception {
        expect(
                api.call(HttpMethod.POST, "/api/v1/staff", managerToken, createBody("ORG_ADMIN", List.of())),
                403,
                "ORGANIZATION_STAFF_MANAGEMENT_DENIED");
        expect(
                api.call(
                        HttpMethod.PUT,
                        staffPath(world.tngStaff.getId()) + "/role",
                        managerToken,
                        Map.of("roleCode", "BRANCH_MANAGER", "version", 0)),
                403,
                "ORGANIZATION_STAFF_MANAGEMENT_DENIED");
        expect(
                api.call(
                        HttpMethod.POST,
                        "/api/v1/staff",
                        managerToken,
                        createBody("BRANCH_STAFF", List.of(world.ann.getId()))),
                403,
                "ORGANIZATION_STAFF_MANAGEMENT_DENIED");
    }

    @Test
    void orgAdminCannotManageAnotherOrgAdmin() throws Exception {
        StaffUser second = api.staff("ORG_ADMIN", world.organizationId);
        expect(
                api.call(HttpMethod.POST, staffPath(second.getId()) + "/deactivate", adminToken, Map.of("version", 0)),
                403,
                "ORGANIZATION_STAFF_MANAGEMENT_DENIED");
    }

    @Test
    void nobodyManagesThemselvesHere() throws Exception {
        String self = staffPath(world.admin.getId());
        expect(
                api.call(
                        HttpMethod.PUT, self + "/role", adminToken, Map.of("roleCode", "BRANCH_MANAGER", "version", 0)),
                422,
                "ORGANIZATION_SELF_MANAGEMENT_DENIED");
        expect(
                api.call(HttpMethod.POST, self + "/deactivate", adminToken, Map.of("version", 0)),
                422,
                "ORGANIZATION_SELF_MANAGEMENT_DENIED");
        expect(
                api.call(HttpMethod.POST, self + "/unlock", adminToken, null),
                422,
                "ORGANIZATION_SELF_MANAGEMENT_DENIED");
        expect(
                api.call(HttpMethod.POST, self + "/password-reset", adminToken, null),
                422,
                "ORGANIZATION_SELF_MANAGEMENT_DENIED");
    }

    // ---------- visibility ----------

    @Test
    void otherOrganizationsAndInvisibleStaffAre404ButVisibleUnmanageableStaffIs403() throws Exception {
        expect(
                api.call(HttpMethod.GET, staffPath(other.tngStaff.getId()), adminToken, null),
                404,
                "SHARED_RESOURCE_NOT_FOUND");
        expect(
                api.call(
                        HttpMethod.POST,
                        staffPath(other.tngStaff.getId()) + "/deactivate",
                        adminToken,
                        Map.of("version", 0)),
                404,
                "SHARED_RESOURCE_NOT_FOUND");
        expect(
                api.call(HttpMethod.GET, staffPath(world.annStaff.getId()), managerToken, null),
                404,
                "SHARED_RESOURCE_NOT_FOUND");

        StaffUser twoBranches = api.staff("BRANCH_STAFF", world.organizationId);
        world.assign(twoBranches, world.tng);
        world.assign(twoBranches, world.ann);
        assertThat(api.call(HttpMethod.GET, staffPath(twoBranches.getId()), managerToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        expect(
                api.call(
                        HttpMethod.POST,
                        staffPath(twoBranches.getId()) + "/deactivate",
                        managerToken,
                        Map.of("version", 0)),
                403,
                "ORGANIZATION_STAFF_MANAGEMENT_DENIED");

        JsonNode list = api.body(api.call(HttpMethod.GET, "/api/v1/staff?size=100", managerToken, null));
        assertThat(list.get("content").valueStream().map(n -> n.get("id").asLong()))
                .contains(world.tngStaff.getId(), twoBranches.getId())
                .doesNotContain(world.annStaff.getId(), world.admin.getId());
    }

    // ---------- last ORG_ADMIN ----------

    @Test
    void theLastActiveOrgAdminCanNeitherBeDeactivatedNorDemoted() throws Exception {
        String path = staffPath(world.admin.getId());
        expect(
                api.call(HttpMethod.POST, path + "/deactivate", superToken, Map.of("version", 0)),
                422,
                "ORGANIZATION_LAST_ORG_ADMIN");
        expect(
                api.call(
                        HttpMethod.PUT,
                        path + "/role",
                        superToken,
                        Map.of("roleCode", "BRANCH_MANAGER", "branchIds", List.of(world.tng.getId()), "version", 0)),
                422,
                "ORGANIZATION_LAST_ORG_ADMIN");

        StaffUser second = api.staff("ORG_ADMIN", world.organizationId);
        assertThat(api.call(HttpMethod.POST, path + "/deactivate", superToken, Map.of("version", 0))
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        expect(
                api.call(HttpMethod.POST, staffPath(second.getId()) + "/deactivate", superToken, Map.of("version", 0)),
                422,
                "ORGANIZATION_LAST_ORG_ADMIN");
    }

    // ---------- sessions on deactivation and role change ----------

    @Test
    void deactivationRevokesAllSessionsAndIsAudited() throws Exception {
        MvcResult login = api.login(world.tngStaff);
        String refresh = AuthApi.refreshCookie(login);

        MvcResult result = api.call(
                HttpMethod.POST,
                staffPath(world.tngStaff.getId()) + "/deactivate",
                managerToken,
                Map.of("version", 0, "reason", "Left the company"));

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(api.body(result).get("active").asBoolean()).isFalse();
        assertThat(api.auth().refresh(refresh).getResponse().getStatus()).isEqualTo(401);
        assertThat(api.login(world.tngStaff).getResponse().getStatus()).isEqualTo(401);
        Map<String, Object> audit = api.auditRows("STAFF_USER", world.tngStaff.getId()).stream()
                .filter(r -> "STAFF_DEACTIVATED".equals(r.get("action")))
                .findFirst()
                .orElseThrow();
        assertThat(audit).containsEntry("actor_role", "BRANCH_MANAGER");
        assertThat((String) audit.get("summary")).contains("Left the company");
        assertThat(api.jsonOf(audit.get("after_state")).get("sessionsRevoked").asInt())
                .isEqualTo(1);

        expect(
                api.call(
                        HttpMethod.POST,
                        staffPath(world.tngStaff.getId()) + "/deactivate",
                        managerToken,
                        Map.of("version", 1)),
                409,
                "SHARED_CONFLICT");
        assertThat(api.call(
                                HttpMethod.POST,
                                staffPath(world.tngStaff.getId()) + "/reactivate",
                                managerToken,
                                Map.of("version", 1))
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        assertThat(api.login(world.tngStaff).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void roleChangeRevokesSessionsAndTheNextLoginCarriesTheNewRole() throws Exception {
        String refresh = AuthApi.refreshCookie(api.login(world.tngStaff));

        MvcResult result = api.call(
                HttpMethod.PUT,
                staffPath(world.tngStaff.getId()) + "/role",
                adminToken,
                Map.of("roleCode", "BRANCH_MANAGER", "version", 0));

        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(200);
        assertThat(api.body(result).at("/role/code").asString()).isEqualTo("BRANCH_MANAGER");
        assertThat(api.auth().refresh(refresh).getResponse().getStatus()).isEqualTo(401);
        assertThat(jdbc.queryForObject(
                        "SELECT revoked_reason FROM staff_session WHERE staff_user_id = ?",
                        String.class,
                        world.tngStaff.getId()))
                .isEqualTo("ROLE_CHANGED");
        JsonNode me = api.auth().body(api.auth().me(api.accessTokenOf(world.tngStaff)));
        assertThat(me.at("/role/code").asString()).isEqualTo("BRANCH_MANAGER");
        JsonNode after = api.jsonOf(api.auditRows("STAFF_USER", world.tngStaff.getId()).stream()
                .filter(r -> "STAFF_ROLE_CHANGED".equals(r.get("action")))
                .findFirst()
                .orElseThrow()
                .get("after_state"));
        assertThat(after.get("role").asString()).isEqualTo("BRANCH_MANAGER");
        assertThat(after.get("sessionsRevoked").asInt()).isEqualTo(1);
    }

    @Test
    void branchReassignmentTakesEffectOnTheNextRequestWithoutRevokingSessions() throws Exception {
        MvcResult login = api.login(world.tngStaff);
        String token = api.auth().accessToken(login);
        String refresh = AuthApi.refreshCookie(login);

        MvcResult result = api.call(
                HttpMethod.PUT,
                staffPath(world.tngStaff.getId()) + "/branches",
                adminToken,
                Map.of("branchIds", List.of(world.ann.getId()), "version", 0));

        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(200);
        assertThat(api.body(result).get("version").asLong())
                .as("optimistic lock covers assignments")
                .isEqualTo(1);
        assertThat(api.call(HttpMethod.GET, "/api/v1/branches/" + world.tng.getId(), token, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
        assertThat(api.call(HttpMethod.GET, "/api/v1/branches/" + world.ann.getId(), token, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        assertThat(api.auth().refresh(refresh).getResponse().getStatus()).isEqualTo(200);
        expect(
                api.call(
                        HttpMethod.PUT,
                        staffPath(world.tngStaff.getId()) + "/branches",
                        adminToken,
                        Map.of("branchIds", List.of(world.tng.getId()), "version", 0)),
                409,
                "SHARED_CONFLICT");
    }

    // ---------- creation rules ----------

    @Test
    void managerCreatesBranchStaffWithAOneTimeTemporaryPassword() throws Exception {
        MvcResult result = api.call(
                HttpMethod.POST, "/api/v1/staff", managerToken, createBody("BRANCH_STAFF", List.of(world.tng.getId())));

        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(201);
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        JsonNode body = api.body(result);
        long id = body.at("/staff/id").asLong();
        assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).isEqualTo("/api/v1/staff/" + id);
        assertThat(body.get("temporaryPassword").asString()).matches("^([a-z]{3,9}-){4}[0-9]{2}$");
        assertThat(body.at("/staff/passwordChangeRequired").asBoolean()).isTrue();
        assertThat(body.at("/staff/branches/0/code").asString()).isEqualTo("TNG");
        assertThat(body.at("/staff/organizationId").asLong()).isEqualTo(world.organizationId);
    }

    @Test
    void organizationScopeRulesForCreation() throws Exception {
        Map<String, Object> withOrg = createBody("BRANCH_STAFF", List.of(world.tng.getId()));
        withOrg.put("organizationId", other.organizationId);
        MvcResult notAllowed = api.call(HttpMethod.POST, "/api/v1/staff", adminToken, withOrg);
        expect(notAllowed, 400, "SHARED_VALIDATION_FAILED");
        assertThat(api.body(notAllowed).at("/errors/0/field").asString()).isEqualTo("organizationId");

        expect(
                api.call(HttpMethod.POST, "/api/v1/staff", superToken, createBody("ORG_ADMIN", List.of())),
                400,
                "SHARED_VALIDATION_FAILED");
        Map<String, Object> firstAdmin = createBody("ORG_ADMIN", List.of());
        firstAdmin.put("organizationId", other.organizationId);
        assertThat(api.call(HttpMethod.POST, "/api/v1/staff", superToken, firstAdmin)
                        .getResponse()
                        .getStatus())
                .isEqualTo(201);

        expect(
                api.call(
                        HttpMethod.POST,
                        "/api/v1/staff",
                        adminToken,
                        createBody("BRANCH_STAFF", List.of(other.tng.getId()))),
                422,
                "ORGANIZATION_INVALID_BRANCH_ASSIGNMENT");
        expect(
                api.call(HttpMethod.POST, "/api/v1/staff", adminToken, createBody("BRANCH_STAFF", List.of())),
                422,
                "ORGANIZATION_INVALID_BRANCH_ASSIGNMENT");
        expect(
                api.call(HttpMethod.POST, "/api/v1/staff", adminToken, createBody("ORG_ADMIN", List.of())),
                403,
                "ORGANIZATION_STAFF_MANAGEMENT_DENIED");

        Map<String, Object> taken = createBody("BRANCH_STAFF", List.of(world.tng.getId()));
        taken.put("username", world.tngStaff.getUsername().toUpperCase());
        expect(api.call(HttpMethod.POST, "/api/v1/staff", adminToken, taken), 409, "ORGANIZATION_STAFF_USERNAME_TAKEN");
    }

    @Test
    void superAdminMustNameTheOrganizationWhenListing() throws Exception {
        expect(api.call(HttpMethod.GET, "/api/v1/staff", superToken, null), 400, "SHARED_VALIDATION_FAILED");
        JsonNode list = api.body(api.call(
                HttpMethod.GET,
                "/api/v1/staff?organizationId=" + world.organizationId + "&size=100",
                superToken,
                null));
        assertThat(list.at("/page/totalElements").asInt()).isEqualTo(4);
        expect(
                api.call(HttpMethod.GET, "/api/v1/staff?organizationId=" + world.organizationId, adminToken, null),
                400,
                "SHARED_VALIDATION_FAILED");
    }

    @Test
    void staleVersionOnProfileUpdateIsAConflictAndProfileChangesAreAudited() throws Exception {
        String path = staffPath(world.tngStaff.getId());
        MvcResult updated = api.call(
                HttpMethod.PUT,
                path,
                managerToken,
                Map.of("fullName", "Priya Kumar", "email", "priya@example.in", "version", 0));
        assertThat(updated.getResponse().getStatus())
                .as(updated.getResponse().getContentAsString())
                .isEqualTo(200);
        JsonNode after = api.jsonOf(
                api.auditRows("STAFF_USER", world.tngStaff.getId()).getFirst().get("after_state"));
        assertThat(after.propertyNames()).containsExactlyInAnyOrder("fullName", "email");

        expect(
                api.call(HttpMethod.PUT, path, managerToken, Map.of("fullName", "Priya K", "version", 0)),
                409,
                "SHARED_CONFLICT");
    }

    // ---------- branch staff list and inactive branches ----------

    @Test
    void branchStaffListAndHasActiveBranchFlag() throws Exception {
        JsonNode tngStaff = api.body(
                api.call(HttpMethod.GET, "/api/v1/branches/" + world.tng.getId() + "/staff", managerToken, null));
        assertThat(tngStaff.valueStream().map(n -> n.get("id").asLong())).contains(world.tngStaff.getId());
        assertThat(api.call(HttpMethod.GET, "/api/v1/branches/" + world.ann.getId() + "/staff", managerToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);

        api.call(
                HttpMethod.POST,
                "/api/v1/branches/" + world.tng.getId() + "/deactivate",
                adminToken,
                Map.of("version", 0));

        JsonNode staff = api.body(api.call(HttpMethod.GET, staffPath(world.tngStaff.getId()), adminToken, null));
        assertThat(staff.get("hasActiveBranch").asBoolean()).isFalse();
        assertThat(staff.get("active").asBoolean()).as("staff stay active").isTrue();
        assertThat(api.login(world.tngStaff).getResponse().getStatus())
                .as("and can still log in")
                .isEqualTo(200);
    }
}
