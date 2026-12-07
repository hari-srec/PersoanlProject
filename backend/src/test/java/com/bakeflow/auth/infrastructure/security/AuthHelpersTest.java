package com.bakeflow.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.api.dto.ChangePasswordRequest;
import com.bakeflow.auth.api.dto.LoginRequest;
import com.bakeflow.support.WebLayerTestConfig;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

/** Refresh token generator, Origin verifier, refresh cookie and DTO masking. */
class AuthHelpersTest {

    private final RefreshTokenGenerator generator = new RefreshTokenGenerator();

    @Test
    void refreshTokensAre43CharacterBase64UrlAndUnique() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            String token = generator.newToken();
            assertThat(token).hasSize(43).matches("^[A-Za-z0-9_-]{43}$");
            tokens.add(token);
        }
        assertThat(tokens).hasSize(1_000);
    }

    @Test
    void hashIsStableLowerCaseSha256Hex() {
        String token = generator.newToken();
        assertThat(generator.hash(token)).matches("^[0-9a-f]{64}$").isEqualTo(generator.hash(token));
        assertThat(generator.hash("abc")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void originVerifierAcceptsOnlyListedOrigins() {
        AllowedOriginVerifier verifier =
                new AllowedOriginVerifier(WebLayerTestConfig.testAuthProperties(WebLayerTestConfig.TEST_SECRET));
        assertThat(verifier.isAllowed("http://localhost:5173")).isTrue();
        assertThat(verifier.isAllowed("HTTP://LOCALHOST:5173/")).isTrue();
        assertThat(verifier.isAllowed(null)).isFalse();
        assertThat(verifier.isAllowed("")).isFalse();
        assertThat(verifier.isAllowed("null")).isFalse();
        assertThat(verifier.isAllowed("http://localhost:5174")).isFalse();
        assertThat(verifier.isAllowed("https://localhost:5173")).isFalse();
        assertThat(verifier.isAllowed("http://evil.example")).isFalse();
        assertThat(verifier.isAllowed("http://localhost:5173.evil.example")).isFalse();
    }

    @Test
    void refreshCookieHasTheDesignedAttributes() {
        RefreshCookieFactory factory =
                new RefreshCookieFactory(WebLayerTestConfig.testAuthProperties(WebLayerTestConfig.TEST_SECRET));
        ResponseCookie cookie = factory.create("tok", Duration.ofHours(12));
        assertThat(cookie.getName()).isEqualTo("bakeflow_staff_refresh");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Strict");
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth/staff");
        assertThat(cookie.getDomain()).isNull();
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofHours(12));

        // dev profile: Secure off (browsers may reject Secure cookies on http://localhost); everything else unchanged
        AuthProperties base = WebLayerTestConfig.testAuthProperties(WebLayerTestConfig.TEST_SECRET);
        AuthProperties dev = new AuthProperties(
                base.jwt(),
                base.accessTokenTtl(),
                base.sessionTtl(),
                new AuthProperties.RefreshCookie("bakeflow_staff_refresh", false),
                base.allowedOrigins(),
                base.lockout(),
                base.password(),
                base.bootstrap());
        ResponseCookie devCookie = new RefreshCookieFactory(dev).create("tok", Duration.ofHours(12));
        assertThat(devCookie.isSecure()).isFalse();
        assertThat(devCookie.toString())
                .doesNotContain("Secure")
                .contains("HttpOnly")
                .contains("SameSite=Strict");

        ResponseCookie cleared = factory.clear();
        assertThat(cleared.getMaxAge()).isZero();
        assertThat(cleared.getValue()).isEmpty();
        assertThat(cleared.isHttpOnly()).isTrue();
        assertThat(cleared.getPath()).isEqualTo("/api/v1/auth/staff");
    }

    @Test
    void requestRecordsNeverPrintPasswords() {
        assertThat(new LoginRequest("karthik.tn", "tray of warm buns").toString())
                .doesNotContain("tray");
        assertThat(new ChangePasswordRequest("old secret pass", "new secret pass").toString())
                .doesNotContain("secret");
        assertThat(List.of(new LoginRequest("a", "zzz-pass")).toString()).doesNotContain("zzz-pass");
    }
}
