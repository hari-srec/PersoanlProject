package com.bakeflow.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.bakeflow.auth.domain.Role;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.shared.web.CorrelationId;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls the staff auth API through MockMvc (full security chain) for integration tests. */
public final class AuthApi {

    public static final String ORIGIN = "http://localhost:5173";
    public static final String COOKIE = "bakeflow_staff_refresh";
    public static final String BASE = "/api/v1/auth/staff";

    private final MockMvc mvc;
    private final JsonMapper json;

    public AuthApi(MockMvc mvc, JsonMapper json) {
        this.mvc = mvc;
        this.json = json;
    }

    public static StaffUser createStaff(
            StaffUserRepository staffUsers,
            RoleRepository roles,
            PasswordEncoder encoder,
            String roleCode,
            String usernamePrefix,
            String password,
            boolean passwordChangeRequired) {
        Long organizationId = "SUPER_ADMIN".equals(roleCode) ? null : 1L;
        return createStaff(
                staffUsers, roles, encoder, roleCode, usernamePrefix, password, passwordChangeRequired, organizationId);
    }

    /** As above, in the given organization ({@code null} for SUPER_ADMIN). */
    public static StaffUser createStaff(
            StaffUserRepository staffUsers,
            RoleRepository roles,
            PasswordEncoder encoder,
            String roleCode,
            String usernamePrefix,
            String password,
            boolean passwordChangeRequired,
            @Nullable Long organizationId) {
        Role role = roles.findByCode(roleCode).orElseThrow();
        return staffUsers.save(StaffUser.create(
                organizationId,
                role,
                TestStaff.uniqueUsername(usernamePrefix),
                "Test " + usernamePrefix,
                null,
                encoder.encode(password),
                TestStaff.now(),
                passwordChangeRequired));
    }

    public MvcResult login(String username, String password) throws Exception {
        return login(username, password, ORIGIN, newCorrelationId());
    }

    public MvcResult login(String username, String password, @Nullable String origin, String correlationId)
            throws Exception {
        var request = post(BASE + "/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header(CorrelationId.HEADER, correlationId)
                .content(json.writeValueAsString(Map.of("username", username, "password", password)));
        if (origin != null) {
            request.header(HttpHeaders.ORIGIN, origin);
        }
        return mvc.perform(request).andReturn();
    }

    public MvcResult refresh(@Nullable String refreshToken) throws Exception {
        var request = post(BASE + "/refresh").header(HttpHeaders.ORIGIN, ORIGIN);
        if (refreshToken != null) {
            request.cookie(new Cookie(COOKIE, refreshToken));
        }
        return mvc.perform(request).andReturn();
    }

    public MvcResult logout(@Nullable String refreshToken, String correlationId) throws Exception {
        var request =
                post(BASE + "/logout").header(HttpHeaders.ORIGIN, ORIGIN).header(CorrelationId.HEADER, correlationId);
        if (refreshToken != null) {
            request.cookie(new Cookie(COOKIE, refreshToken));
        }
        return mvc.perform(request).andReturn();
    }

    public MvcResult me(String accessToken) throws Exception {
        return mvc.perform(get(BASE + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andReturn();
    }

    public MvcResult changePassword(String accessToken, String current, String next, String correlationId)
            throws Exception {
        return mvc.perform(post(BASE + "/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(CorrelationId.HEADER, correlationId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("currentPassword", current, "newPassword", next))))
                .andReturn();
    }

    public JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    public String accessToken(MvcResult result) throws Exception {
        return body(result).get("accessToken").asString();
    }

    public static @Nullable String refreshCookie(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie(COOKIE);
        return cookie == null ? null : cookie.getValue();
    }

    public static String setCookieHeader(MvcResult result) {
        return String.join(" | ", result.getResponse().getHeaders(HttpHeaders.SET_COOKIE));
    }

    public static String newCorrelationId() {
        return "it-" + UUID.randomUUID();
    }
}
