package com.bakeflow.shared.money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Money rules (ADR-004): {@link BigDecimal}, scale 2, {@link RoundingMode#HALF_UP}. Never use {@code double}
 * for money, and compare amounts with {@code compareTo}, not {@code equals}.
 */
public final class Money {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, ROUNDING);

    private Money() {}

    /** Rounds an amount to two decimals, for example 12.345 → 12.35. */
    public static BigDecimal round(BigDecimal amount) {
        return Objects.requireNonNull(amount, "amount").setScale(SCALE, ROUNDING);
    }

    /** Parses a decimal string such as {@code "180"} or {@code "180.5"} into a two-decimal amount. */
    public static BigDecimal of(String amount) {
        return round(new BigDecimal(Objects.requireNonNull(amount, "amount")));
    }
}
