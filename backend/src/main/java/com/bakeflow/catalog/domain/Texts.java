package com.bakeflow.catalog.domain;

import org.jspecify.annotations.Nullable;

/** Small text rules shared by catalog entities. */
final class Texts {

    private Texts() {}

    static String required(String value, String field, int max) {
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > max) {
            throw new IllegalArgumentException(field + " must be 1-" + max + " characters");
        }
        return trimmed;
    }

    static @Nullable String optional(@Nullable String value, String field, int max) {
        return value == null || value.isBlank() ? null : required(value, field, max);
    }
}
