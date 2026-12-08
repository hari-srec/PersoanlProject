package com.bakeflow.inventory.domain;

import com.bakeflow.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** Error codes of the inventory module (inventory-api.md §7). Codes are {@code "INVENTORY_" + name()}. */
public enum InventoryErrorCode implements ErrorCode {
    VARIANT_NOT_STOCKED(HttpStatus.CONFLICT, "Variant not stocked at this branch"),
    MANUFACTURED_AT_OUT_OF_RANGE(HttpStatus.UNPROCESSABLE_CONTENT, "Manufactured time out of range"),
    EXPIRY_INVALID(HttpStatus.UNPROCESSABLE_CONTENT, "Invalid expiry"),
    BATCH_SEQUENCE_EXHAUSTED(HttpStatus.CONFLICT, "No batch numbers left today"),
    INSUFFICIENT_STOCK(HttpStatus.CONFLICT, "Insufficient stock"),
    REFERENCE_REUSED(HttpStatus.UNPROCESSABLE_CONTENT, "Reference already used for a different request"),
    RESERVATION_NOT_ACTIVE(HttpStatus.CONFLICT, "Reservation not active"),
    RESERVATION_EXPIRED(HttpStatus.CONFLICT, "Reservation expired"),
    BATCH_EXPIRED(HttpStatus.CONFLICT, "Batch expired"),
    BRANCH_INACTIVE(HttpStatus.CONFLICT, "Branch inactive");

    private final HttpStatus status;
    private final String title;

    InventoryErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    @Override
    public String code() {
        return "INVENTORY_" + name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String title() {
        return title;
    }
}
