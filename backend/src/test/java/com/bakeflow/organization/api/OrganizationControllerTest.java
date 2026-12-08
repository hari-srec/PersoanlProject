package com.bakeflow.organization.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.auth.infrastructure.security.AccessTokenIssuer;
import com.bakeflow.organization.NoShowRefundPolicy;
import com.bakeflow.organization.api.dto.AddressResponse;
import com.bakeflow.organization.api.dto.OrganizationResponse;
import com.bakeflow.organization.api.dto.OrganizationSettingsResponse;
import com.bakeflow.organization.application.BranchService;
import com.bakeflow.organization.application.OrganizationService;
import com.bakeflow.organization.application.OrganizationSettingsService;
import com.bakeflow.shared.web.PageResponse;
import com.bakeflow.support.WebLayerTestConfig;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Web layer of the organization endpoints with the real security configuration (plan §6.2). */
@WebMvcTest(controllers = {PlatformOrganizationController.class, OrganizationController.class})
@Import(WebLayerTestConfig.class)
class OrganizationControllerTest {

    static final OrganizationResponse ORGANIZATION = new OrganizationResponse(
            7L,
            "Chennai Delights Foods Private Limited",
            "Chennai Delights Bakery",
            "33AABCC1234D1ZI",
            "33",
            "Tamil Nadu",
            new AddressResponse("12, 2nd Avenue", null, "Chennai", "600040"),
            "+914423456789",
            "accounts@chennaidelights.in",
            true,
            3,
            Instant.parse("2026-12-08T04:30:00Z"),
            Instant.parse("2026-12-08T05:10:00Z"));

    static final OrganizationSettingsResponse SETTINGS = new OrganizationSettingsResponse(
            5,
            new BigDecimal("500.00"),
            15,
            120,
            4,
            NoShowRefundPolicy.FULL_REFUND,
            null,
            0,
            Instant.parse("2026-12-08T04:30:00Z"));

    static final String ORGANIZATION_BODY = """
            {"legalName": "Chennai Delights Foods Private Limited", "displayName": "Chennai Delights Bakery",
             "gstin": "33AABCC1234D1ZI",
             "address": {"line1": "12, 2nd Avenue", "line2": null, "city": "Chennai", "pincode": "600040"},
             "phone": "+914423456789", "email": "accounts@chennaidelights.in"%s}""";

    static final String SETTINGS_BODY = """
            {"adjustmentApprovalQtyThreshold": 5, "adjustmentApprovalValueThreshold": "500.00",
             "checkoutReservationMinutes": 15, "onlineSaleCutoffMinutes": 120, "nearExpiryHours": 4,
             "noShowRefundPolicy": "PARTIAL_REFUND", "noShowRefundPercent": "50.00", "version": 0}""";

    @Autowired
    MockMvc mvc;

    @Autowired
    AccessTokenIssuer issuer;

    @MockitoBean
    OrganizationService organizations;

    @MockitoBean
    OrganizationSettingsService settings;

    @MockitoBean
    BranchService branches;

    private String token(String role) {
        Long organizationId = "SUPER_ADMIN".equals(role) ? null : 1L;
        return issuer.issue(40, organizationId, role, 900, false).token();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static Stream<Arguments> endpoints() {
        String create = ORGANIZATION_BODY.formatted("");
        String update = ORGANIZATION_BODY.formatted(", \"version\": 3");
        String base = "/api/v1/platform/organizations";
        return Stream.of(
                Arguments.of("GET", base, null, List.of("SUPER_ADMIN"), 200),
                Arguments.of("POST", base, create, List.of("SUPER_ADMIN"), 201),
                Arguments.of("GET", base + "/7", null, List.of("SUPER_ADMIN"), 200),
                Arguments.of("PUT", base + "/7", update, List.of("SUPER_ADMIN"), 200),
                Arguments.of("POST", base + "/7/deactivate", "{\"version\": 3}", List.of("SUPER_ADMIN"), 200),
                Arguments.of("POST", base + "/7/reactivate", "{\"version\": 3}", List.of("SUPER_ADMIN"), 200),
                Arguments.of(
                        "GET",
                        "/api/v1/organization",
                        null,
                        List.of("ORG_ADMIN", "BRANCH_MANAGER", "BRANCH_STAFF"),
                        200),
                Arguments.of("PUT", "/api/v1/organization", update, List.of("ORG_ADMIN"), 200),
                Arguments.of("GET", "/api/v1/organization/settings", null, List.of("ORG_ADMIN", "BRANCH_MANAGER"), 200),
                Arguments.of("PUT", "/api/v1/organization/settings", SETTINGS_BODY, List.of("ORG_ADMIN"), 200));
    }

    @ParameterizedTest(name = "{0} {1} allowed for {3}")
    @MethodSource("endpoints")
    void eachEndpointIsAllowedExactlyForTheMatrixRoles(
            String method, String path, @Nullable String body, List<String> allowed, int successStatus)
            throws Exception {
        stubServices();
        for (String role : List.of("SUPER_ADMIN", "ORG_ADMIN", "BRANCH_MANAGER", "BRANCH_STAFF")) {
            int expected = allowed.contains(role) ? successStatus : 403;
            int actual = mvc.perform(
                            request(method, path, body).header(HttpHeaders.AUTHORIZATION, "Bearer " + token(role)))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            assertThat(actual).as(role + " " + method + " " + path).isEqualTo(expected);
        }
    }

    @Test
    void forbiddenCallsNeverReachTheServiceAndUseSharedForbidden() throws Exception {
        mvc.perform(json(post("/api/v1/platform/organizations"), ORGANIZATION_BODY.formatted(""))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHARED_FORBIDDEN"));
        mvc.perform(json(put("/api/v1/organization/settings"), SETTINGS_BODY)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("BRANCH_MANAGER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(organizations, settings);
    }

    /** TD-21: the permission is checked before the body is read, so no field errors leak to unauthorised callers. */
    @Test
    void callerWithoutPermissionSendingAnInvalidBodyGets403WithoutFieldErrors() throws Exception {
        String invalid = "{\"legalName\": \"\"}";

        mvc.perform(json(put("/api/v1/organization"), invalid)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("BRANCH_STAFF")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHARED_FORBIDDEN"))
                .andExpect(jsonPath("$.errors").isEmpty());
        mvc.perform(json(post("/api/v1/platform/organizations"), invalid)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors").isEmpty());
        mvc.perform(json(put("/api/v1/organization"), invalid)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isNotEmpty());
        verifyNoInteractions(organizations, settings);
    }

    @Test
    void anonymousCallsGet401() throws Exception {
        mvc.perform(get("/api/v1/organization"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SHARED_UNAUTHORIZED"));
    }

    @Test
    void createReturnsLocationAndBody() throws Exception {
        when(organizations.create(any())).thenReturn(ORGANIZATION);

        mvc.perform(json(post("/api/v1/platform/organizations"), ORGANIZATION_BODY.formatted(""))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("SUPER_ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/v1/platform/organizations/7"))
                .andExpect(jsonPath("$.gstin").value("33AABCC1234D1ZI"))
                .andExpect(jsonPath("$.address.line2").isEmpty())
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.createdAt").value("2026-12-08T04:30:00Z"));
    }

    @Test
    void createValidatesEveryField() throws Exception {
        String invalid = """
                {"legalName": " ", "displayName": "", "gstin": "",
                 "address": {"line1": "", "city": "", "pincode": "060004"},
                 "phone": "044 2345 6789", "email": "not-an-email"}""";

        mvc.perform(json(post("/api/v1/platform/organizations"), invalid)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("SUPER_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SHARED_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field")
                        .value(org.hamcrest.Matchers.containsInAnyOrder(
                                "legalName",
                                "displayName",
                                "gstin",
                                "address.line1",
                                "address.city",
                                "address.pincode",
                                "phone",
                                "email")));
        verifyNoInteractions(organizations);
    }

    @Test
    void updatesRequireAVersion() throws Exception {
        mvc.perform(json(put("/api/v1/organization"), ORGANIZATION_BODY.formatted(""))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("version"));
        mvc.perform(json(post("/api/v1/platform/organizations/7/deactivate"), "{}")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("SUPER_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("version"));
    }

    @Test
    void settingsRangesAreValidated() throws Exception {
        String invalid = """
                {"adjustmentApprovalQtyThreshold": 10001, "adjustmentApprovalValueThreshold": "1000000.01",
                 "checkoutReservationMinutes": 4, "onlineSaleCutoffMinutes": 1441, "nearExpiryHours": 0,
                 "noShowRefundPolicy": "PARTIAL_REFUND", "noShowRefundPercent": "0", "version": 0}""";

        mvc.perform(json(put("/api/v1/organization/settings"), invalid)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field")
                        .value(org.hamcrest.Matchers.containsInAnyOrder(
                                "adjustmentApprovalQtyThreshold",
                                "adjustmentApprovalValueThreshold",
                                "checkoutReservationMinutes",
                                "onlineSaleCutoffMinutes",
                                "nearExpiryHours",
                                "noShowRefundPercent")));
        verifyNoInteractions(settings);
    }

    @Test
    void unknownRefundPolicyIsRejected() throws Exception {
        mvc.perform(json(
                                put("/api/v1/organization/settings"),
                                SETTINGS_BODY.replace("PARTIAL_REFUND", "partial_refund"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(settings);
    }

    @Test
    void settingsAreWrittenWithDecimalStrings() throws Exception {
        when(settings.getOwn(any())).thenReturn(SETTINGS);

        mvc.perform(get("/api/v1/organization/settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.adjustmentApprovalValueThreshold").value("500.00"))
                .andExpect(jsonPath("$.noShowRefundPercent").isEmpty());
    }

    @Test
    void ownOrganizationComesFromTheToken() throws Exception {
        when(organizations.getOwn(any())).thenReturn(ORGANIZATION);

        mvc.perform(get("/api/v1/organization").header(HttpHeaders.AUTHORIZATION, "Bearer " + token("BRANCH_STAFF")))
                .andExpect(status().isOk());

        ArgumentCaptor<AuthenticatedStaff> caller = ArgumentCaptor.forClass(AuthenticatedStaff.class);
        verify(organizations).getOwn(caller.capture());
        assertThat(caller.getValue().organizationId()).isEqualTo(1L);
        assertThat(caller.getValue().roleCode()).isEqualTo("BRANCH_STAFF");
    }

    @Test
    void listUsesPagingDefaultsAndCapsTheSize() throws Exception {
        when(organizations.list(any(), any()))
                .thenReturn(new PageResponse<>(List.of(ORGANIZATION), new PageResponse.PageMetadata(0, 20, 1, 1)));

        mvc.perform(get("/api/v1/platform/organizations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        mvc.perform(get("/api/v1/platform/organizations?active=false&size=500&sort=legalName,desc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("SUPER_ADMIN")))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(organizations).list(isNull(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by("displayName"));
        verify(organizations).list(eq(false), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "legalName"));
    }

    private void stubServices() {
        when(organizations.list(any(), any()))
                .thenReturn(new PageResponse<>(List.of(), new PageResponse.PageMetadata(0, 20, 0, 0)));
        when(organizations.create(any())).thenReturn(ORGANIZATION);
        when(organizations.get(anyLong())).thenReturn(ORGANIZATION);
        when(organizations.update(anyLong(), any())).thenReturn(ORGANIZATION);
        when(organizations.deactivate(anyLong(), anyLong())).thenReturn(ORGANIZATION);
        when(organizations.reactivate(anyLong(), anyLong())).thenReturn(ORGANIZATION);
        when(organizations.getOwn(any())).thenReturn(ORGANIZATION);
        when(organizations.updateOwn(any(), any())).thenReturn(ORGANIZATION);
        when(settings.getOwn(any())).thenReturn(SETTINGS);
        when(settings.updateOwn(any(), any())).thenReturn(SETTINGS);
    }

    private static MockHttpServletRequestBuilder request(String method, String path, @Nullable String body) {
        MockHttpServletRequestBuilder builder = switch (method) {
            case "GET" -> get(path);
            case "POST" -> post(path);
            case "PUT" -> put(path);
            default -> throw new IllegalArgumentException(method);
        };
        return body == null ? builder : json(builder, body);
    }
}
