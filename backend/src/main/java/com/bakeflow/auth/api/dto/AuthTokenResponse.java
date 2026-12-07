package com.bakeflow.auth.api.dto;

import java.time.Instant;

/** Login, refresh and password change (auth-api.md §3.1). The refresh token travels only in the cookie. */
public record AuthTokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Instant accessTokenExpiresAt,
        Instant sessionExpiresAt,
        StaffProfileResponse user) {

    /** Never print the token. */
    @Override
    public String toString() {
        return "AuthTokenResponse[accessToken=***, expiresIn=" + expiresIn + ", user=" + user.id() + "]";
    }
}
