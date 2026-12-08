-- Module: inventory (3.5) – ADR-065: total units of an allocation, stored on the header. Release and consume read
-- the items without a lock (a FOR SHARE range lock on the items index deadlocked with concurrent allocations, found by
-- RandomisedInventoryIT) and compare their sum with this value, which they read under the header's row lock.

ALTER TABLE stock_allocation
    ADD COLUMN total_quantity INT NOT NULL AFTER request_hash,
    ADD CONSTRAINT ck_stock_allocation_total_quantity CHECK (total_quantity > 0);
