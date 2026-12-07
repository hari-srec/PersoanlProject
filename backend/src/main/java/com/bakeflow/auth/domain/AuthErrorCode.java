package com.bakeflow.auth.domain;

import com.bakeflow.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** Error codes of the auth module (auth-api.md §9). Codes are {@code "AUTH_" + name()}. */
public enum AuthErrorCode implements ErrorCode {
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "Login failed"),
    REFRESH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Session ended"),
    ORIGIN_REJECTED(HttpStatus.FORBIDDEN, "Origin rejected"),
    PASSWORD_CHANGE_REQUIRED(HttpStatus.FORBIDDEN, "Password change required"),
    PASSWORD_POLICY_VIOLATION(HttpStatus.BAD_REQUEST, "Password does not meet the policy"),
    CURRENT_PASSWORD_INCORRECT(HttpStatus.UNPROCESSABLE_CONTENT, "Current password incorrect");

    private final HttpStatus status;
    private final String title;

    AuthErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    @Override
    public String code() {
        return "AUTH_" + name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String title() {
        return title;
    }
}
