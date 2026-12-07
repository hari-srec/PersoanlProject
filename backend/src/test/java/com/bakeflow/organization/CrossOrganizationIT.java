package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.bakeflow.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * NFR-34 / ADR-049: two organizations; every endpoint with a {@code {branchId}}, {@code {staffId}} or
 * {@code {sessionId}} path variable (discovered at run time, so later modules are covered) is called by each
 * organization's ORG_ADMIN with the <b>other</b> organization's IDs: always {@code 404}, never data. The own-organization
 * endpoints return only the caller's own organization.
 */
@IntegrationTest
class CrossOrganizationIT extends StaffItSupport {

    private static final Set<String> ID_VARIABLES = Set.of("{branchId}", "{staffId}", "{sessionId}");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping handlerMapping;

    OrganizationApi api;
    BranchWorld first;
    BranchWorld second;

    record Endpoint(HttpMethod method, String pattern) {}

    @BeforeEach
    void setUp() {
        api = newApi();
        first = newWorld(api, "First Bakery");
        second = newWorld(api, "Second Bakery");
    }

    private List<Endpoint> idEndpoints() {
        List<Endpoint> endpoints = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry :
                handlerMapping.getHandlerMethods().entrySet()) {
            for (String pattern : entry.getKey().getPatternValues()) {
                if (!pattern.startsWith("/api/v1/")
                        || pattern.startsWith("/api/v1/platform/")
                        || ID_VARIABLES.stream().noneMatch(pattern::contains)) {
                    continue;
                }
                Set<RequestMethod> methods =
                        entry.getKey().getMethodsCondition().getMethods();
                for (RequestMethod method : methods.isEmpty() ? Set.of(RequestMethod.GET) : methods) {
                    endpoints.add(new Endpoint(HttpMethod.valueOf(method.name()), pattern));
                }
            }
        }
        return endpoints;
    }

    @Test
    void discoversThe32StaffAndBranchEndpoints() {
        assertThat(idEndpoints())
                .extracting(e -> e.method() + " " + e.pattern())
                .contains(
                        "GET /api/v1/staff/{staffId}",
                        "POST /api/v1/staff/{staffId}/password-reset",
                        "POST /api/v1/staff/{staffId}/sessions/{sessionId}/revoke",
                        "GET /api/v1/branches/{branchId}/staff",
                        "PUT /api/v1/branches/{branchId}/opening-hours");
    }

    @Test
    void eachOrganizationGets404ForTheOtherOrganizationsIds() throws Exception {
        expectNotFound(first, second);
        expectNotFound(second, first);
    }

    @Test
    void ownOrganizationEndpointsReturnOnlyTheCallersOrganization() throws Exception {
        String token = api.accessTokenOf(first.admin);
        assertThat(api.body(api.call(HttpMethod.GET, "/api/v1/organization", token, null))
                        .get("id")
                        .asLong())
                .isEqualTo(first.organizationId);
        assertThat(api.body(api.call(HttpMethod.GET, "/api/v1/branches?active=all", token, null))
                        .valueStream()
                        .map(n -> n.get("id").asLong()))
                .containsExactlyInAnyOrder(first.ann.getId(), first.tng.getId(), first.vel.getId());
        assertThat(api.body(api.call(HttpMethod.GET, "/api/v1/staff?size=100", token, null))
                        .get("content")
                        .valueStream()
                        .map(n -> n.get("id").asLong()))
                .doesNotContain(second.admin.getId(), second.tngStaff.getId());
    }

    /**
     * One body that satisfies every request record of these endpoints (unknown properties are ignored), so the
     * answer depends only on the IDs: a malformed body would get 400 before the service looks the ID up.
     */
    private String validBody(BranchWorld caller) throws Exception {
        List<Map<String, Object>> week = new ArrayList<>();
        for (int day = 1; day <= 7; day++) {
            week.add(Map.of("dayOfWeek", day, "closed", false, "opensAt", "07:00", "closesAt", "21:00"));
        }
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("version", 0);
        body.put("fullName", "Someone Else");
        body.put("roleCode", "BRANCH_MANAGER");
        body.put("branchIds", List.of(caller.tng.getId()));
        body.put("name", "Some Branch");
        body.put("address", Map.of("line1", "1 Road", "city", "Chennai", "pincode", "600001"));
        body.put("phone", "+914400000009");
        body.put("hasPickup", true);
        body.put("hasDelivery", false);
        body.put("openingHours", week);
        body.put("text", "probe");
        return json.writeValueAsString(body);
    }

    private void expectNotFound(BranchWorld caller, BranchWorld target) throws Exception {
        String token = api.accessTokenOf(caller.admin);
        api.login(target.tngStaff); // gives the target organization's staff member a session
        long sessionId = jdbc.queryForObject(
                "SELECT MAX(id) FROM staff_session WHERE staff_user_id = ?", Long.class, target.tngStaff.getId());
        for (Endpoint endpoint : idEndpoints()) {
            String path = endpoint.pattern()
                    .replace("{branchId}", String.valueOf(target.tng.getId()))
                    .replace("{staffId}", String.valueOf(target.tngStaff.getId()))
                    .replace("{sessionId}", String.valueOf(sessionId))
                    .replaceAll("\\{[^}]+}", "1");
            var builder = request(endpoint.method(), path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            if (endpoint.method() != HttpMethod.GET) {
                builder.contentType(MediaType.APPLICATION_JSON).content(validBody(caller));
            }
            MvcResult result = mvc.perform(builder).andReturn();
            String content = result.getResponse().getContentAsString();
            String description = endpoint.method() + " " + path + " → " + content;
            assertThat(result.getResponse().getStatus()).as(description).isEqualTo(404);
            assertThat(content).as(description).doesNotContain(target.tngStaff.getUsername(), "T. Nagar");
        }
        Integer revoked = jdbc.queryForObject(
                "SELECT COUNT(*) FROM staff_session WHERE staff_user_id = ? AND revoked_at IS NOT NULL",
                Integer.class,
                target.tngStaff.getId());
        assertThat(revoked).as("nothing changed in the other organization").isZero();
    }
}
