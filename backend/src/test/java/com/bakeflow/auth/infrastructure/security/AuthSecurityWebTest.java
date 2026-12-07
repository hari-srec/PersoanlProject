package com.bakeflow.auth.infrastructure.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bakeflow.shared.web.CorrelationId;
import com.bakeflow.support.WebLayerTestConfig;
import com.bakeflow.system.api.SystemInfoController;
import com.bakeflow.system.application.SystemInfoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The real security configuration (ADR-042): public vs authenticated, permissions, pcr gate, negative cases. */
@WebMvcTest(controllers = {SecurityProbeController.class, SystemInfoController.class})
@Import({WebLayerTestConfig.class, SystemInfoService.class})
class AuthSecurityWebTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    AccessTokenIssuer issuer;

    @Autowired
    org.springframework.security.oauth2.jwt.JwtEncoder encoder;

    private String managerToken() {
        return issuer.issue(12, 1L, "BRANCH_MANAGER", 345, false).token();
    }

    private String staffToken() {
        return issuer.issue(21, 1L, "BRANCH_STAFF", 346, false).token();
    }

    private String passwordChangeToken() {
        return issuer.issue(1, null, "BRANCH_MANAGER", 347, true).token();
    }

    private ResultActions getWith(String path, String token) throws Exception {
        return mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    // ---------- public vs authenticated ----------

    @Test
    void publicSystemInfoNeedsNoToken() throws Exception {
        mvc.perform(get("/api/v1/system/info")).andExpect(status().isOk());
    }

    @Test
    void protectedEndpointWithoutTokenIs401InStandardFormatWithBearerChallenge() throws Exception {
        mvc.perform(get("/api/v1/test-probe/whoami").header(CorrelationId.HEADER, "sec-test-0001"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("SHARED_UNAUTHORIZED"))
                .andExpect(jsonPath("$.traceId").value("sec-test-0001"))
                .andExpect(jsonPath("$.instance").value("/api/v1/test-probe/whoami"));
    }

    @Test
    void unknownPathIs401WithoutTokenAnd404WithToken() throws Exception {
        mvc.perform(get("/api/v1/anything-else")).andExpect(status().isUnauthorized());
        getWith("/api/v1/anything-else", managerToken())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHARED_RESOURCE_NOT_FOUND"));
    }

    @Test
    void httpBasicCredentialsAreIgnored() throws Exception {
        mvc.perform(get("/api/v1/test-probe/whoami").header(HttpHeaders.AUTHORIZATION, "Basic YWRtaW46YWRtaW4="))
                .andExpect(status().isUnauthorized());
    }

    // ---------- permissions ----------

    @Test
    void missingPermissionIs403SharedForbidden() throws Exception {
        getWith("/api/v1/test-probe/permission", staffToken())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHARED_FORBIDDEN"));
    }

    @Test
    void grantedPermissionIsAllowed() throws Exception {
        getWith("/api/v1/test-probe/permission", managerToken())
                .andExpect(status().isOk())
                .andExpect(content().string("allowed"));
        getWith("/api/v1/test-probe/own-profile", staffToken()).andExpect(status().isOk());
    }

    @Test
    void authenticatedRequestHasRealActorAndLoggingContext() throws Exception {
        getWith("/api/v1/test-probe/whoami", managerToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actorKey").value("STAFF:12"))
                .andExpect(jsonPath("$.actorRole").value("BRANCH_MANAGER"))
                .andExpect(jsonPath("$.mdcStaffId").value("12"))
                .andExpect(jsonPath("$.mdcSessionId").value("345"));
    }

    // ---------- password change required (pcr) ----------

    @Test
    void passwordChangeRequiredBlocksEverythingOutsideTheAuthArea() throws Exception {
        getWith("/api/v1/test-probe/whoami", passwordChangeToken())
                .andExpect(status().isForbidden())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("AUTH_PASSWORD_CHANGE_REQUIRED"))
                .andExpect(jsonPath("$.detail").value("You must change your password before continuing."));
        getWith("/api/v1/test-probe/permission", passwordChangeToken())
                .andExpect(jsonPath("$.code").value("AUTH_PASSWORD_CHANGE_REQUIRED"));
    }

    @Test
    void passwordChangeRequiredStillReachesTheAuthAreaAndOwnPermissionsOnly() throws Exception {
        getWith("/api/v1/auth/staff/test-probe", passwordChangeToken()).andExpect(status().isOk());
        getWith("/api/v1/system/info", passwordChangeToken()).andExpect(status().isOk());
    }

    // ---------- tokens ----------

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String token = staffToken();
        String[] parts = token.split("\\.");
        String payload = new String(java.util.Base64.getUrlDecoder().decode(parts[1]));
        String forged = payload.replace("BRANCH_STAFF", "BRANCH_MANAGER");
        String forgedToken = parts[0] + "."
                + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(forged.getBytes()) + "."
                + parts[2];
        getWith("/api/v1/test-probe/permission", forgedToken)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SHARED_UNAUTHORIZED"));
    }

    @Test
    void garbageTokenIsRejected() throws Exception {
        getWith("/api/v1/test-probe/whoami", "not-a-jwt").andExpect(status().isUnauthorized());
    }

    // ---------- every 401 is generic ----------

    @Test
    void expiredWrongTypeAndInvalidTokensAllGetTheSameGeneric401() throws Exception {
        java.time.Instant longAgo = WebLayerTestConfig.FIXED_NOW.minus(java.time.Duration.ofHours(1));
        String expired = new AccessTokenIssuer(
                        encoder,
                        WebLayerTestConfig.testAuthProperties(WebLayerTestConfig.TEST_SECRET),
                        java.time.Clock.fixed(longAgo, java.time.ZoneOffset.UTC))
                .issue(12, 1L, "BRANCH_MANAGER", 1, false)
                .token();
        String wrongType = forgeWithType("JWT");
        String[] tokens = {expired, wrongType, "not-a-jwt", staffToken() + "x"};

        String expectedBody = null;
        for (String token : tokens) {
            String body = getWith("/api/v1/test-probe/whoami", token)
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                    .andExpect(jsonPath("$.code").value("SHARED_UNAUTHORIZED"))
                    .andExpect(jsonPath("$.detail").value("Authentication is required."))
                    .andReturn()
                    .getResponse()
                    .getContentAsString()
                    .replaceAll("\"traceId\":\"[^\"]*\"", "");
            org.assertj.core.api.Assertions.assertThat(body.toLowerCase(java.util.Locale.ROOT))
                    .doesNotContain("expire")
                    .doesNotContain("jwt")
                    .doesNotContain("claim")
                    .doesNotContain("\"typ\"")
                    .doesNotContain("at+jwt")
                    .doesNotContain("signature")
                    .doesNotContain("exp\"");
            if (expectedBody == null) {
                expectedBody = body;
            }
            org.assertj.core.api.Assertions.assertThat(body).isEqualTo(expectedBody);
        }
    }

    private String forgeWithType(String type) throws Exception {
        com.nimbusds.jwt.JWTClaimsSet claims = new com.nimbusds.jwt.JWTClaimsSet.Builder()
                .issuer("bakeflow")
                .audience("bakeflow-api")
                .subject("12")
                .issueTime(java.util.Date.from(WebLayerTestConfig.FIXED_NOW))
                .expirationTime(java.util.Date.from(WebLayerTestConfig.FIXED_NOW.plusSeconds(600)))
                .claim("pt", "STAFF")
                .claim("role", "BRANCH_MANAGER")
                .claim("sid", 1L)
                .build();
        com.nimbusds.jwt.SignedJWT jwt = new com.nimbusds.jwt.SignedJWT(
                new com.nimbusds.jose.JWSHeader.Builder(com.nimbusds.jose.JWSAlgorithm.HS256)
                        .type(new com.nimbusds.jose.JOSEObjectType(type))
                        .build(),
                claims);
        jwt.sign(new com.nimbusds.jose.crypto.MACSigner(
                java.util.Base64.getDecoder().decode(WebLayerTestConfig.TEST_SECRET)));
        return jwt.serialize();
    }

    // ---------- statelessness and headers ----------

    @Test
    void noSessionCookieIsEverCreatedAndSecurityHeadersArePresent() throws Exception {
        getWith("/api/v1/test-probe/whoami", managerToken())
                .andExpect(status().isOk())
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
        mvc.perform(get("/api/v1/test-probe/whoami")).andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void postToProtectedEndpointWithoutCsrfTokenIsJudgedOnTheBearerTokenOnly() throws Exception {
        // CSRF tokens are disabled by decision (ADR-038): the outcome depends on authentication, not on a CSRF token.
        mvc.perform(post("/api/v1/test-probe/whoami")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/test-probe/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("SHARED_METHOD_NOT_ALLOWED"));
    }
}
