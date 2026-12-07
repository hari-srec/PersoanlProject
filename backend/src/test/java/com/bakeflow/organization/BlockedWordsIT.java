package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.AuthApi;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Branch names/codes and the organization name are blocked password words, read per check (ADR-050). */
@IntegrationTest
class BlockedWordsIT {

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

    @Test
    void branchNameBecomesABlockedWordAsSoonAsTheBranchExists() throws Exception {
        OrganizationApi api = new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
        Organization organization = TestOrganizations.create(organizations, settings, "Kilpauk Sweets");
        StaffUser staff = api.staff("BRANCH_STAFF", organization.getId());
        String token = api.accessTokenOf(staff);

        // allowed before the branch exists
        assertThat(change(api, token, OrganizationApi.PASSWORD, "Mylapore#2026!x")
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        token = api.accessTokenOf(staff, "Mylapore#2026!x");

        TestOrganizations.createBranch(branches, organization.getId(), "MYL", "Mylapore");

        MvcResult rejected = change(api, token, "Mylapore#2026!x", "Mylap0re@2026#");
        assertThat(rejected.getResponse().getStatus()).isEqualTo(400);
        JsonNode problem = api.body(rejected);
        assertThat(problem.get("code").asString()).isEqualTo("AUTH_PASSWORD_POLICY_VIOLATION");
        assertThat(problem.at("/errors/0/field").asString()).isEqualTo("newPassword");

        MvcResult organizationName = change(api, token, "Mylapore#2026!x", "KilpaukSweets#1");
        assertThat(organizationName.getResponse().getStatus())
                .as("organization display name")
                .isEqualTo(400);

        MvcResult passphrase = change(api, token, "Mylapore#2026!x", "evening rusk near mylapore tank");
        assertThat(passphrase.getResponse().getStatus())
                .as("merely containing the word is fine")
                .isEqualTo(200);
    }

    @Test
    void otherOrganizationsBranchesDoNotCount() throws Exception {
        OrganizationApi api = new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
        Organization mine = TestOrganizations.create(organizations, settings, "Plain Ovens");
        Organization theirs = TestOrganizations.create(organizations, settings, "Their Ovens");
        TestOrganizations.createBranch(branches, theirs.getId(), "PER", "Perambur");
        String token = api.accessTokenOf(api.staff("BRANCH_STAFF", mine.getId()));

        assertThat(change(api, token, OrganizationApi.PASSWORD, "Perambur#2026!x")
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
    }

    private static MvcResult change(OrganizationApi api, String token, String current, String next) throws Exception {
        return api.auth().changePassword(token, current, next, AuthApi.newCorrelationId());
    }
}
