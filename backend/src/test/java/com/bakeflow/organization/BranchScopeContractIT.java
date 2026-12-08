package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.bakeflow.architecture.ArchitectureRules;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.auth.infrastructure.security.RolePermissionCache;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import com.bakeflow.shared.security.RequiresBranchPermission;
import com.bakeflow.shared.security.RequiresBranchWritePermission;
import com.bakeflow.support.IntegrationTest;
import java.lang.reflect.Method;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * BR-14 contract (branch-access-control.md §7): discovers <b>every</b> endpoint with a {@code branchId} path variable
 * at run time and calls it as T. Nagar staff with Anna Nagar's ID and with another organization's branch ID, and as
 * the ORG_ADMIN with another organization's branch ID. Each call is made with an empty, an invalid and a malformed
 * body (TD-21): the answer is always 403/404 without field errors and without branch data. Endpoints added by later
 * modules are covered automatically.
 */
@IntegrationTest
class BranchScopeContractIT {

    private static final List<String> BODIES =
            List.of("{}", "{\"name\": \"\", \"version\": -1, \"openingHours\": \"x\", \"text\": \"\"}", "{not json");

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping handlerMapping;

    @Autowired
    RolePermissionCache permissions;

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

    record Endpoint(HttpMethod method, String pattern, String permission) {}

    @BeforeEach
    void setUp() {
        api = new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
        world = BranchWorld.create(api, organizations, settings, branches, assignments, "Contract Bakery");
        other = BranchWorld.create(api, organizations, settings, branches, assignments, "Foreign Bakery");
    }

    private List<Endpoint> branchEndpoints() {
        List<Endpoint> endpoints = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry :
                handlerMapping.getHandlerMethods().entrySet()) {
            Method method = entry.getValue().getMethod();
            if (!ArchitectureRules.hasBranchIdPathVariable(method)) {
                continue;
            }
            RequiresBranchPermission read = method.getAnnotation(RequiresBranchPermission.class);
            RequiresBranchWritePermission write = method.getAnnotation(RequiresBranchWritePermission.class);
            String permission = read != null ? read.value() : write != null ? write.value() : "<missing annotation>";
            Set<RequestMethod> httpMethods =
                    entry.getKey().getMethodsCondition().getMethods();
            for (String pattern : entry.getKey().getPatternValues()) {
                for (RequestMethod httpMethod :
                        httpMethods.isEmpty() ? Set.of(RequestMethod.GET, RequestMethod.POST) : httpMethods) {
                    endpoints.add(new Endpoint(HttpMethod.valueOf(httpMethod.name()), pattern, permission));
                }
            }
        }
        return endpoints;
    }

    @Test
    void everyBranchEndpointIsFoundIncludingThe32And33Ones() {
        assertThat(branchEndpoints())
                .extracting(e -> e.method() + " " + e.pattern())
                .contains(
                        "GET /api/v1/branches/{branchId}",
                        "PUT /api/v1/branches/{branchId}",
                        "PUT /api/v1/branches/{branchId}/opening-hours",
                        "POST /api/v1/branches/{branchId}/deactivate",
                        "POST /api/v1/branches/{branchId}/reactivate",
                        "POST " + BranchProbeController.PATH,
                        "GET /api/v1/branches/{branchId}/catalog",
                        "PUT /api/v1/branches/{branchId}/catalog/variants/{variantId}");
    }

    @Test
    void tNagarStaffNeverReachAnnaNagarOrAnotherOrganization() throws Exception {
        for (StaffUser caller : List.of(world.tngManager, world.tngStaff)) {
            String role = staffUsers
                    .findByUsernameWithRole(caller.getUsername())
                    .orElseThrow()
                    .getRole()
                    .getCode();
            String token = api.accessTokenOf(caller);
            for (Endpoint endpoint : branchEndpoints()) {
                boolean permitted = hasPermission(role, endpoint);
                expectDenied(
                        endpoint,
                        token,
                        world.ann.getId(),
                        permitted ? 403 : 403,
                        permitted ? "ORGANIZATION_BRANCH_ACCESS_DENIED" : "SHARED_FORBIDDEN",
                        role);
                expectDenied(
                        endpoint,
                        token,
                        other.ann.getId(),
                        permitted ? 404 : 403,
                        permitted ? "SHARED_RESOURCE_NOT_FOUND" : "SHARED_FORBIDDEN",
                        role);
            }
        }
    }

    @Test
    void orgAdminGets404ForAnotherOrganizationsBranches() throws Exception {
        String token = api.accessTokenOf(world.admin);
        for (Endpoint endpoint : branchEndpoints()) {
            boolean permitted = hasPermission("ORG_ADMIN", endpoint);
            expectDenied(
                    endpoint,
                    token,
                    other.tng.getId(),
                    permitted ? 404 : 403,
                    permitted ? "SHARED_RESOURCE_NOT_FOUND" : "SHARED_FORBIDDEN",
                    "ORG_ADMIN");
        }
    }

    private boolean hasPermission(String role, Endpoint endpoint) {
        return permissions
                .permissionsOf(role)
                .map(p -> p.contains(endpoint.permission()))
                .orElse(false);
    }

    private void expectDenied(Endpoint endpoint, String token, long branchId, int status, String code, String role)
            throws Exception {
        String path = endpoint.pattern()
                .replace("{branchId}", String.valueOf(branchId))
                .replaceAll("\\{[^}]+}", "1");
        for (String body : BODIES) {
            var builder = request(endpoint.method(), path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            if (endpoint.method() != HttpMethod.GET) {
                builder.contentType(MediaType.APPLICATION_JSON).content(body);
            }
            MvcResult result = mvc.perform(builder).andReturn();
            String description = role + " " + endpoint.method() + " " + path + " body " + body;
            String content = result.getResponse().getContentAsString();
            assertThat(result.getResponse().getStatus())
                    .as(description + " → " + content)
                    .isEqualTo(status);
            JsonNode problem = json.readTree(content);
            assertThat(problem.get("code").asString()).as(description).isEqualTo(code);
            assertThat(problem.get("errors"))
                    .as(description + ": no field errors")
                    .isEmpty();
            assertThat(content)
                    .as(description + ": no branch data")
                    .doesNotContain("Anna Nagar", "T. Nagar", "openingHours");
            if (endpoint.method() == HttpMethod.GET) {
                break; // GET has no body
            }
        }
    }
}
