package com.bakeflow.inventory.domain;

/**
 * Ledger movement types with their fixed delta pattern (data-dictionary §7.2, ADR-063). Each factor is applied to the
 * moved quantity; every pattern keeps {@code received + adjusted = available + reserved + sold + wasted +
 * transferredOut}.
 */
public enum MovementKind {
    RECEIPT_IN(1, 1, 0, 0, 0, 0, 0),
    PRODUCTION_IN(1, 1, 0, 0, 0, 0, 0),
    TRANSFER_IN(1, 1, 0, 0, 0, 0, 0),
    RESERVE(0, -1, 1, 0, 0, 0, 0),
    RESERVATION_RELEASE(0, 1, -1, 0, 0, 0, 0),
    SALE_OUT(0, -1, 0, 1, 0, 0, 0),
    RESERVED_SALE_OUT(0, 0, -1, 1, 0, 0, 0),
    ADJUSTMENT_IN(0, 1, 0, 0, 0, 1, 0),
    ADJUSTMENT_OUT(0, -1, 0, 0, 0, -1, 0),
    WASTAGE_OUT(0, -1, 0, 0, 1, 0, 0),
    EXPIRY_WRITE_OFF(0, -1, 0, 0, 1, 0, 0),
    TRANSFER_OUT(0, -1, 0, 0, 0, 0, 1);

    private final int received;
    private final int available;
    private final int reserved;
    private final int sold;
    private final int wasted;
    private final int adjusted;
    private final int transferredOut;

    MovementKind(int received, int available, int reserved, int sold, int wasted, int adjusted, int transferredOut) {
        this.received = received;
        this.available = available;
        this.reserved = reserved;
        this.sold = sold;
        this.wasted = wasted;
        this.adjusted = adjusted;
        this.transferredOut = transferredOut;
    }

    /** Creates a batch (only the {@code *_IN} kinds that add received units). */
    public boolean isInbound() {
        return received > 0;
    }

    public int received() {
        return received;
    }

    public int available() {
        return available;
    }

    public int reserved() {
        return reserved;
    }

    public int sold() {
        return sold;
    }

    public int wasted() {
        return wasted;
    }

    public int adjusted() {
        return adjusted;
    }

    public int transferredOut() {
        return transferredOut;
    }
}
