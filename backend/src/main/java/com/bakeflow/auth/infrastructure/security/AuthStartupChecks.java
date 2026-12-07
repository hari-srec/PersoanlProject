package com.bakeflow.auth.infrastructure.security;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Start-up rules that depend on the active profile (ADR-038): the refresh cookie may be non-{@code Secure} only in
 * the {@code dev} profile. (Secret length and other value rules are checked by {@link AuthProperties}.)
 */
@Component
public class AuthStartupChecks {

    public AuthStartupChecks(AuthProperties properties, Environment environment) {
        verify(properties, environment);
    }

    static void verify(AuthProperties properties, Environment environment) {
        boolean dev = environment.acceptsProfiles(Profiles.of("dev"));
        if (!properties.refreshCookie().secure() && !dev) {
            throw new IllegalStateException(
                    "bakeflow.auth.refresh-cookie.secure=false is allowed only in the dev profile (ADR-038)");
        }
    }
}
