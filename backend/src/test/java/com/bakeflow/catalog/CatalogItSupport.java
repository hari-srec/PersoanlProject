package com.bakeflow.catalog;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** Shared wiring for catalog integration tests (subclasses add {@code @IntegrationTest}). */
public abstract class CatalogItSupport {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JsonMapper json;

    @Autowired
    protected StaffUserRepository staffUsers;

    @Autowired
    protected RoleRepository roles;

    @Autowired
    protected PasswordEncoder encoder;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected OrganizationRepository organizations;

    @Autowired
    protected OrganizationSettingRepository settings;

    @Autowired
    protected BranchRepository branches;

    @Autowired
    protected StaffBranchAssignmentRepository assignments;

    @Autowired
    protected TestCatalog catalog;

    protected OrganizationApi newApi() {
        return new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
    }

    protected BranchWorld newWorld(OrganizationApi api, String name) {
        return BranchWorld.create(api, organizations, settings, branches, assignments, name);
    }

    /** A caller for direct service calls (audit actor SYSTEM, no security context). */
    protected static AuthenticatedStaff orgAdminOf(long organizationId) {
        return new AuthenticatedStaff(0, organizationId, "ORG_ADMIN", 0, false);
    }

    /** Pairs of overlapping periods of one parent table, as "id/id" strings (should always be empty). */
    protected List<String> overlaps(String table, String parentColumn) {
        return jdbc.queryForList(
                "SELECT CONCAT(a.id, '/', b.id) FROM " + table + " a JOIN " + table + " b ON a."
                        + parentColumn + " = b." + parentColumn
                        + " AND a.id < b.id WHERE a.effective_from < COALESCE(b.effective_to,"
                        + " '9999-12-31') AND b.effective_from < COALESCE(a.effective_to, '9999-12-31')",
                String.class);
    }

    protected static Map<String, Object> version(long version) {
        return Map.of("version", version);
    }
}
