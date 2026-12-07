package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import com.bakeflow.support.IntegrationTest;
import java.util.Map;
import org.jspecify.annotations.Nullable;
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
 * The branch access matrix of branch-access-control.md §2–3 against the real database: role × (own active branch,
 * other branch of the organization, inactive branch read/write, another organization's branch, unknown ID).
 */
@IntegrationTest
class BranchAccessIT {

    private static final String PROBE = "/api/v1/test/branches/%d/probe";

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
    BranchWorld other;

    @BeforeEach
    void setUp() {
        api = new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
        world = BranchWorld.create(api, organizations, settings, branches, assignments, "Access Bakery");
        other = BranchWorld.create(api, organizations, settings, branches, assignments, "Other Bakery");
        jdbc.update("UPDATE branch SET is_active = FALSE WHERE id = ?", world.vel.getId());
        world.assign(world.tngStaff, world.vel); // assigned to an inactive branch
    }

    private int read(StaffUser staff, long branchId) throws Exception {
        return status(api.call(HttpMethod.GET, "/api/v1/branches/" + branchId, api.accessTokenOf(staff), null), null);
    }

    private int write(StaffUser staff, long branchId, @Nullable String expectedCode) throws Exception {
        return status(
                api.call(HttpMethod.POST, PROBE.formatted(branchId), api.accessTokenOf(staff), Map.of("text", "hi")),
                expectedCode);
    }

    private int status(MvcResult result, @Nullable String expectedCode) throws Exception {
        int status = result.getResponse().getStatus();
        if (expectedCode != null) {
            assertThat(api.body(result).get("code").asString()).isEqualTo(expectedCode);
        }
        return status;
    }

    @Test
    void orgAdminReadsEveryBranchOfItsOrganizationAndWritesOnlyActiveOnes() throws Exception {
        assertThat(read(world.admin, world.ann.getId())).isEqualTo(200);
        assertThat(read(world.admin, world.vel.getId()))
                .as("inactive branch: read allowed")
                .isEqualTo(200);
        assertThat(write(world.admin, world.ann.getId(), null)).isEqualTo(200);
        assertThat(write(world.admin, world.vel.getId(), "ORGANIZATION_BRANCH_INACTIVE"))
                .isEqualTo(409);
        assertThat(read(world.admin, other.ann.getId()))
                .as("another organization")
                .isEqualTo(404);
        assertThat(write(world.admin, other.ann.getId(), "SHARED_RESOURCE_NOT_FOUND"))
                .isEqualTo(404);
        assertThat(read(world.admin, 99_999_999L)).isEqualTo(404);
    }

    @Test
    void branchRolesReachOnlyAssignedActiveBranches() throws Exception {
        for (StaffUser staff : new StaffUser[] {world.tngManager, world.tngStaff}) {
            assertThat(read(staff, world.tng.getId())).isEqualTo(200);
            assertThat(write(staff, world.tng.getId(), null)).isEqualTo(200);
            assertThat(read(staff, world.ann.getId()))
                    .as("same organization, not assigned")
                    .isEqualTo(403);
            assertThat(write(staff, world.ann.getId(), "ORGANIZATION_BRANCH_ACCESS_DENIED"))
                    .isEqualTo(403);
            assertThat(read(staff, other.tng.getId()))
                    .as("another organization")
                    .isEqualTo(404);
            assertThat(read(staff, 99_999_999L)).isEqualTo(404);
        }
        assertThat(read(world.tngStaff, world.vel.getId()))
                .as("assigned but inactive")
                .isEqualTo(403);
        assertThat(write(world.tngStaff, world.vel.getId(), "ORGANIZATION_BRANCH_ACCESS_DENIED"))
                .isEqualTo(403);
    }

    @Test
    void superAdminHasNoBranchAccess() throws Exception {
        StaffUser superAdmin = api.staff("SUPER_ADMIN", null);
        // no ORGANIZATION_BRANCH_VIEW / ORGANIZATION_PROFILE_VIEW: the permission check answers before the branch
        assertThat(read(superAdmin, world.ann.getId())).isEqualTo(403);
        assertThat(write(superAdmin, world.ann.getId(), "SHARED_FORBIDDEN")).isEqualTo(403);
    }

    @Test
    void deniedChecksDoNotRevealTheBranch() throws Exception {
        MvcResult result = api.call(
                HttpMethod.GET, "/api/v1/branches/" + other.ann.getId(), api.accessTokenOf(world.tngStaff), null);

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("Anna Nagar")
                .doesNotContain("\"ANN\"");
    }
}
