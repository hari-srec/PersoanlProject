package com.bakeflow.auth.infrastructure.security;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * ADR-038: login, refresh and logout require an {@code Origin} header from the configured allow-list. Comparison is
 * case-insensitive and ignores one trailing slash; a missing header or the literal {@code null} origin is rejected.
 */
@Component
public class AllowedOriginVerifier {

    private final Set<String> allowed;

    public AllowedOriginVerifier(AuthProperties properties) {
        this.allowed = properties.allowedOrigins().stream()
                .map(AllowedOriginVerifier::normalise)
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean isAllowed(@Nullable String origin) {
        if (origin == null || origin.isBlank() || "null".equalsIgnoreCase(origin.trim())) {
            return false;
        }
        return allowed.contains(normalise(origin));
    }

    private static String normalise(String origin) {
        String trimmed = origin.trim().toLowerCase(Locale.ROOT);
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
