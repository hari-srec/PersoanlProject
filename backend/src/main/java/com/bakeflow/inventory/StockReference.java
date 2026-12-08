package com.bakeflow.inventory;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The caller's document an allocation belongs to, for example {@code INVOICE}/{@code TNG-2026-000123}. Unique per
 * organization: repeating it returns the original allocation (ADR-065).
 *
 * @param type upper-case type, {@code ^[A-Z][A-Z_]{1,29}$}
 * @param id document ID or number, 1 – 64 printable characters
 */
public record StockReference(String type, String id) {

    private static final Pattern TYPE = Pattern.compile("^[A-Z][A-Z_]{1,29}$");
    private static final Pattern ID = Pattern.compile("^[\\x21-\\x7E][\\x20-\\x7E]{0,63}$");

    public StockReference {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(id, "id");
        if (!TYPE.matcher(type).matches()) {
            throw new IllegalArgumentException("reference type must match " + TYPE.pattern());
        }
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException("reference id must be 1-64 printable ASCII characters");
        }
    }

    @Override
    public String toString() {
        return type + "/" + id;
    }
}
