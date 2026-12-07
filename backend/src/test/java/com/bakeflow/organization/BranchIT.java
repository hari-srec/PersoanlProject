package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import com.bakeflow.support.IntegrationTest;
import java.util.ArrayList;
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

/** Branch endpoints end to end (branch-api.md, plan §6.3 BranchIT). */
@IntegrationTest
class BranchIT {

    private static final String BRANCHES = "/api/v1/branches";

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

    @Autowired
    OrganizationRepository organizations;

    @Autowired
    OrganizationSettingRepository settings;

    @Autowired
    BranchRepository branches;

    @Autowired
    StaffBranchAssignmentRepository assignments;

    OrganizationApi api;
    BranchWorld world;
    String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        api = new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
        world = BranchWorld.create(api, organizations, settings, branches, assignments, "Branch Bakery");
        adminToken = api.accessTokenOf(world.admin);
    }

    private static Map<String, Object> createBody(String code, String name) {
        Map<String, Object> body = new HashMap<>();
        body.put("code", code);
        body.put("name", name);
        body.put("address", Map.of("line1", "4 Arcot Road", "city", "Chennai", "pincode", "600087"));
        body.put("phone", "+914426161234");
        return body;
    }

    private static Map<String, Object> updateBody(String name, long version) {
        Map<String, Object> body = new HashMap<>(createBody("ignored", name));
        body.remove("code");
        body.put("hasPickup", true);
        body.put("hasDelivery", false);
        body.put("version", version);
        return body;
    }

    private static List<Map<String, Object>> week(String opensAt, String closesAt) {
        List<Map<String, Object>> week = new ArrayList<>();
        for (int day = 1; day <= 7; day++) {
            week.add(Map.of("dayOfWeek", day, "closed", false, "opensAt", opensAt, "closesAt", closesAt));
        }
        return week;
    }

    @Test
    void createsBranchWithDefaultHoursLocationAndAudit() throws Exception {
        MvcResult result = api.call(HttpMethod.POST, BRANCHES, adminToken, createBody("VDP", "Vadapalani"));

        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(201);
        JsonNode body = api.body(result);
        long id = body.get("id").asLong();
        assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).isEqualTo(BRANCHES + "/" + id);
        assertThat(body.get("hasPickup").asBoolean()).isTrue();
        assertThat(body.get("hasDelivery").asBoolean()).isFalse();
        assertThat(body.get("openingHours")).hasSize(7);
        assertThat(body.at("/openingHours/6/opensAt").asString()).isEqualTo("07:00");
        assertThat(body.at("/openingHours/6/closesAt").asString()).isEqualTo("21:00");

        Map<String, Object> audit = api.auditRows("BRANCH", id).getFirst();
        assertThat(audit).containsEntry("action", "BRANCH_CREATED").containsEntry("actor_role", "ORG_ADMIN");
        assertThat(api.jsonOf(audit.get("after_state")).get("code").asString()).isEqualTo("VDP");
        assertThat(jdbc.queryForObject(
                        "SELECT branch_id FROM audit_log WHERE entity_type = 'BRANCH' AND entity_id = ?",
                        Long.class,
                        String.valueOf(id)))
                .isEqualTo(id);
    }

    @Test
    void duplicateCodeOrNameIsAConflictAlsoAgainstInactiveBranches() throws Exception {
        api.call(HttpMethod.POST, BRANCHES + "/" + world.vel.getId() + "/deactivate", adminToken, Map.of("version", 0));

        MvcResult code = api.call(HttpMethod.POST, BRANCHES, adminToken, createBody("VEL", "Velachery Two"));
        assertThat(code.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(code).get("code").asString()).isEqualTo("ORGANIZATION_BRANCH_CODE_TAKEN");

        MvcResult name = api.call(HttpMethod.POST, BRANCHES, adminToken, createBody("VLC", "velachery"));
        assertThat(name.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(name).get("code").asString()).isEqualTo("ORGANIZATION_BRANCH_NAME_TAKEN");
    }

    @Test
    void updateKeepsTheCodeUsesOptimisticLockingAndAuditsChangedFields() throws Exception {
        String path = BRANCHES + "/" + world.ann.getId();

        MvcResult withCode = api.call(HttpMethod.PUT, path, adminToken, new HashMap<>(updateBody("Anna Nagar", 0)) {
            {
                put("code", "ANX");
            }
        });
        assertThat(withCode.getResponse().getStatus()).isEqualTo(400);
        assertThat(api.body(withCode).at("/errors/0/field").asString()).isEqualTo("code");

        MvcResult updated = api.call(HttpMethod.PUT, path, adminToken, updateBody("Anna Nagar West", 0));
        assertThat(updated.getResponse().getStatus())
                .as(updated.getResponse().getContentAsString())
                .isEqualTo(200);
        assertThat(api.body(updated).get("code").asString()).isEqualTo("ANN");
        assertThat(api.body(updated).get("version").asLong()).isEqualTo(1);
        JsonNode after =
                api.jsonOf(api.auditRows("BRANCH", world.ann.getId()).getFirst().get("after_state"));
        assertThat(after.propertyNames()).contains("name", "addressLine1").doesNotContain("code");

        MvcResult stale = api.call(HttpMethod.PUT, path, adminToken, updateBody("Anna Nagar East", 0));
        assertThat(stale.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(stale).get("code").asString()).isEqualTo("SHARED_CONFLICT");

        MvcResult nameTaken = api.call(HttpMethod.PUT, path, adminToken, updateBody("T. Nagar", 1));
        assertThat(api.body(nameTaken).get("code").asString()).isEqualTo("ORGANIZATION_BRANCH_NAME_TAKEN");
    }

    @Test
    void openingHoursAreReplacedInPlaceAndBumpTheBranchVersion() throws Exception {
        String path = BRANCHES + "/" + world.tng.getId() + "/opening-hours";
        List<Map<String, Object>> week = week("06:30", "22:00");
        week.set(6, Map.of("dayOfWeek", 7, "closed", true));

        MvcResult result = api.call(HttpMethod.PUT, path, adminToken, Map.of("openingHours", week, "version", 0));

        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(200);
        JsonNode body = api.body(result);
        assertThat(body.get("version").asLong()).isEqualTo(1);
        assertThat(body.at("/openingHours/0/opensAt").asString()).isEqualTo("06:30");
        assertThat(body.at("/openingHours/6/closed").asBoolean()).isTrue();
        assertThat(body.at("/openingHours/6/opensAt").isNull()).isTrue();
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM branch_opening_hours WHERE branch_id = ?",
                        Integer.class,
                        world.tng.getId()))
                .isEqualTo(7);
        Map<String, Object> audit = api.auditRows("BRANCH", world.tng.getId()).getFirst();
        assertThat(audit).containsEntry("action", "BRANCH_OPENING_HOURS_UPDATED");
        assertThat(api.jsonOf(audit.get("after_state")).get("SUNDAY").asString())
                .isEqualTo("CLOSED");

        MvcResult stale = api.call(HttpMethod.PUT, path, adminToken, Map.of("openingHours", week, "version", 0));
        assertThat(stale.getResponse().getStatus()).as("version was bumped").isEqualTo(409);
    }

    @Test
    void inconsistentOpeningHoursAreFieldErrors() throws Exception {
        String path = BRANCHES + "/" + world.tng.getId() + "/opening-hours";
        List<Map<String, Object>> equalTimes = week("09:00", "09:00");
        List<Map<String, Object>> mondayTwice = week("07:00", "21:00");
        mondayTwice.set(6, mondayTwice.get(0));

        for (List<Map<String, Object>> invalid : List.of(equalTimes, mondayTwice)) {
            MvcResult result =
                    api.call(HttpMethod.PUT, path, adminToken, Map.of("openingHours", invalid, "version", 0));
            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(api.body(result).at("/errors/0/field").asString()).isEqualTo("openingHours");
        }
    }

    @Test
    void deactivateAndReactivate() throws Exception {
        String path = BRANCHES + "/" + world.vel.getId();

        MvcResult deactivated = api.call(HttpMethod.POST, path + "/deactivate", adminToken, Map.of("version", 0));
        assertThat(deactivated.getResponse().getStatus()).isEqualTo(200);
        assertThat(api.body(deactivated).get("active").asBoolean()).isFalse();

        MvcResult again = api.call(HttpMethod.POST, path + "/deactivate", adminToken, Map.of("version", 1));
        assertThat(api.body(again).get("code").asString()).isEqualTo("ORGANIZATION_BRANCH_INACTIVE");

        MvcResult reactivated = api.call(HttpMethod.POST, path + "/reactivate", adminToken, Map.of("version", 1));
        assertThat(reactivated.getResponse().getStatus()).isEqualTo(200);
        assertThat(api.auditRows("BRANCH", world.vel.getId()).getFirst()).containsEntry("action", "BRANCH_REACTIVATED");

        MvcResult active = api.call(HttpMethod.POST, path + "/reactivate", adminToken, Map.of("version", 2));
        assertThat(active.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(active).get("code").asString()).isEqualTo("SHARED_CONFLICT");
    }

    @Test
    void listFiltersForOrgAdminAndShowsBranchRolesOnlyTheirActiveBranches() throws Exception {
        api.call(HttpMethod.POST, BRANCHES + "/" + world.vel.getId() + "/deactivate", adminToken, Map.of("version", 0));
        world.assign(world.tngStaff, world.vel); // assigned, but inactive

        assertThat(codes(api.call(HttpMethod.GET, BRANCHES, adminToken, null))).containsExactly("ANN", "TNG");
        assertThat(codes(api.call(HttpMethod.GET, BRANCHES + "?active=all", adminToken, null)))
                .containsExactly("ANN", "TNG", "VEL");
        assertThat(codes(api.call(HttpMethod.GET, BRANCHES + "?active=false", adminToken, null)))
                .containsExactly("VEL");
        assertThat(api.call(HttpMethod.GET, BRANCHES + "?active=maybe", adminToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(400);

        String staffToken = api.accessTokenOf(world.tngStaff);
        assertThat(codes(api.call(HttpMethod.GET, BRANCHES + "?active=all", staffToken, null)))
                .containsExactly("TNG");
    }

    @Test
    void superAdminSeesBranchesOnlyThroughThePlatformEndpoint() throws Exception {
        String superToken = api.accessTokenOf(api.staff("SUPER_ADMIN", null));

        JsonNode list = api.body(api.call(
                HttpMethod.GET,
                "/api/v1/platform/organizations/" + world.organizationId + "/branches",
                superToken,
                null));
        assertThat(list.valueStream().map(n -> n.get("code").asString())).containsExactly("ANN", "TNG", "VEL");
        assertThat(api.call(HttpMethod.GET, "/api/v1/platform/organizations/999999/branches", superToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(404);
        assertThat(api.call(HttpMethod.GET, BRANCHES, superToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
        assertThat(api.call(HttpMethod.GET, BRANCHES + "/" + world.ann.getId(), superToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
    }

    private List<String> codes(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return api.body(result).valueStream().map(n -> n.get("code").asString()).toList();
    }
}
