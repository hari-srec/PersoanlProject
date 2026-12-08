package com.bakeflow.inventory;

/** Why stock is allocated (ADR-065): a counter sale is sold at once, an online checkout is reserved. */
public enum AllocationPurpose {
    /** POS bill (3.8): available → sold now; batches until their expiry. */
    COUNTER,
    /** Online checkout (3.10): available → reserved; excludes batches inside the online cut-off (AS-27). */
    ONLINE
}
