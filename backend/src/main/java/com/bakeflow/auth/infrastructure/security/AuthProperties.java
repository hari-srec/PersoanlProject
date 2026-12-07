package com.bakeflow.auth.infrastructure.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Typed auth settings ({@code bakeflow.auth.*}), validated at start-up so a misconfigured environment fails fast
 * (authentication-and-authorization.md §12). Secrets have no defaults here; only {@code application-dev.yml} supplies
 * development values.
 */
@Validated
@ConfigurationProperties(prefix = "bakeflow.auth")
public record AuthProperties(
        @NotNull @Valid Jwt jwt,
        @DefaultValue("PT15M") Duration accessTokenTtl,
        @DefaultValue("PT12H") Duration sessionTtl,
        @Valid @DefaultValue RefreshCookie refreshCookie,
        @NotEmpty List<@NotBlank String> allowedOrigins,
        @Valid @DefaultValue Lockout lockout,
        @Valid @DefaultValue Password password,
        @Valid @DefaultValue Bootstrap bootstrap) {

    /** Minimum HS256 key length: 256 bits (ADR-023). */
    public static final int MIN_SECRET_BYTES = 32;

    public AuthProperties {
        requirePositive(accessTokenTtl, "access-token-ttl");
        requirePositive(sessionTtl, "session-ttl");
        if (accessTokenTtl.compareTo(Duration.ofMinutes(15)) > 0) {
            throw new IllegalArgumentException("bakeflow.auth.access-token-ttl must be at most 15 minutes (NFR-14)");
        }
        if (sessionTtl.compareTo(Duration.ofDays(7)) > 0) {
            throw new IllegalArgumentException("bakeflow.auth.session-ttl must be at most 7 days (NFR-14)");
        }
    }

    /**
     * @param secret Base64-encoded HMAC key, at least 32 bytes after decoding ({@code BAKEFLOW_AUTH_JWT_SECRET})
     */
    public record Jwt(
            @NotBlank String secret,
            @DefaultValue("bakeflow") @NotBlank String issuer,
            @DefaultValue("bakeflow-api") @NotBlank String audience) {

        public Jwt {
            if (secret != null && !secret.isBlank()) {
                byte[] decoded;
                try {
                    decoded = Base64.getDecoder().decode(secret.trim());
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("bakeflow.auth.jwt.secret must be Base64-encoded", e);
                }
                if (decoded.length < MIN_SECRET_BYTES) {
                    throw new IllegalArgumentException("bakeflow.auth.jwt.secret must decode to at least "
                            + MIN_SECRET_BYTES + " bytes (256 bits); it has " + decoded.length);
                }
            }
        }

        public byte[] secretBytes() {
            return Base64.getDecoder().decode(secret.trim());
        }

        /** Never print the secret. */
        @Override
        public String toString() {
            return "Jwt[secret=***, issuer=" + issuer + ", audience=" + audience + "]";
        }
    }

    public record RefreshCookie(
            @DefaultValue("bakeflow_staff_refresh") @NotBlank
            String name,

            @DefaultValue("true") boolean secure) {}

    public record Lockout(
            @DefaultValue("5") @Min(1) int maxFailures,
            @DefaultValue("PT15M") Duration window,
            @DefaultValue("PT15M") Duration duration) {}

    /**
     * @param blockedWords context-specific words a password must not be mostly made of (ADR-039); configured in
     *     application.yml, extended with branch names in module 3.2
     */
    public record Password(
            @DefaultValue("12") @Min(8) @Max(64) int minLength,
            @DefaultValue List<@NotBlank String> blockedWords) {}

    /**
     * First SUPER_ADMIN (ADR-041). Username and password come from {@code BAKEFLOW_BOOTSTRAP_ADMIN_*}; only the dev
     * profile has defaults.
     */
    public record Bootstrap(
            @DefaultValue("true") boolean enabled,
            @Nullable String username,
            @Nullable String password,
            @DefaultValue("Platform administrator") String fullName) {

        /** Never print the password. */
        @Override
        public String toString() {
            return "Bootstrap[enabled=" + enabled + ", username=" + username + ", password=***, fullName=" + fullName
                    + "]";
        }
    }

    private static void requirePositive(Duration value, String name) {
        if (value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException("bakeflow.auth." + name + " must be positive");
        }
    }
}
