package com.bakeflow.organization;

import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** Shared wiring for the staff integration tests (the subclasses add {@code @IntegrationTest}). */
abstract class StaffItSupport {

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

    OrganizationApi newApi() {
        return new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
    }

    BranchWorld newWorld(OrganizationApi api, String name) {
        return BranchWorld.create(api, organizations, settings, branches, assignments, name);
    }

    static String staffPath(long staffId) {
        return "/api/v1/staff/" + staffId;
    }
}
