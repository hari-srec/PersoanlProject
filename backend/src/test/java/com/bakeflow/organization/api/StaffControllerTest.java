package com.bakeflow.organization.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bakeflow.auth.infrastructure.security.AccessTokenIssuer;
import com.bakeflow.organization.api.dto.StaffResponse;
import com.bakeflow.organization.api.dto.StaffRoleResponse;
import com.bakeflow.organization.api.dto.TemporaryPasswordResponse;
import com.bakeflow.organization.application.StaffManagementService;
import com.bakeflow.shared.web.PageResponse;
import com.bakeflow.support.WebLayerTestConfig;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Staff endpoints: permission per endpoint (before the body is read), validation, no-store on temporary passwords. */
@WebMvcTest(controllers = StaffController.class)
@Import(WebLayerTestConfig.class)
class StaffControllerTest {

    static final StaffResponse STAFF = new StaffResponse(
            21,
            1L,
            "priya.an",
            "Priya Kumar",
            null,
            new StaffRoleResponse("BRANCH_STAFF", "Branch staff", "BRANCH"),
            List.of(),
            false,
            true,
            false,
            null,
            true,
            Instant.parse("2026-12-11T05:00:00Z"),
            null,
            0,
            true,
            0,
            Instant.parse("2026-12-08T05:00:00Z"),
            Instant.parse("2026-12-08T05:00:00Z"));
    static final TemporaryPasswordResponse ISSUED =
            new TemporaryPasswordResponse(STAFF, "cardamom-rusk-tray-dawn-42", Instant.parse("2026-12-11T05:00:00Z"));
    static final String CREATE =
            "{\"username\": \"priya.an\", \"fullName\": \"Priya Kumar\", \"roleCode\": \"BRANCH_STAFF\", \"branchIds\": [1]}";

    @Autowired
    MockMvc mvc;

    @Autowired
    AccessTokenIssuer issuer;

    @MockitoBean
    StaffManagementService staff;

    private String token(String role) {
        return issuer.issue(40, "SUPER_ADMIN".equals(role) ? null : 1L, role, 900, false)
                .token();
    }

    static Stream<Arguments> endpoints() {
        List<String> managers = List.of("SUPER_ADMIN", "ORG_ADMIN", "BRANCH_MANAGER");
        return Stream.of(
                        Arguments.of("GET", "/api/v1/staff", null, 200),
                        Arguments.of("POST", "/api/v1/staff", CREATE, 201),
                        Arguments.of("GET", "/api/v1/staff/21", null, 200),
                        Arguments.of("PUT", "/api/v1/staff/21", "{\"fullName\": \"P\", \"version\": 0}", 200),
                        Arguments.of(
                                "PUT",
                                "/api/v1/staff/21/role",
                                "{\"roleCode\": \"BRANCH_STAFF\", \"version\": 0}",
                                200),
                        Arguments.of("PUT", "/api/v1/staff/21/branches", "{\"branchIds\": [1], \"version\": 0}", 200),
                        Arguments.of("POST", "/api/v1/staff/21/deactivate", "{\"version\": 0}", 200),
                        Arguments.of("POST", "/api/v1/staff/21/reactivate", "{\"version\": 0}", 200),
                        Arguments.of("POST", "/api/v1/staff/21/unlock", null, 200),
                        Arguments.of("POST", "/api/v1/staff/21/password-reset", null, 200),
                        Arguments.of("GET", "/api/v1/staff/21/sessions", null, 200),
                        Arguments.of("POST", "/api/v1/staff/21/sessions/345/revoke", null, 204),
                        Arguments.of("POST", "/api/v1/staff/21/sessions/revoke-all", null, 204))
                .map(a -> Arguments.of(a.get()[0], a.get()[1], a.get()[2], managers, a.get()[3]));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpoints")
    void managersMayCallAndBranchStaffMayNot(
            String method, String path, @Nullable String body, List<String> allowed, int success) throws Exception {
        when(staff.list(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), new PageResponse.PageMetadata(0, 20, 0, 0)));
        when(staff.create(any(), any())).thenReturn(ISSUED);
        when(staff.get(any(), anyLong())).thenReturn(STAFF);
        when(staff.updateProfile(any(), anyLong(), any())).thenReturn(STAFF);
        when(staff.changeRole(any(), anyLong(), any())).thenReturn(STAFF);
        when(staff.changeBranches(any(), anyLong(), any())).thenReturn(STAFF);
        when(staff.deactivate(any(), anyLong(), any())).thenReturn(STAFF);
        when(staff.reactivate(any(), anyLong(), any())).thenReturn(STAFF);
        when(staff.unlock(any(), anyLong())).thenReturn(STAFF);
        when(staff.resetPassword(any(), anyLong())).thenReturn(ISSUED);
        when(staff.sessions(any(), anyLong())).thenReturn(List.of());
        for (String role : List.of("SUPER_ADMIN", "ORG_ADMIN", "BRANCH_MANAGER", "BRANCH_STAFF")) {
            MockHttpServletRequestBuilder request = switch (method) {
                case "GET" -> get(path);
                case "POST" -> post(path);
                default -> put(path);
            };
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token(role));
            if (body != null) {
                request.contentType(MediaType.APPLICATION_JSON).content(body);
            }
            int actual = mvc.perform(request).andReturn().getResponse().getStatus();
            assertThat(actual).as(role + " " + method + " " + path).isEqualTo(allowed.contains(role) ? success : 403);
        }
    }

    @Test
    void temporaryPasswordResponsesAreNotCached() throws Exception {
        when(staff.create(any(), any())).thenReturn(ISSUED);
        when(staff.resetPassword(any(), anyLong())).thenReturn(ISSUED);

        mvc.perform(post("/api/v1/staff")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/v1/staff/21"))
                .andExpect(jsonPath("$.temporaryPassword").value("cardamom-rusk-tray-dawn-42"));
        mvc.perform(post("/api/v1/staff/21/password-reset")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN")))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
        assertThat(ISSUED.toString()).doesNotContain("cardamom");
    }

    @Test
    void invalidBodiesAre400ForManagersAnd403WithoutFieldErrorsForBranchStaff() throws Exception {
        String invalid = "{\"username\": \"-x\", \"fullName\": \"\", \"roleCode\": \"OWNER\"}";
        mvc.perform(post("/api/v1/staff")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ORG_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field")
                        .value(org.hamcrest.Matchers.containsInAnyOrder("username", "fullName", "roleCode")));
        mvc.perform(post("/api/v1/staff")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("BRANCH_STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors").isEmpty());
        verifyNoInteractions(staff);
    }
}
