package com.bakeflow.inventory.domain;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/** Server batch numbers {@code <branch code>-<yyMMdd IST>-<4-digit daily sequence>} (ADR-062, OQ-56). */
public final class BatchNumber {

    public static final int MAX_SEQUENCE = 9_999;
    private static final Pattern BRANCH_CODE = Pattern.compile("^[A-Z]{3}$");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyMMdd");

    private BatchNumber() {}

    /** For example {@code format("TNG", 2026-12-08, 3)} → {@code TNG-261208-0003}. */
    public static String format(String branchCode, LocalDate businessDate, int sequence) {
        if (!BRANCH_CODE.matcher(branchCode).matches()) {
            throw new IllegalArgumentException("branch code must be three capital letters");
        }
        if (sequence < 1 || sequence > MAX_SEQUENCE) {
            throw new IllegalArgumentException("sequence must be 1-" + MAX_SEQUENCE);
        }
        return branchCode + "-" + DATE.format(businessDate) + "-" + String.format("%04d", sequence);
    }
}
