package com.bakeflow.auth.application;

import com.bakeflow.auth.api.dto.AuthTokenResponse;
import java.time.Duration;

/**
 * Result of login, refresh and password change: the JSON body, plus the raw refresh token and its lifetime for the
 * cookie. The raw token must never be logged.
 */
public record IssuedSession(AuthTokenResponse body, String refreshToken, Duration cookieMaxAge, long sessionId) {

    @Override
    public String toString() {
        return "IssuedSession[body=" + body + ", refreshToken=***, cookieMaxAge=" + cookieMaxAge + ", sessionId="
                + sessionId + "]";
    }
}
