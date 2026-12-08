# BakeFlow – Inventory Workflows (3.4 – 3.6)

> **Status:** Implemented 08-Dec-2026 · **API:** [inventory-api.md](../04-api-documentation/inventory-api.md) · **Decisions:** ADR-062 – 065

## 1. Receive Stock (FR-BR-05)

```mermaid
sequenceDiagram
    actor S as Branch staff
    participant UI as Branch area
    participant API as POST /receipts
    participant DB as MySQL
    S->>UI: Choose variant, quantity, manufactured time
    UI->>UI: Suggest expiry = manufactured + shelf life
    S->>UI: Confirm (optionally change expiry, supplier lot)
    UI->>API: receipt
    API->>API: access rule (branch, permission, active branch)
    API->>API: variant switched on here? dates in range?
    API->>DB: next batch number (sequence row lock)
    API->>DB: INSERT batch + RECEIPT_IN movement + audit (one transaction)
    API-->>UI: 201 batch TNG-261208-0003
```

## 2. Counter Sale Allocation (FR-BR-08, used by 3.8)

1. Billing calls `InventoryApi.allocate(COUNTER, reference INVOICE/…, lines)` inside its bill transaction (or alone: then `TransactionRetry` opens one).
2. Replay shortcut: if the reference already exists, the stored result is returned (or `422` if the request differs).
3. (a) Candidate batch IDs for all requested variants are read **without a lock** (`ACTIVE`, `qty_available > 0`, `expires_at > now`).
4. (b) Each candidate is locked **by primary key in ascending ID order**; (c) re-validated after locking (status, expiry, quantity).
5. (d) FEFO in memory: per variant by expiry, then ID. If any line is short → `409 INVENTORY_INSUFFICIENT_STOCK`; nothing was written.
6. With all batch locks held: header (`INSERT IGNORE`, idempotent), one `SALE_OUT` row per touched batch, allocation items. A batch becomes `DEPLETED` when empty.

## 3. Online Reservation Lifecycle (BR-09, BR-10, used by 3.10)

```mermaid
stateDiagram-v2
    [*] --> RESERVED: allocate(ONLINE) at checkout<br/>expires in 15 min (AS-13)
    RESERVED --> RESERVED: extendReservation (payment OK, AS-38)
    RESERVED --> CONSUMED: consumeReservation at handover (AS-14)<br/>only before expiry, batches unexpired
    RESERVED --> RELEASED: release (cancel, payment failed, no-show)
    RESERVED --> RELEASED: job every minute when expired (reason EXPIRED)
    CONSUMED --> [*]
    RELEASED --> [*]
```

- **ONLINE** allocation skips batches that expire within the online cut-off (AS-27, organization setting).
- **Release** returns reserved units to available. If the batch has expired meanwhile, the units are available on paper but never allocated (expiry filter) and are written off by 3.6.
- **Reservation expired during checkout** (OQ-58, strict): consume and extend fail with `409 INVENTORY_RESERVATION_EXPIRED`. The order flow tries a fresh reservation; if stock is gone, the payment is refunded (ADR-012).

## 4. Concurrency Guarantees

| Situation | Outcome |
|-----------|---------|
| Two cashiers take the last unit | One succeeds; the other waits on the row lock, then sees 0 and gets `409 INVENTORY_INSUFFICIENT_STOCK` |
| 20 parallel allocations over limited stock | Total sold ≤ stock; no negative quantity (lock + CHECK) |
| Two multi-variant requests in opposite line order | No deadlock: every path locks batches by primary key in ascending ID order (ADR-064) |
| A deadlock or lock-wait timeout anyway | The whole transaction is retried up to 3 times at the outermost boundary; logged and counted (`bakeflow.transaction.retries`) |
| The same reference sent twice at once | The second waits on the first one's batch locks or header, then returns the first result |
| Allocation while the expiry job has not run | Expired batch excluded by `expires_at > now` (ADR-013) |

## 5. Ledger Reconciliation (NFR-22)

For every batch: `SUM(<column>_delta)` over its movements equals the batch's quantity column, for all seven columns; the latest movement's `available_after`/`reserved_after` equal the current values. Checked after every inventory integration test and by a randomised test; a scheduled production check is SG-12 (pending owner review).

## 6. Stock Adjustment (3.6, ADR-066)

```mermaid
stateDiagram-v2
    [*] --> APPLIED: within thresholds (≤ 5 units and ≤ ₹500 at standard cost)
    [*] --> PENDING: above a threshold, or no standard cost
    PENDING --> APPLIED: approve (manager of the branch or ORG_ADMIN, not the creator)<br/>stock re-checked under lock
    PENDING --> REJECTED: reject with comment
    PENDING --> CANCELLED: creator cancels
    PENDING --> EXPIRED: job after 48 h
    APPLIED --> [*]
```

## 7. Expiry (3.6, ADR-067)

1. Every 5 minutes the expiry job marks `ACTIVE` batches past `expires_at` as `EXPIRED` (status only).
2. Alerts show "expired, not written off" until someone writes them off.
3. Staff select expired batches and confirm: each batch's available units move to wasted (`EXPIRY_WRITE_OFF`), one `expiry_write_off` record per batch. Reserved units follow once their reservation is released.
4. A manager can block a suspicious batch at any time; blocked stock is never sold and shows in alerts.

## 8. Scheduled Jobs (ADR-069)

| Job | Every | Effect |
|-----|-------|--------|
| Reservation release | 1 min | Expired reservations released |
| Batch expiry | 5 min | Expired batches marked `EXPIRED` |
| Adjustment expiry | 15 min | Adjustments pending 48 h marked `EXPIRED` |
| Session purge | daily 03:30 IST | Sessions and tokens ended 30+ days ago deleted |
