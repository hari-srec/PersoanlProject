package com.bakeflow.organization.domain;

import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Field rules shared by organizations and branches (data-dictionary §5). */
final class ContactRules {

    private static final Pattern PINCODE = Pattern.compile("^[1-9][0-9]{5}$");
    private static final Pattern E164 = Pattern.compile("^\\+[1-9][0-9]{7,14}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private ContactRules() {}

    static String requireText(String value, String field, int maxLength) {
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        }
        return trimmed;
    }

    static @Nullable String optionalText(@Nullable String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return requireText(value, field, maxLength);
    }

    static String pincode(String value) {
        String trimmed = value.trim();
        if (!PINCODE.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("pincode must be six digits and not start with 0");
        }
        return trimmed;
    }

    static String phone(String value) {
        String trimmed = value.trim();
        if (!E164.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("phone must be in E.164 format, for example +914423456789");
        }
        return trimmed;
    }

    static String email(String value) {
        String normalised = value.trim().toLowerCase(Locale.ROOT);
        if (normalised.length() > 254 || !EMAIL.matcher(normalised).matches()) {
            throw new IllegalArgumentException("email must be a valid address of at most 254 characters");
        }
        return normalised;
    }
}
