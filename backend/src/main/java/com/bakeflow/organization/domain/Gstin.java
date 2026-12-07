package com.bakeflow.organization.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A GST identification number (AS-03, AS-04): 15 characters, state code 33 (Tamil Nadu), a valid check digit.
 *
 * <p>Layout: 2-digit state code, 10-character PAN, entity number ({@code 1-9A-Z}), {@code Z}, check character. The
 * check character uses the GSTN mod-36 scheme: each of the first 14 characters is mapped to 0–35
 * ({@code 0-9A-Z}), multiplied by 1 or 2 alternately, the product's base-36 digits are added, and the check
 * character is {@code (36 - sum % 36) % 36}.
 */
public record Gstin(String value) {

    /** The only state supported in the MVP (AS-03). */
    public static final String TAMIL_NADU_STATE_CODE = "33";

    private static final String CHARSET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final Pattern FORMAT = Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");

    public Gstin {
        if (!FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("GSTIN must be 15 characters in the GSTIN format");
        }
        if (!value.startsWith(TAMIL_NADU_STATE_CODE)) {
            throw new IllegalArgumentException("GSTIN must belong to Tamil Nadu (state code 33)");
        }
        if (value.charAt(14) != checkCharacter(value.substring(0, 14))) {
            throw new IllegalArgumentException("GSTIN check digit is invalid");
        }
    }

    /** Trims and upper-cases the input, then validates it. */
    public static Gstin of(String raw) {
        return new Gstin(raw.trim().toUpperCase(Locale.ROOT));
    }

    /** The two-digit state code (first two characters). */
    public String stateCode() {
        return value.substring(0, 2);
    }

    /** Check character for the first 14 characters of a GSTIN (also used to build test fixtures). */
    public static char checkCharacter(String first14) {
        int sum = 0;
        for (int i = 0; i < first14.length(); i++) {
            int code = CHARSET.indexOf(first14.charAt(i));
            if (code < 0) {
                throw new IllegalArgumentException("invalid GSTIN character");
            }
            int product = code * (i % 2 == 0 ? 1 : 2);
            sum += product / 36 + product % 36;
        }
        return CHARSET.charAt((36 - sum % 36) % 36);
    }

    @Override
    public String toString() {
        return value;
    }
}
