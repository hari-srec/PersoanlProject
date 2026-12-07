package com.bakeflow.organization;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.bakeflow.auth.AuthApi;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls organization endpoints through MockMvc (full security chain) and reads audit rows, for integration tests. */
public final class OrganizationApi {

    public static final String PASSWORD = "warm rusk tray at noon";

    private final MockMvc mvc;
    private final JsonMapper json;
    private final AuthApi auth;
    private final StaffUserRepository staffUsers;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;

    public OrganizationApi(
            MockMvc mvc,
            JsonMapper json,
            StaffUserRepository staffUsers,
            RoleRepository roles,
            PasswordEncoder encoder,
            JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.json = json;
        this.auth = new AuthApi(mvc, json);
        this.staffUsers = staffUsers;
        this.roles = roles;
        this.encoder = encoder;
        this.jdbc = jdbc;
    }

    public AuthApi auth() {
        return auth;
    }

    /** A staff member with password {@link #PASSWORD} ({@code organizationId} null for SUPER_ADMIN). */
    public StaffUser staff(String roleCode, @Nullable Long organizationId) {
        return AuthApi.createStaff(
                staffUsers,
                roles,
                encoder,
                roleCode,
                roleCode.toLowerCase().replace('_', '-'),
                PASSWORD,
                false,
                organizationId);
    }

    /** Logs in and returns the full login result (access token in the body, refresh token in the cookie). */
    public MvcResult login(StaffUser staff) throws Exception {
        return auth.login(staff.getUsername(), PASSWORD);
    }

    public String accessTokenOf(StaffUser staff) throws Exception {
        return accessTokenOf(staff, PASSWORD);
    }

    public String accessTokenOf(StaffUser staff, String password) throws Exception {
        MvcResult result = auth.login(staff.getUsername(), password);
        if (result.getResponse().getStatus() != 200) {
            throw new IllegalStateException(
                    "login failed: " + result.getResponse().getContentAsString());
        }
        return auth.accessToken(result);
    }

    public MvcResult call(HttpMethod method, String path, String accessToken, @Nullable Object body) throws Exception {
        var builder = request(method, path).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON)
                    .content(body instanceof String s ? s : json.writeValueAsString(body));
        }
        return mvc.perform(builder).andReturn();
    }

    public JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    /** A valid organization request body with a random GSTIN. */
    public static Map<String, Object> organizationBody(String displayName, String gstin) {
        return Map.of(
                "legalName",
                displayName + " Private Limited",
                "displayName",
                displayName,
                "gstin",
                gstin,
                "address",
                Map.of("line1", "12, 2nd Avenue", "city", "Chennai", "pincode", "600040"),
                "phone",
                "+914423456789",
                "email",
                "accounts@" + displayName.toLowerCase().replaceAll("[^a-z]", "") + ".test");
    }

    /** Audit rows of an entity, newest first: action, actor (created_by), actor_role, before/after JSON. */
    public List<Map<String, Object>> auditRows(String entityType, Object entityId) {
        return jdbc.queryForList(
                "SELECT action, organization_id, created_by, actor_role, summary, CAST(before_state AS CHAR) AS before_state,"
                        + " CAST(after_state AS CHAR) AS after_state FROM audit_log WHERE entity_type = ? AND entity_id = ?"
                        + " ORDER BY id DESC",
                entityType,
                String.valueOf(entityId));
    }

    public JsonNode jsonOf(@Nullable Object column) {
        return json.readTree(column == null ? "null" : column.toString());
    }
}
