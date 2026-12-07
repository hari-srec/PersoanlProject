package com.bakeflow.auth.domain;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Staff password rules (ADR-039, OQ-30): 12–64 characters <b>and</b> at most 72 bytes in UTF-8 (BCrypt only uses
 * the first 72 bytes, so longer input is rejected rather than silently truncated); not a common password; does not
 * contain the username; differs from the current password. No composition rules.
 *
 * <p>Characters are counted as Unicode code points, so an emoji counts as one character even though Java stores it
 * as two {@code char}s.
 */
public final class PasswordPolicy {

    public static final int MAX_CHARACTERS = 64;
    public static final int MAX_UTF8_BYTES = 72;
    private static final int MIN_USERNAME_LENGTH_TO_CHECK = 3;

    private final int minLength;
    private final Set<String> commonPasswordsLowerCase;

    /**
     * @param minLength minimum number of characters (configurable, 8–64)
     * @param commonPasswordsLowerCase common passwords, already lower case
     */
    public PasswordPolicy(int minLength, Set<String> commonPasswordsLowerCase) {
        if (minLength < 8 || minLength > MAX_CHARACTERS) {
            throw new IllegalArgumentException("minLength must be between 8 and " + MAX_CHARACTERS);
        }
        this.minLength = minLength;
        this.commonPasswordsLowerCase = Set.copyOf(commonPasswordsLowerCase);
    }

    /**
     * Checks a new password. Returns every broken rule (empty list = acceptable).
     *
     * @param username the account's username (rule: must not be contained, case-insensitive)
     * @param currentPassword the current plain-text password when known (password change), otherwise {@code null}
     */
    public List<PasswordPolicyViolation> check(String password, String username, @Nullable String currentPassword) {
        Objects.requireNonNull(password, "password");
        List<PasswordPolicyViolation> violations = new ArrayList<>();

        int characters = password.codePointCount(0, password.length());
        if (characters < minLength) {
            violations.add(PasswordPolicyViolation.TOO_SHORT);
        }
        if (characters > MAX_CHARACTERS) {
            violations.add(PasswordPolicyViolation.TOO_LONG);
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_UTF8_BYTES) {
            violations.add(PasswordPolicyViolation.TOO_MANY_BYTES);
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (commonPasswordsLowerCase.contains(lower)) {
            violations.add(PasswordPolicyViolation.TOO_COMMON);
        }
        String normalisedUsername = username.trim().toLowerCase(Locale.ROOT);
        if (normalisedUsername.length() >= MIN_USERNAME_LENGTH_TO_CHECK && lower.contains(normalisedUsername)) {
            violations.add(PasswordPolicyViolation.CONTAINS_USERNAME);
        }
        if (password.equals(currentPassword)) {
            violations.add(PasswordPolicyViolation.SAME_AS_CURRENT);
        }
        return List.copyOf(violations);
    }

    public List<String> messages(List<PasswordPolicyViolation> violations) {
        return violations.stream().map(v -> v.message(minLength)).toList();
    }

    public int minLength() {
        return minLength;
    }
}
