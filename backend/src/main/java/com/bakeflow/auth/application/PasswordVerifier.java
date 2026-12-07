package com.bakeflow.auth.application;

import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Password checks with equal cost in every case (ADR-040): a BCrypt comparison always runs, against a dummy hash
 * when the account is unknown, and also for input longer than BCrypt's 72-byte limit (which can never match).
 */
@Component
class PasswordVerifier {

    private static final int BCRYPT_MAX_BYTES = 72;
    private static final String TIMING_FILLER = "timing-equalisation-only";

    private final PasswordEncoder encoder;
    private final String dummyHash;

    PasswordVerifier(PasswordEncoder encoder) {
        this.encoder = encoder;
        this.dummyHash = encoder.encode("dummy password used only to equalise response times");
    }

    boolean matches(String rawPassword, @Nullable String storedHash) {
        String hash = storedHash != null ? storedHash : dummyHash;
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            encoder.matches(TIMING_FILLER, hash);
            return false;
        }
        boolean matches = encoder.matches(rawPassword, hash);
        return storedHash != null && matches;
    }
}
