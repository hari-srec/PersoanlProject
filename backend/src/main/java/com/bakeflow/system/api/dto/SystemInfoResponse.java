package com.bakeflow.system.api.dto;

import java.time.Instant;

/** Response of {@code GET /api/v1/system/info}. */
public record SystemInfoResponse(String applicationName, String version, Instant serverTime) {}
