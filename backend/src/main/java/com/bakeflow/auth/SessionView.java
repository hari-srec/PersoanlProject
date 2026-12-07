package com.bakeflow.auth;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** An active staff session as other modules see it ({@code clientIp} unmasked; mask it for display). */
public record SessionView(
        long id,
        Instant createdAt,
        @Nullable Instant lastRefreshedAt,
        Instant expiresAt,
        @Nullable String userAgent,
        @Nullable String clientIp) {}
