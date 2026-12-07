package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import com.bakeflow.support.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

/**
 * Owner requirement (design change 1): branch access comes from current database data, never token claims. Every
 * test keeps using the <b>same access token</b> while assignments, branch status and organization status change.
 */
@IntegrationTest
class CurrentDataAccessIT {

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

    @BeforeEach
    void setUp() {
        api = new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
        world = BranchWorld.create(api, organizations, settings, branches, assignments, "Current Bakery");
    }

    private int get(String token, long branchId) throws Exception {
        return api.call(HttpMethod.GET, "/api/v1/branches/" + branchId, token, null)
                .getResponse()
                .getStatus();
    }

    @Test
    void unassignAndReassignTakeEffectOnTheNextRequest() throws Exception {
        String token = api.accessTokenOf(world.tngStaff);
        assertThat(get(token, world.tng.getId())).isEqualTo(200);

        world.unassign(world.tngStaff, world.tng);
        assertThat(get(token, world.tng.getId())).isEqualTo(403);

        world.assign(world.tngStaff, world.tng);
        assertThat(get(token, world.tng.getId())).isEqualTo(200);
    }

    @Test
    void deactivatingABranchBlocksBranchRolesAndWritesButNotAdminReads() throws Exception {
        String staffToken = api.accessTokenOf(world.tngStaff);
        String adminToken = api.accessTokenOf(world.admin);
        assertThat(get(staffToken, world.tng.getId())).isEqualTo(200);

        api.call(
                HttpMethod.POST,
                "/api/v1/branches/" + world.tng.getId() + "/deactivate",
                adminToken,
                Map.of("version", 0));

        assertThat(get(staffToken, world.tng.getId())).isEqualTo(403);
        assertThat(get(adminToken, world.tng.getId())).isEqualTo(200);
        MvcResult write = api.call(
                HttpMethod.PUT,
                "/api/v1/branches/" + world.tng.getId() + "/opening-hours",
                adminToken,
                Map.of("openingHours", java.util.List.of(), "version", 1)); // invalid body: the 409 comes first
        assertThat(write.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(write).get("code").asString()).isEqualTo("ORGANIZATION_BRANCH_INACTIVE");
        assertThat(api.body(write).get("errors")).isEmpty();
    }

    @Test
    void deactivatingTheOrganizationBlocksTheNextRequest() throws Exception {
        String adminToken = api.accessTokenOf(world.admin);
        String staffToken = api.accessTokenOf(world.tngStaff);
        String superToken = api.accessTokenOf(api.staff("SUPER_ADMIN", null));

        api.call(
                HttpMethod.POST,
                "/api/v1/platform/organizations/" + world.organizationId + "/deactivate",
                superToken,
                Map.of("version", 0));

        for (String token : new String[] {adminToken, staffToken}) {
            MvcResult result = api.call(HttpMethod.GET, "/api/v1/branches/" + world.tng.getId(), token, null);
            assertThat(result.getResponse().getStatus()).isEqualTo(403);
            assertThat(api.body(result).get("code").asString()).isEqualTo("ORGANIZATION_INACTIVE");
            MvcResult list = api.call(HttpMethod.GET, "/api/v1/branches", token, null);
            assertThat(api.body(list).get("code").asString()).isEqualTo("ORGANIZATION_INACTIVE");
        }
    }
}
