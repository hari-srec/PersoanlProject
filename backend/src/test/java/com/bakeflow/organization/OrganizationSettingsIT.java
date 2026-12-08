package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.support.IntegrationTest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Organization settings end to end, including the published OrganizationSettingsApi (plan §6.3). */
@IntegrationTest
class OrganizationSettingsIT {

    private static final String SETTINGS = "/api/v1/organization/settings";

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
    OrganizationSettingRepository settingRows;

    @Autowired
    OrganizationSettingsApi settingsApi;

    OrganizationApi api;
    long organizationId;
    String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        api = new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
        Organization organization = TestOrganizations.create(organizations, settingRows, "Settings Bakery");
        organizationId = organization.getId();
        adminToken = api.accessTokenOf(api.staff("ORG_ADMIN", organizationId));
    }

    private static Map<String, Object> body(String policy, Object percent, long version) {
        Map<String, Object> body = new HashMap<>();
        body.put("adjustmentApprovalQtyThreshold", 5);
        body.put("adjustmentApprovalValueThreshold", "500.00");
        body.put("checkoutReservationMinutes", 15);
        body.put("onlineSaleCutoffMinutes", 120);
        body.put("nearExpiryHours", 4);
        body.put("noShowRefundPolicy", policy);
        body.put("noShowRefundPercent", percent);
        body.put("version", version);
        return body;
    }

    @Test
    void returnsDefaultsWithDecimalStrings() throws Exception {
        JsonNode settings = api.body(api.call(HttpMethod.GET, SETTINGS, adminToken, null));

        assertThat(settings.get("adjustmentApprovalQtyThreshold").asInt()).isEqualTo(5);
        assertThat(settings.get("adjustmentApprovalValueThreshold").isString()).isTrue();
        assertThat(settings.get("adjustmentApprovalValueThreshold").asString()).isEqualTo("500.00");
        assertThat(settings.get("noShowRefundPolicy").asString()).isEqualTo("FULL_REFUND");
        assertThat(settings.get("noShowRefundPercent").isNull()).isTrue();
        assertThat(settings.get("version").asLong()).isZero();
    }

    @Test
    void orgAdminUpdatesAuditsOnlyChangedFieldsAndTheApiSeesTheNewValues() throws Exception {
        MvcResult result = api.call(HttpMethod.PUT, SETTINGS, adminToken, body("PARTIAL_REFUND", "50", 0));

        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(200);
        JsonNode updated = api.body(result);
        assertThat(updated.get("noShowRefundPercent").asString()).isEqualTo("50.00");
        assertThat(updated.get("version").asLong()).isEqualTo(1);

        Long settingId = jdbc.queryForObject(
                "SELECT id FROM organization_setting WHERE organization_id = ?", Long.class, organizationId);
        List<Map<String, Object>> audit = api.auditRows("ORGANIZATION_SETTING", settingId);
        assertThat(audit).singleElement().satisfies(row -> {
            assertThat(row).containsEntry("action", "ORGANIZATION_SETTINGS_UPDATED");
            assertThat(row).containsEntry("actor_role", "ORG_ADMIN");
            assertThat(((Number) row.get("organization_id")).longValue()).isEqualTo(organizationId);
            JsonNode before = api.jsonOf(row.get("before_state"));
            JsonNode after = api.jsonOf(row.get("after_state"));
            assertThat(after.propertyNames()).containsExactlyInAnyOrder("noShowRefundPolicy", "noShowRefundPercent");
            assertThat(before.get("noShowRefundPolicy").asString()).isEqualTo("FULL_REFUND");
            assertThat(before.get("noShowRefundPercent").isNull()).isTrue();
            assertThat(after.get("noShowRefundPercent").asString()).isEqualTo("50.00");
        });

        OrganizationSettings published = settingsApi.settingsOf(organizationId);
        assertThat(published.noShowRefundPolicy()).isEqualTo(NoShowRefundPolicy.PARTIAL_REFUND);
        assertThat(published.noShowRefundPercent()).isEqualByComparingTo("50.00");
        assertThat(published.checkoutReservationMinutes()).isEqualTo(15);
    }

    @Test
    void unchangedValuesKeepTheVersionAndWriteNoAudit() throws Exception {
        MvcResult result = api.call(HttpMethod.PUT, SETTINGS, adminToken, body("FULL_REFUND", null, 0));

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(api.body(result).get("version").asLong()).isZero();
        Long settingId = jdbc.queryForObject(
                "SELECT id FROM organization_setting WHERE organization_id = ?", Long.class, organizationId);
        assertThat(api.auditRows("ORGANIZATION_SETTING", settingId)).isEmpty();
    }

    @Test
    void percentIsRequiredForAndOnlyForPartialRefund() throws Exception {
        MvcResult missing = api.call(HttpMethod.PUT, SETTINGS, adminToken, body("PARTIAL_REFUND", null, 0));
        assertThat(missing.getResponse().getStatus()).isEqualTo(400);
        assertThat(api.body(missing).at("/errors/0/field").asString()).isEqualTo("noShowRefundPercent");
        assertThat(api.body(missing).at("/errors/0/message").asString()).isEqualTo("is required for a partial refund");

        MvcResult notAllowed = api.call(HttpMethod.PUT, SETTINGS, adminToken, body("NO_REFUND", "10", 0));
        assertThat(notAllowed.getResponse().getStatus()).isEqualTo(400);
        assertThat(api.body(notAllowed).at("/errors/0/field").asString()).isEqualTo("noShowRefundPercent");
    }

    @Test
    void staleVersionIsAConflict() throws Exception {
        api.call(HttpMethod.PUT, SETTINGS, adminToken, body("NO_REFUND", null, 0));

        MvcResult stale = api.call(HttpMethod.PUT, SETTINGS, adminToken, body("FULL_REFUND", null, 0));

        assertThat(stale.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(stale).get("code").asString()).isEqualTo("SHARED_CONFLICT");
        assertThat(settingsApi.settingsOf(organizationId).noShowRefundPolicy()).isEqualTo(NoShowRefundPolicy.NO_REFUND);
    }

    @Test
    void branchManagerMayReadButNotUpdateAndBranchStaffMayNotRead() throws Exception {
        String managerToken = api.accessTokenOf(api.staff("BRANCH_MANAGER", organizationId));
        String staffToken = api.accessTokenOf(api.staff("BRANCH_STAFF", organizationId));

        assertThat(api.call(HttpMethod.GET, SETTINGS, managerToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        assertThat(api.call(HttpMethod.PUT, SETTINGS, managerToken, body("NO_REFUND", null, 0))
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
        assertThat(api.call(HttpMethod.GET, SETTINGS, staffToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
    }

    @Test
    void eachOrganizationSeesOnlyItsOwnSettings() throws Exception {
        api.call(HttpMethod.PUT, SETTINGS, adminToken, body("NO_REFUND", null, 0));

        assertThat(settingsApi
                        .settingsOf(TestOrganizations.TEST_ORGANIZATION_ID)
                        .noShowRefundPolicy())
                .isEqualTo(NoShowRefundPolicy.FULL_REFUND);
        assertThat(settingsApi.settingsOf(organizationId).noShowRefundPolicy()).isEqualTo(NoShowRefundPolicy.NO_REFUND);
    }
}
