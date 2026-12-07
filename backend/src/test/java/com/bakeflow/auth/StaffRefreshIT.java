package com.bakeflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.bakeflow.audit.domain.AuditLogEntry;
import com.bakeflow.audit.infrastructure.persistence.AuditLogRepository;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.support.IntegrationTest;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

/** POST /api/v1/auth/staff/refresh: rotation, reuse detection, expiry and concurrency (ADR-037). */
@IntegrationTest
class StaffRefreshIT {

    private static final String PASSWORD = "tray of warm buns at six";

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
    AuditLogRepository auditLog;

    @Autowired
    JdbcTemplate jdbc;

    AuthApi api;

    @BeforeEach
    void setUp() {
        api = new AuthApi(mvc, json);
    }

    private StaffUser staff() {
        return AuthApi.createStaff(staffUsers, roles, encoder, "BRANCH_STAFF", "priya", PASSWORD, false);
    }

    private String loginCookie(StaffUser staff) throws Exception {
        return AuthApi.refreshCookie(api.login(staff.getUsername(), PASSWORD));
    }

    private Long sessionIdOf(StaffUser staff) {
        return jdbc.queryForObject(
                "SELECT MAX(id) FROM staff_session WHERE staff_user_id = ?", Long.class, staff.getId());
    }

    @Test
    void refreshRotatesTheTokenAndIssuesANewAccessToken() throws Exception {
        StaffUser staff = staff();
        String first = loginCookie(staff);

        MvcResult result = api.refresh(first);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
        String second = AuthApi.refreshCookie(result);
        assertThat(second).isNotNull().isNotEqualTo(first);
        // the rotated cookie lives exactly as long as the session has left (no sliding extension)
        String setCookie = AuthApi.setCookieHeader(result);
        assertThat(setCookie)
                .contains("Path=/api/v1/auth/staff")
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=Strict");
        long maxAge = Long.parseLong(setCookie.replaceAll(".*Max-Age=(\\d+).*", "$1"));
        java.time.Instant sessionEnd =
                java.time.Instant.parse(api.body(result).get("sessionExpiresAt").asString());
        long remaining =
                java.time.Duration.between(java.time.Instant.now(), sessionEnd).toSeconds();
        assertThat(maxAge).isBetween(remaining - 5, remaining + 5).isLessThanOrEqualTo(43_200);
        assertThat(api.body(result).get("user").get("id").asLong()).isEqualTo(staff.getId());
        assertThat(api.me(api.accessToken(result)).getResponse().getStatus()).isEqualTo(200);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM staff_refresh_token t JOIN staff_session s ON s.id = t.staff_session_id"
                                + " WHERE s.staff_user_id = ? AND t.used_at IS NOT NULL",
                        Integer.class,
                        staff.getId()))
                .isEqualTo(1);
        assertThat(api.refresh(second).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void reusingARotatedTokenRevokesTheSessionAndTheSuccessorDiesToo() throws Exception {
        StaffUser staff = staff();
        String first = loginCookie(staff);
        String second = AuthApi.refreshCookie(api.refresh(first));

        MvcResult reuse = api.refresh(first);

        assertThat(reuse.getResponse().getStatus()).isEqualTo(401);
        assertThat(api.body(reuse).get("code").asString()).isEqualTo("AUTH_REFRESH_TOKEN_INVALID");
        assertThat(AuthApi.setCookieHeader(reuse)).contains("Max-Age=0");
        assertThat(jdbc.queryForObject(
                        "SELECT revoked_reason FROM staff_session WHERE id = ?", String.class, sessionIdOf(staff)))
                .isEqualTo("REUSE_DETECTED");
        List<AuditLogEntry> audits =
                auditLog.findByEntityTypeAndEntityIdOrderByIdAsc("STAFF_SESSION", String.valueOf(sessionIdOf(staff)));
        assertThat(audits).extracting(AuditLogEntry::getAction).containsExactly("REFRESH_TOKEN_REUSE_DETECTED");

        assertThat(api.refresh(second).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void missingUnknownAndExpiredTokensAreRejectedWithTheSameAnswer() throws Exception {
        StaffUser staff = staff();
        String token = loginCookie(staff);
        jdbc.update(
                "UPDATE staff_session SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE staff_user_id = ?",
                staff.getId());

        for (String presented : new String[] {null, "made-up-token-value", token}) {
            MvcResult result = api.refresh(presented);
            assertThat(result.getResponse().getStatus()).isEqualTo(401);
            assertThat(api.body(result).get("detail").asString())
                    .isEqualTo("Your session has ended. Please sign in again.");
        }
    }

    @Test
    void refreshFailsForAnInactiveAccount() throws Exception {
        StaffUser staff = staff();
        String token = loginCookie(staff);
        jdbc.update("UPDATE staff_user SET is_active = FALSE WHERE id = ?", staff.getId());
        assertThat(api.refresh(token).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void aRoleChangeInTheDatabaseReachesTheNextAccessToken() throws Exception {
        StaffUser staff = staff();
        String token = loginCookie(staff);
        jdbc.update(
                "UPDATE staff_user SET role_id = (SELECT id FROM role WHERE code = 'BRANCH_MANAGER') WHERE id = ?",
                staff.getId());

        MvcResult result = api.refresh(token);

        assertThat(SignedJWT.parse(api.accessToken(result)).getJWTClaimsSet().getStringClaim("role"))
                .isEqualTo("BRANCH_MANAGER");
    }

    @Test
    void anExpiredAccessTokenSentAlongDoesNotBlockRefresh() throws Exception {
        StaffUser staff = staff();
        String token = loginCookie(staff);
        MvcResult result = mvc.perform(post(AuthApi.BASE + "/refresh")
                        .header(HttpHeaders.ORIGIN, AuthApi.ORIGIN)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer expired.or.garbage")
                        .cookie(new Cookie(AuthApi.COOKIE, token)))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void refreshWithoutAllowedOriginIs403() throws Exception {
        StaffUser staff = staff();
        String token = loginCookie(staff);
        MvcResult result = mvc.perform(post(AuthApi.BASE + "/refresh").cookie(new Cookie(AuthApi.COOKIE, token)))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(403);
        assertThat(api.body(result).get("code").asString()).isEqualTo("AUTH_ORIGIN_REJECTED");
        assertThat(api.refresh(token).getResponse().getStatus())
                .as("token untouched")
                .isEqualTo(200);
    }

    @Test
    void twoConcurrentRefreshesWithTheSameTokenCannotBothSucceed() throws Exception {
        StaffUser staff = staff();
        String token = loginCookie(staff);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Integer> call = () -> {
            start.await();
            return api.refresh(token).getResponse().getStatus();
        };
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Integer> a = pool.submit(call);
            Future<Integer> b = pool.submit(call);
            start.countDown();
            List<Integer> statuses = List.of(a.get(), b.get());

            assertThat(statuses).containsExactlyInAnyOrder(200, 401);
        }
        assertThat(jdbc.queryForObject(
                        "SELECT revoked_reason FROM staff_session WHERE id = ?", String.class, sessionIdOf(staff)))
                .as("the second presentation of the same token is reuse")
                .isEqualTo("REUSE_DETECTED");
    }
}
