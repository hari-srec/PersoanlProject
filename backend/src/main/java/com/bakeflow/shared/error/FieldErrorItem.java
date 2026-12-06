package com.bakeflow.shared.error;

/** One invalid input field in a Problem Details {@code errors} list. */
public record FieldErrorItem(String field, String message) {}
