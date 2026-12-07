package com.bakeflow.organization.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bakeflow.auth.infrastructure.security.AccessTokenIssuer;
import com.bakeflow.organization.api.dto.AddressResponse;
import com.bakeflow.organization.api.dto.BranchResponse;
import com.bakeflow.organization.api.dto.OpeningHoursDto;
import com.bakeflow.organization.application.BranchAccessService;
import com.bakeflow.organization.application.BranchService;
import com.bakeflow.organization.application.StaffManagementService;
import com.bakeflow.organization.domain.OrganizationErrorCode;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ForbiddenException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.support.WebLayerTestConfig;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Branch endpoints with the real security configuration and the access-rule interceptor (TD-21): the order
 * authentication → permission → branch scope is enforced <b>before</b> the body is read, so a caller who may not
 * act never sees field errors; method security remains as a second layer.
 */
@WebMvcTest(controllers = BranchController.class)
@Import(WebLayerTestConfig.class)
class BranchControllerTest {

    static final String INVALID = "{\"name\": \"\", \"phone\": \"nope\"}";

    static final String VALID_UPDATE = """
            {"name": "Anna Nagar", "address": {"line1": "12, 2nd Avenue", "city": "Chennai", "pincode": "600040"},
             "phone": "+914426161234", "hasPickup": true, "hasDelivery": false, "version": 0}""";

    static final String VALID_CREATE = """
            {"code": "ANN", "name": "Anna Nagar",
             "address": {"line1": "12, 2nd Avenue", "city": "Chennai", "pincode": "600040"},
             "phone": "+914426161234"}""";

    static final BranchResponse BRANCH = new BranchResponse(
            1L,
            "ANN",
            "Anna Nagar",
            new AddressResponse("12, 2nd Avenue", null, "Chennai", "600040"),
            "+914426161234",
            true,
            false,
            true,
            IntStream.rangeClosed(1, 7)
                    .mapToObj(d -> new OpeningHoursDto(d, false, LocalTime.of(6, 30), LocalTime.of(22, 0)))
                    .toList(),
            0,
            Instant.parse("2026-12-08T04:35:00Z"),
            Instant.parse("2026-12-08T04:35:00Z"));

    @Autowired
    MockMvc mvc;

    @Autowired
    AccessTokenIssuer issuer;

    @MockitoBean
    BranchService branches;

    @MockitoBean
    StaffManagementService staff;

    /** Bean "branchAccess": the interceptor's BranchScopeGuard and method security's second layer. */
    @MockitoBean(name = "branchAccess")
    BranchAccessService branchAccess;

    @BeforeEach
    void allowBranchScopeByDefault() {
        when(branchAccess.canRead(anyLong())).thenReturn(true);
        when(branchAccess.canWrite(anyLong())).thenReturn(true);
    }

    private String token(String role) {
        return issuer.issue(40, "SUPER_ADMIN".equals(role) ? null : 1L, role, 900, false)
                .token();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String role, @Nullable String body)
            throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token(role));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request);
    }

    // ---------- TD-21: permission and branch scope before body validation ----------

    @Test
    void branchScopedWriteWithoutPermissionAndInvalidBodyIs403WithoutFieldErrors() throws Exception {
        send(put("/api/v1/branches/1"), "BRANCH_MANAGER", INVALID)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHARED_FORBIDDEN"))
                .andExpect(jsonPath("$.errors").isEmpty());
        verifyNoInteractions(branchAccess, branches); // permission fails before any branch look-up
    }

    @Test
    void anotherOrganizationsBranchWithInvalidBodyIs404WithoutFieldErrors() throws Exception {
        doThrow(new ResourceNotFoundException("Branch", 99L)).when(branchAccess).checkWrite(99L);

        send(put("/api/v1/branches/99"), "ORG_ADMIN", INVALID)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHARED_RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.errors").isEmpty());
        verifyNoInteractions(branches);
    }

    @Test
    void unassignedBranchWithInvalidBodyIs403WithoutFieldErrors() throws Exception {
        doThrow(new ForbiddenException(
                        OrganizationErrorCode.BRANCH_ACCESS_DENIED, "You are not assigned to this branch."))
                .when(branchAccess)
                .checkWrite(2L);

        send(put("/api/v1/branches/2/opening-hours"), "ORG_ADMIN", "{\"openingHours\": []}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_BRANCH_ACCESS_DENIED"))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void inactiveBranchWriteWithInvalidBodyIs409WithoutFieldErrors() throws Exception {
        doThrow(new BusinessRuleException(OrganizationErrorCode.BRANCH_INACTIVE, "inactive"))
                .when(branchAccess)
                .checkWrite(3L);

        send(post("/api/v1/branches/3/deactivate"), "ORG_ADMIN", "{}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORGANIZATION_BRANCH_INACTIVE"))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void permittedCallerWithInvalidBodyGets400() throws Exception {
        send(put("/api/v1/branches/1"), "ORG_ADMIN", INVALID)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SHARED_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors").isNotEmpty());
        verify(branchAccess).checkWrite(1L);
        verifyNoInteractions(branches);
    }

    @Test
    void nonBranchWriteWithoutPermissionAndInvalidBodyIs403AndPermittedCallerGets400() throws Exception {
        send(post("/api/v1/branches"), "BRANCH_MANAGER", INVALID)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors").isEmpty());
        send(post("/api/v1/branches"), "ORG_ADMIN", INVALID)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isNotEmpty());
        verifyNoInteractions(branches);
    }

    @Test
    void methodSecurityRemainsASecondLayer() throws Exception {
        // the interceptor's guard lets the call through, but method security's @branchAccess.canWrite says no
        when(branchAccess.canWrite(1L)).thenReturn(false);

        send(put("/api/v1/branches/1"), "ORG_ADMIN", VALID_UPDATE)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHARED_FORBIDDEN"));
        verify(branches, never()).update(any(), anyLong(), any());
    }

    @Test
    void anonymousCallerGets401() throws Exception {
        mvc.perform(put("/api/v1/branches/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INVALID))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(branchAccess);
    }

    @Test
    void nonNumericBranchIdIs404() throws Exception {
        send(get("/api/v1/branches/abc"), "ORG_ADMIN", null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail")
                        .value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("abc"))));
    }

    // ---------- read vs write check, reactivation ----------

    @Test
    void readsUseTheReadCheckWritesTheWriteCheckAndReactivationTheReadCheck() throws Exception {
        when(branches.get(any(), anyLong())).thenReturn(BRANCH);
        when(branches.update(any(), anyLong(), any())).thenReturn(BRANCH);
        when(branches.reactivate(any(), anyLong(), anyLong())).thenReturn(BRANCH);

        send(get("/api/v1/branches/5"), "BRANCH_STAFF", null).andExpect(status().isOk());
        send(put("/api/v1/branches/6"), "ORG_ADMIN", VALID_UPDATE).andExpect(status().isOk());
        send(post("/api/v1/branches/7/reactivate"), "ORG_ADMIN", "{\"version\": 1}")
                .andExpect(status().isOk());

        verify(branchAccess).checkRead(5L);
        verify(branchAccess).checkWrite(6L);
        verify(branchAccess).checkRead(7L);
        verify(branchAccess, never()).checkWrite(7L);
    }

    // ---------- permissions per endpoint ----------

    static Stream<Arguments> endpoints() {
        return Stream.of(
                Arguments.of(
                        "GET", "/api/v1/branches", null, List.of("ORG_ADMIN", "BRANCH_MANAGER", "BRANCH_STAFF"), 200),
                Arguments.of("POST", "/api/v1/branches", VALID_CREATE, List.of("ORG_ADMIN"), 201),
                Arguments.of(
                        "GET", "/api/v1/branches/1", null, List.of("ORG_ADMIN", "BRANCH_MANAGER", "BRANCH_STAFF"), 200),
                Arguments.of("PUT", "/api/v1/branches/1", VALID_UPDATE, List.of("ORG_ADMIN"), 200),
                Arguments.of("POST", "/api/v1/branches/1/deactivate", "{\"version\": 0}", List.of("ORG_ADMIN"), 200),
                Arguments.of("POST", "/api/v1/branches/1/reactivate", "{\"version\": 0}", List.of("ORG_ADMIN"), 200));
    }

    @ParameterizedTest(name = "{0} {1} allowed for {3}")
    @MethodSource("endpoints")
    void eachEndpointIsAllowedExactlyForTheMatrixRoles(
            String method, String path, @Nullable String body, List<String> allowed, int successStatus)
            throws Exception {
        when(branches.list(any(), any())).thenReturn(List.of());
        when(branches.create(any(), any())).thenReturn(BRANCH);
        when(branches.get(any(), anyLong())).thenReturn(BRANCH);
        when(branches.update(any(), anyLong(), any())).thenReturn(BRANCH);
        when(branches.deactivate(any(), anyLong(), anyLong())).thenReturn(BRANCH);
        when(branches.reactivate(any(), anyLong(), anyLong())).thenReturn(BRANCH);
        for (String role : List.of("SUPER_ADMIN", "ORG_ADMIN", "BRANCH_MANAGER", "BRANCH_STAFF")) {
            MockHttpServletRequestBuilder request = switch (method) {
                case "GET" -> get(path);
                case "POST" -> post(path);
                default -> put(path);
            };
            int actual = send(request, role, body).andReturn().getResponse().getStatus();
            assertThat(actual)
                    .as(role + " " + method + " " + path)
                    .isEqualTo(allowed.contains(role) ? successStatus : 403);
        }
    }

    // ---------- validation and representation ----------

    @Test
    void codeCannotBeChangedAndMustBeThreeCapitalLetters() throws Exception {
        send(
                        put("/api/v1/branches/1"),
                        "ORG_ADMIN",
                        VALID_UPDATE.replace("\"version\": 0", "\"version\": 0, \"code\": \"ANX\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("code"))
                .andExpect(jsonPath("$.errors[0].message").value("cannot be changed"));
        send(post("/api/v1/branches"), "ORG_ADMIN", VALID_CREATE.replace("\"ANN\"", "\"ann\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("code"))
                .andExpect(jsonPath("$.errors[0].message").value("must be exactly three capital letters"));
    }

    @Test
    void openingHoursNeedSevenEntries() throws Exception {
        send(put("/api/v1/branches/1/opening-hours"), "ORG_ADMIN", "{\"openingHours\": [], \"version\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("openingHours"));
    }

    @Test
    void createReturnsLocationAndTimesAsHoursAndMinutes() throws Exception {
        when(branches.create(any(), any())).thenReturn(BRANCH);

        send(post("/api/v1/branches"), "ORG_ADMIN", VALID_CREATE)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/v1/branches/1"))
                .andExpect(jsonPath("$.hasPickup").value(true))
                .andExpect(jsonPath("$.openingHours[0].dayOfWeek").value(1))
                .andExpect(jsonPath("$.openingHours[0].opensAt").value("06:30"))
                .andExpect(jsonPath("$.openingHours[0].closesAt").value("22:00"));
    }
}
