package com.bakeflow.auth.infrastructure.security;

import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The staff refresh cookie (ADR-024, ADR-038): HttpOnly, Secure (off only in dev), SameSite=Strict, host-only, scoped
 * to {@value #PATH} so it is never sent to business endpoints.
 */
@Component
public class RefreshCookieFactory {

    public static final String PATH = "/api/v1/auth/staff";

    private final AuthProperties properties;

    public RefreshCookieFactory(AuthProperties properties) {
        this.properties = properties;
    }

    public String cookieName() {
        return properties.refreshCookie().name();
    }

    public ResponseCookie create(String token, Duration maxAge) {
        return base(token).maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(cookieName(), value)
                .httpOnly(true)
                .secure(properties.refreshCookie().secure())
                .sameSite("Strict")
                .path(PATH);
    }
}
