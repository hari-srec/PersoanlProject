package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.AuthApi;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.support.IntegrationTest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Platform organization management and the own organization profile, end to end (plan §6.3). */
@IntegrationTest
class OrganizationIT {

    private static final String PLATFORM = "/api/v1/platform/organizations";
    private static final String OWN = "/api/v1/organization";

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
    JdbcTemplate jdbc;

    OrganizationApi api;
    StaffUser superAdmin;
    String superToken;

    @BeforeEach
    void setUp() throws Exception {
        api = new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
        superAdmin = api.staff("SUPER_ADMIN", null);
        superToken = api.accessTokenOf(superAdmin);
    }

    private JsonNode createOrganization(String displayName) throws Exception {
        MvcResult result = api.call(
                HttpMethod.POST,
                PLATFORM,
                superToken,
                OrganizationApi.organizationBody(displayName, TestOrganizations.randomGstin()));
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(201);
        return api.body(result);
    }

    // ---------- platform ----------

    @Test
    void superAdminCreatesOrganizationWithDefaultSettingsAndAudit() throws Exception {
        String gstin = TestOrganizations.randomGstin();
        MvcResult result = api.call(
                HttpMethod.POST,
                PLATFORM,
                superToken,
                OrganizationApi.organizationBody("Marina Bakes", gstin.toLowerCase()));

        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        JsonNode body = api.body(result);
        long id = body.get("id").asLong();
        assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).isEqualTo(PLATFORM + "/" + id);
        assertThat(body.get("gstin").asString()).as("upper-cased").isEqualTo(gstin);
        assertThat(body.get("stateCode").asString()).isEqualTo("33");
        assertThat(body.get("active").asBoolean()).isTrue();
        assertThat(body.get("version").asLong()).isZero();
        assertThat(body.get("createdAt").asString()).endsWith("Z");

        Map<String, Object> settings = jdbc.queryForMap(
                "SELECT checkout_reservation_minutes, no_show_refund_policy FROM organization_setting"
                        + " WHERE organization_id = ?",
                id);
        assertThat(settings)
                .containsEntry("checkout_reservation_minutes", 15)
                .containsEntry("no_show_refund_policy", "FULL_REFUND");

        List<Map<String, Object>> audit = api.auditRows("ORGANIZATION", id);
        assertThat(audit).singleElement().satisfies(row -> {
            assertThat(row).containsEntry("action", "ORGANIZATION_CREATED");
            assertThat(row).containsEntry("created_by", "STAFF:" + superAdmin.getId());
            assertThat(row).containsEntry("actor_role", "SUPER_ADMIN");
            assertThat(((Number) row.get("organization_id")).longValue()).isEqualTo(id);
            assertThat(api.jsonOf(row.get("after_state")).get("gstin").asString())
                    .isEqualTo(gstin);
        });
    }

    @Test
    void invalidOrForeignStateGstinIsAFieldErrorAndATakenGstinIsAConflict() throws Exception {
        MvcResult wrongCheckDigit = api.call(
                HttpMethod.POST,
                PLATFORM,
                superToken,
                OrganizationApi.organizationBody("Bad Digit", "33AABCC1234D1Z5"));
        assertThat(wrongCheckDigit.getResponse().getStatus()).isEqualTo(400);
        assertThat(api.body(wrongCheckDigit).at("/errors/0/field").asString()).isEqualTo("gstin");
        assertThat(api.body(wrongCheckDigit).at("/errors/0/message").asString())
                .isEqualTo("is not a valid Tamil Nadu GSTIN");

        MvcResult otherState = api.call(
                HttpMethod.POST, PLATFORM, superToken, OrganizationApi.organizationBody("Mumbai", "27AAPFU0939F1ZV"));
        assertThat(otherState.getResponse().getStatus()).isEqualTo(400);

        MvcResult taken = api.call(
                HttpMethod.POST, PLATFORM, superToken, OrganizationApi.organizationBody("Copy Cat", "33AABCC1234D1ZI"));
        assertThat(taken.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(taken).get("code").asString()).isEqualTo("ORGANIZATION_GSTIN_TAKEN");
    }

    @Test
    void unknownOrganizationIs404() throws Exception {
        MvcResult result = api.call(HttpMethod.GET, PLATFORM + "/999999", superToken, null);
        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(api.body(result).get("code").asString()).isEqualTo("SHARED_RESOURCE_NOT_FOUND");
    }

    @Test
    void listFiltersByActiveAndRejectsUnknownSortProperties() throws Exception {
        JsonNode active = createOrganization("Listing Active");
        JsonNode inactive = createOrganization("Listing Inactive");
        api.call(
                HttpMethod.POST,
                PLATFORM + "/" + inactive.get("id").asLong() + "/deactivate",
                superToken,
                Map.of("version", 0));

        JsonNode inactiveList =
                api.body(api.call(HttpMethod.GET, PLATFORM + "?active=false&size=100", superToken, null));
        assertThat(inactiveList
                        .get("content")
                        .valueStream()
                        .map(n -> n.get("id").asLong()))
                .contains(inactive.get("id").asLong())
                .doesNotContain(active.get("id").asLong());
        assertThat(inactiveList.at("/page/size").asInt()).isEqualTo(100);

        MvcResult badSort = api.call(HttpMethod.GET, PLATFORM + "?sort=gstin,asc", superToken, null);
        assertThat(badSort.getResponse().getStatus()).isEqualTo(400);
        assertThat(api.body(badSort).at("/errors/0/field").asString()).isEqualTo("sort");
    }

    // ---------- own organization ----------

    @Test
    void orgAdminReadsAndUpdatesOwnProfileWithOptimisticLockingAndAudit() throws Exception {
        JsonNode created = createOrganization("Adyar Ovens");
        long id = created.get("id").asLong();
        String adminToken = api.accessTokenOf(api.staff("ORG_ADMIN", id));

        JsonNode own = api.body(api.call(HttpMethod.GET, OWN, adminToken, null));
        assertThat(own.get("id").asLong()).isEqualTo(id);

        String newGstin = TestOrganizations.randomGstin();
        Map<String, Object> update = new HashMap<>(OrganizationApi.organizationBody("Adyar Ovens", newGstin));
        update.put("displayName", "Adyar Ovens & Cakes");
        update.put("legalName", created.get("legalName").asString());
        update.put("email", created.get("email").asString());
        update.put("version", 0);

        MvcResult updated = api.call(HttpMethod.PUT, OWN, adminToken, update);
        assertThat(updated.getResponse().getStatus())
                .as(updated.getResponse().getContentAsString())
                .isEqualTo(200);
        assertThat(api.body(updated).get("version").asLong()).isEqualTo(1);
        assertThat(api.body(updated).get("displayName").asString()).isEqualTo("Adyar Ovens & Cakes");

        Map<String, Object> audit = api.auditRows("ORGANIZATION", id).getFirst();
        assertThat(audit).containsEntry("action", "ORGANIZATION_UPDATED").containsEntry("actor_role", "ORG_ADMIN");
        JsonNode after = api.jsonOf(audit.get("after_state"));
        assertThat(after.propertyNames()).as("only changed fields").containsExactlyInAnyOrder("displayName", "gstin");
        assertThat(api.jsonOf(audit.get("before_state")).get("gstin").asString())
                .isEqualTo(created.get("gstin").asString());

        MvcResult stale = api.call(HttpMethod.PUT, OWN, adminToken, update); // still version 0
        assertThat(stale.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(stale).get("code").asString()).isEqualTo("SHARED_CONFLICT");
        assertThat(api.body(stale).get("detail").asString())
                .isEqualTo("Someone else changed this record. Reload and try again.");

        update.put("version", 1);
        update.put("gstin", "33AABCC1234D1ZI"); // organization 1's GSTIN
        MvcResult taken = api.call(HttpMethod.PUT, OWN, adminToken, update);
        assertThat(api.body(taken).get("code").asString()).isEqualTo("ORGANIZATION_GSTIN_TAKEN");
    }

    @Test
    void branchStaffMayReadButNotEditAndSuperAdminHasNoOwnOrganization() throws Exception {
        long id = createOrganization("Porur Bakes").get("id").asLong();
        String staffToken = api.accessTokenOf(api.staff("BRANCH_STAFF", id));

        assertThat(api.call(HttpMethod.GET, OWN, staffToken, null).getResponse().getStatus())
                .isEqualTo(200);
        Map<String, Object> valid =
                new HashMap<>(OrganizationApi.organizationBody("Porur Bakes", TestOrganizations.randomGstin()));
        valid.put("version", 0);
        MvcResult edit = api.call(HttpMethod.PUT, OWN, staffToken, valid);
        assertThat(edit.getResponse().getStatus()).isEqualTo(403);
        assertThat(api.body(edit).get("code").asString()).isEqualTo("SHARED_FORBIDDEN");

        MvcResult superOwn = api.call(HttpMethod.GET, OWN, superToken, null);
        assertThat(superOwn.getResponse().getStatus())
                .as("no own-organization permission")
                .isEqualTo(403);
        assertThat(api.call(HttpMethod.GET, PLATFORM, staffToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
    }

    @Test
    void ordinaryStaffSeeOnlyTheirOwnOrganization() throws Exception {
        long first = createOrganization("Own One").get("id").asLong();
        createOrganization("Own Two");
        String token = api.accessTokenOf(api.staff("BRANCH_MANAGER", first));

        assertThat(api.body(api.call(HttpMethod.GET, OWN, token, null))
                        .get("id")
                        .asLong())
                .isEqualTo(first);
    }

    // ---------- deactivation (ADR-050, OQ-46) ----------

    @Test
    void deactivationRevokesSessionsBlocksLoginAndRefreshUntilReactivated() throws Exception {
        long id = createOrganization("Closing Bakes").get("id").asLong();
        StaffUser admin = api.staff("ORG_ADMIN", id);
        MvcResult login = api.login(admin);
        String accessToken = api.auth().accessToken(login);
        String refreshToken = AuthApi.refreshCookie(login);

        MvcResult deactivated =
                api.call(HttpMethod.POST, PLATFORM + "/" + id + "/deactivate", superToken, Map.of("version", 0));
        assertThat(deactivated.getResponse().getStatus()).isEqualTo(200);
        assertThat(api.body(deactivated).get("active").asBoolean()).isFalse();
        assertThat(api.body(deactivated).get("version").asLong()).isEqualTo(1);
        Map<String, Object> audit = api.auditRows("ORGANIZATION", id).getFirst();
        assertThat(audit).containsEntry("action", "ORGANIZATION_DEACTIVATED");
        assertThat(api.jsonOf(audit.get("after_state")).get("sessionsRevoked").asInt())
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT revoked_reason FROM staff_session WHERE staff_user_id = ?",
                        String.class,
                        admin.getId()))
                .isEqualTo("ADMIN_REVOKED");

        MvcResult refresh = api.auth().refresh(refreshToken);
        assertThat(refresh.getResponse().getStatus()).isEqualTo(401);

        MvcResult withOldToken = api.call(HttpMethod.GET, OWN, accessToken, null);
        assertThat(withOldToken.getResponse().getStatus())
                .as("current data, not token claims")
                .isEqualTo(403);
        assertThat(api.body(withOldToken).get("code").asString()).isEqualTo("ORGANIZATION_INACTIVE");

        MvcResult loginAgain = api.login(admin);
        assertThat(loginAgain.getResponse().getStatus()).isEqualTo(401);
        assertThat(api.body(loginAgain).get("code").asString()).isEqualTo("AUTH_LOGIN_FAILED");
        Map<String, Object> loginAudit =
                api.auditRows("STAFF_USER", admin.getId()).getFirst();
        assertThat(loginAudit).containsEntry("action", "LOGIN_FAILED");
        assertThat(api.jsonOf(loginAudit.get("after_state")).get("reason").asString())
                .isEqualTo("ORGANIZATION_INACTIVE");
        assertThat(jdbc.queryForObject(
                        "SELECT failed_login_count FROM staff_user WHERE id = ?", Integer.class, admin.getId()))
                .as("not a password failure")
                .isZero();

        MvcResult again =
                api.call(HttpMethod.POST, PLATFORM + "/" + id + "/deactivate", superToken, Map.of("version", 1));
        assertThat(again.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(again).get("code").asString()).isEqualTo("SHARED_CONFLICT");

        MvcResult reactivated =
                api.call(HttpMethod.POST, PLATFORM + "/" + id + "/reactivate", superToken, Map.of("version", 1));
        assertThat(reactivated.getResponse().getStatus()).isEqualTo(200);
        assertThat(api.auditRows("ORGANIZATION", id).getFirst()).containsEntry("action", "ORGANIZATION_REACTIVATED");
        assertThat(api.login(admin).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void deactivationWithAStaleVersionChangesNothing() throws Exception {
        long id = createOrganization("Stale Bakes").get("id").asLong();
        StaffUser admin = api.staff("ORG_ADMIN", id);
        String refreshToken = AuthApi.refreshCookie(api.login(admin));

        MvcResult stale =
                api.call(HttpMethod.POST, PLATFORM + "/" + id + "/deactivate", superToken, Map.of("version", 5));

        assertThat(stale.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.auth().refresh(refreshToken).getResponse().getStatus())
                .as("sessions untouched")
                .isEqualTo(200);
    }
}
