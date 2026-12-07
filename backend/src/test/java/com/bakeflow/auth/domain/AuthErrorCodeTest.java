package com.bakeflow.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AuthErrorCodeTest {

    @Test
    void codesAndStatusesMatchTheApiDocument() {
        assertThat(AuthErrorCode.LOGIN_FAILED.code()).isEqualTo("AUTH_LOGIN_FAILED");
        assertThat(AuthErrorCode.LOGIN_FAILED.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(AuthErrorCode.REFRESH_TOKEN_INVALID.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(AuthErrorCode.ORIGIN_REJECTED.code()).isEqualTo("AUTH_ORIGIN_REJECTED");
        assertThat(AuthErrorCode.ORIGIN_REJECTED.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(AuthErrorCode.PASSWORD_CHANGE_REQUIRED.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(AuthErrorCode.PASSWORD_POLICY_VIOLATION.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(AuthErrorCode.CURRENT_PASSWORD_INCORRECT.status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
    }
}
