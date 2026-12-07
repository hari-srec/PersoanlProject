package com.bakeflow.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.support.WebLayerTestConfig;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import javax.crypto.SecretKey;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * ADR-023 (amended): issuing, and every validation rule of the decoder: HS256 only, {@code typ: at+jwt}, exp with at
 * most 30 s skew, iss, aud, pt. Uses a 64-byte key so an HS512 token can be forged with the same key.
 */
class AccessTokenTest {

    private static final byte[] KEY = new byte[64];

    static {
        for (int i = 0; i < KEY.length; i++) {
            KEY[i] = (byte) (i * 7 + 3);
        }
    }

    private static final String SECRET = Base64.getEncoder().encodeToString(KEY);
    private static final Instant NOW = Instant.parse("2026-12-07T09:00:00Z");

    private final AuthProperties properties = WebLayerTestConfig.testAuthProperties(SECRET);
    private final JwtConfig config = new JwtConfig();
    private final SecretKey key = config.accessTokenKey(properties);
    private final JwtDecoder decoder = config.accessTokenDecoder(key, properties, fixed(NOW));

    private static Clock fixed(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }

    private AccessTokenIssuer issuerAt(Instant instant) {
        return new AccessTokenIssuer(config.accessTokenEncoder(key), properties, fixed(instant));
    }

    // ---------- issuing ----------

    @Test
    void issuedTokenCarriesTheDesignedClaimsAndHeader() throws Exception {
        AccessTokenIssuer.IssuedAccessToken issued = issuerAt(NOW).issue(12, 1L, "BRANCH_MANAGER", 345, false);
        SignedJWT parsed = SignedJWT.parse(issued.token());

        assertThat(parsed.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.HS256);
        assertThat(parsed.getHeader().getType()).isEqualTo(new JOSEObjectType("at+jwt"));
        JWTClaimsSet claims = parsed.getJWTClaimsSet();
        assertThat(claims.getIssuer()).isEqualTo("bakeflow");
        assertThat(claims.getAudience()).containsExactly("bakeflow-api");
        assertThat(claims.getSubject()).isEqualTo("12");
        assertThat(claims.getStringClaim("pt")).isEqualTo("STAFF");
        assertThat(claims.getStringClaim("role")).isEqualTo("BRANCH_MANAGER");
        assertThat(claims.getLongClaim("org")).isEqualTo(1L);
        assertThat(claims.getLongClaim("sid")).isEqualTo(345L);
        assertThat(claims.getClaim("pcr")).isNull();
        assertThat(claims.getJWTID()).isNotBlank();
        assertThat(claims.getIssueTime().toInstant()).isEqualTo(NOW);
        assertThat(claims.getExpirationTime().toInstant()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(issued.expiresInSeconds()).isEqualTo(900);
        assertThat(claims.getClaims()).doesNotContainKeys("name", "username", "email");
    }

    @Test
    void superAdminTokenHasNoOrganizationAndPcrOnlyWhenRequired() throws Exception {
        JWTClaimsSet claims = SignedJWT.parse(
                        issuerAt(NOW).issue(1, null, "SUPER_ADMIN", 9, true).token())
                .getJWTClaimsSet();
        assertThat(claims.getClaims()).doesNotContainKey("org");
        assertThat(claims.getBooleanClaim("pcr")).isTrue();
    }

    @Test
    void decoderAcceptsAFreshToken() {
        Jwt jwt = decoder.decode(
                issuerAt(NOW).issue(12, 1L, "BRANCH_MANAGER", 345, false).token());
        assertThat(jwt.getSubject()).isEqualTo("12");
    }

    // ---------- expiry and clock skew ----------

    @Test
    void acceptsATokenExpiredLessThan30SecondsAgo() {
        Instant issuedAt = NOW.minus(Duration.ofMinutes(15)).minusSeconds(29);
        assertThat(decoder.decode(issuerAt(issuedAt)
                        .issue(12, 1L, "BRANCH_MANAGER", 1, false)
                        .token()))
                .isNotNull();
    }

    @Test
    void rejectsATokenExpiredMoreThan30SecondsAgo() {
        Instant issuedAt = NOW.minus(Duration.ofMinutes(15)).minusSeconds(31);
        String token =
                issuerAt(issuedAt).issue(12, 1L, "BRANCH_MANAGER", 1, false).token();
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsATokenWithoutExpiry() {
        assertRejected(forge(JWSAlgorithm.HS256, "at+jwt", b -> b.expirationTime(null)));
    }

    // ---------- algorithm and type ----------

    @Test
    void rejectsAlgNone() {
        String unsigned = new PlainJWT(validClaims().build()).serialize();
        assertRejected(unsigned);
    }

    @Test
    void rejectsHs512EvenWithTheRightKey() {
        assertRejected(forge(JWSAlgorithm.HS512, "at+jwt", b -> {}));
    }

    @Test
    void rejectsMissingOrWrongTypeHeader() {
        assertRejected(forge(JWSAlgorithm.HS256, null, b -> {}));
        assertRejected(forge(JWSAlgorithm.HS256, "JWT", b -> {}));
    }

    @Test
    void rejectsATokenSignedWithAnotherSecret() throws Exception {
        byte[] other = new byte[64];
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(new JOSEObjectType("at+jwt"))
                        .build(),
                validClaims().build());
        jwt.sign(new MACSigner(other));
        assertRejected(jwt.serialize());
    }

    @Test
    void forgedTokenWithAllRulesSatisfiedIsAccepted() {
        // control case: proves the forging helper itself produces valid tokens
        assertThat(decoder.decode(forge(JWSAlgorithm.HS256, "at+jwt", b -> {}))).isNotNull();
    }

    // ---------- claims ----------

    @Test
    void rejectsWrongIssuerAudienceOrPrincipalType() {
        assertRejected(forge(JWSAlgorithm.HS256, "at+jwt", b -> b.issuer("someone-else")));
        assertRejected(forge(JWSAlgorithm.HS256, "at+jwt", b -> b.audience(List.of("other-api"))));
        assertRejected(forge(JWSAlgorithm.HS256, "at+jwt", b -> b.audience((String) null)));
        assertRejected(forge(JWSAlgorithm.HS256, "at+jwt", b -> b.claim("pt", "CUSTOMER")));
        assertRejected(forge(JWSAlgorithm.HS256, "at+jwt", b -> b.claim("pt", null)));
    }

    // ---------- helpers ----------

    private void assertRejected(String token) {
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    private static JWTClaimsSet.Builder validClaims() {
        return new JWTClaimsSet.Builder()
                .issuer("bakeflow")
                .audience(List.of("bakeflow-api"))
                .subject("12")
                .issueTime(Date.from(NOW))
                .expirationTime(Date.from(NOW.plus(Duration.ofMinutes(15))))
                .claim("pt", "STAFF")
                .claim("role", "BRANCH_MANAGER")
                .claim("sid", 345L);
    }

    private static String forge(JWSAlgorithm alg, @Nullable String type, Consumer<JWTClaimsSet.Builder> tweak) {
        try {
            JWTClaimsSet.Builder claims = validClaims();
            tweak.accept(claims);
            JWSHeader.Builder header = new JWSHeader.Builder(alg);
            if (type != null) {
                header.type(new JOSEObjectType(type));
            }
            SignedJWT jwt = new SignedJWT(header.build(), claims.build());
            jwt.sign(new MACSigner(KEY));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
