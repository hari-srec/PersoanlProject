package com.bakeflow.organization.api.dto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** An active session of a staff member; {@code clientIp} is masked to /24 (IPv4) or /48 (IPv6) (OQ-49). */
public record SessionResponse(
        long id,
        Instant createdAt,
        @Nullable Instant lastRefreshedAt,
        Instant expiresAt,
        @Nullable String userAgent,
        @Nullable String clientIp) {}
