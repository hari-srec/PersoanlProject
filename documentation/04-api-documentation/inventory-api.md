# BakeFlow – Inventory API (batches, receipt, views, ledger, FEFO allocation, adjustments, expiry, alerts)

> **Module:** 3.4 – 3.6 `inventory` · **Status:** 3.4/3.5 implemented 08-Dec-2026; 3.6 (§9 – §12) implemented 09-Dec-2026 · **Requirements:** FR-BR-05 – 14, 34; BR-01 – 05, 08 – 10, 12, 13 · **Decisions:** ADR-002, 008, 011 – 013, 015, 062 – 065 · **Schema:** [data-dictionary §7](../03-database-design/data-dictionary.md#7-module-inventory-34--35) · **Workflows:** [inventory-workflows.md](../05-business-workflows/inventory-workflows.md) · **Error format:** [error-response-format.md](error-response-format.md)

## Table of Contents

1. [Overview](#1-overview)
2. [Common Rules](#2-common-rules)
3. [Stock Receipt](#3-stock-receipt)
4. [Stock Views](#4-stock-views)
5. [Movement History](#5-movement-history)
6. [Published API for Other Modules (InventoryApi)](#6-published-api-for-other-modules-inventoryapi)
7. [Error Codes](#7-error-codes)
8. [Audit](#8-audit)
9. [Stock Adjustments (3.6)](#9-stock-adjustments-36-adr-066)
10. [Expiry Write-off (3.6)](#10-expiry-write-off-36-adr-067)
11. [Block / Unblock (3.6)](#11-block--unblock-36-fr-br-34)
12. [Alerts (3.6)](#12-alerts-36-adr-068)

---

## 1. Overview

All endpoints are branch-scoped (ADR-048): branch roles only in their assigned active branches; ORG_ADMIN in every branch of its organization (reads also in inactive branches).

| Method | URL (prefix `/api/v1/branches/{branchId}/inventory`) | Access annotation · permission |
|--------|------------------------------------------------------|--------------------------------|
| `POST` | `/receipts` | `@RequiresBranchWritePermission(INVENTORY_STOCK_RECEIVE)` |
| `GET` | `/stock` | `@RequiresBranchPermission(INVENTORY_BATCH_VIEW)` |
| `GET` | `/variants/{variantId}/batches` | `INVENTORY_BATCH_VIEW` |
| `GET` | `/expiring` | `INVENTORY_BATCH_VIEW` |
| `GET` | `/movements` | `INVENTORY_BATCH_VIEW` |
| `POST` | `/adjustments` | `@RequiresBranchWritePermission(INVENTORY_ADJUSTMENT_RECORD)` (3.6) |
| `GET` | `/adjustments` | `@RequiresBranchPermission(INVENTORY_ADJUSTMENT_RECORD)`: approvers see all, others their own |
| `POST` | `/adjustments/{adjustmentId}/approve` · `/reject` | `INVENTORY_ADJUSTMENT_APPROVE` (write) |
| `POST` | `/adjustments/{adjustmentId}/cancel` | `INVENTORY_ADJUSTMENT_RECORD` (write; creator only) |
| `POST` | `/expiry-write-offs` | `INVENTORY_EXPIRY_WRITE_OFF` (write) |
| `POST` | `/batches/{batchId}/block` · `/unblock` | `INVENTORY_BATCH_BLOCK` (write) |
| `GET` | `/alerts` · `/alerts/summary` | `INVENTORY_BATCH_VIEW` |

Allocation, reservation, release and consumption have **no HTTP endpoint** in 3.4/3.5: they are called in-process by billing (3.8) and online orders (3.10) through `InventoryApi` (§6).

## 2. Common Rules

- **Organization** from the access token (ADR-049): batches, variants and branches of another organization → `404`; caller's organization inactive → `403 ORGANIZATION_INACTIVE`.
- **Access rules before the body is read** (TD-21). A write to an inactive branch → `409 ORGANIZATION_BRANCH_INACTIVE`.
- **Quantities** are whole units (`int`, AS-39). **Times** are ISO-8601 UTC (`2026-12-08T03:30:00Z`); the UI shows IST.
- **Expired** in responses is derived from `expiresAt <= now`, not only from `status` (ADR-013).
- Batch dates are **never editable** (OQ-57); there are no `PUT`/`DELETE` endpoints for batches.

## 3. Stock Receipt

`POST /receipts`

```json
{ "variantId": 42, "quantity": 24, "manufacturedAt": "2026-12-08T01:30:00Z", "expiresAt": null, "supplierLot": "LOT-7781" }
```

| Field | Rule |
|-------|------|
| `variantId` | Required. Active variant, **switched on at this branch** for POS or online (`CatalogApi.isSoldAt`) → else `409 INVENTORY_VARIANT_NOT_STOCKED` |
| `quantity` | Required, `1 – 100000` |
| `manufacturedAt` | Required. Not more than 5 minutes in the future, not more than **180 days** in the past (OQ-57) → else `422 INVENTORY_MANUFACTURED_AT_OUT_OF_RANGE` |
| `expiresAt` | Optional; default = `manufacturedAt` + the variant's default shelf life. Must be after `manufacturedAt`, **in the future** and at most 2 years after manufacture → else `422 INVENTORY_EXPIRY_INVALID` |
| `supplierLot` | Optional, `^[A-Za-z0-9][A-Za-z0-9 ./_-]{0,59}$` |

→ `201 BatchResponse`. Creates a batch with a server batch number (`TNG-261208-0003`, ADR-062), source `RECEIPT`, writes one `RECEIPT_IN` ledger row (reference `STOCK_RECEIPT` / batch number) and an audit entry, all in one transaction.

**BatchResponse:**

```json
{
  "id": 901, "batchNumber": "TNG-261208-0003", "variantId": 42, "sku": "CAKE-BF-500G",
  "productName": "Black Forest Cake", "variantName": "500 g", "source": "RECEIPT", "supplierLot": "LOT-7781",
  "manufacturedAt": "2026-12-08T01:30:00Z", "expiresAt": "2026-12-10T01:30:00Z",
  "quantities": { "received": 24, "available": 20, "reserved": 2, "sold": 2, "wasted": 0, "adjusted": 0, "transferredOut": 0 },
  "status": "ACTIVE", "expired": false, "sellableOnline": true, "version": 3, "createdAt": "2026-12-08T03:31:12Z"
}
```

`sellableOnline` = not expired within the organization's online cut-off (AS-27).

## 4. Stock Views

- `GET /stock` → `[StockSummaryResponse]`, one row per variant that has any non-depleted batch at the branch, sorted by product and variant name:
  `{ "variantId", "sku", "productName", "variantName", "sellableQuantity", "onlineSellableQuantity", "reservedQuantity", "expiredQuantity", "activeBatchCount", "nextExpiresAt" }`.
  - `sellableQuantity`: available units in `ACTIVE` batches not yet expired (what the counter can sell now).
  - `onlineSellableQuantity`: the same, minus batches inside the online cut-off.
  - `expiredQuantity`: available + reserved units in batches past expiry that are not yet written off (3.6).
- `GET /variants/{variantId}/batches?includeClosed=false` → `[BatchResponse]` ordered by `expiresAt`, then `id` (FEFO order). By default only `ACTIVE`/`EXPIRED`/`BLOCKED` batches; `includeClosed=true` adds `DEPLETED`. Unknown variant → `404`.
- `GET /expiring?withinHours=24` → `[BatchResponse]` of batches with stock (available + reserved > 0) expiring within the given hours (`1 – 168`), **including already-expired ones**, ordered by `expiresAt`.

## 5. Movement History

`GET /movements?variantId&batchId&type&from&to&page=0&size=50` → `PageResponse<MovementResponse>`, newest first. Filters are optional. `from`/`to` are UTC instants (half-open `[from, to)`); `size` `1 – 200`; `type` one of the movement types (data-dictionary §7.2).

```json
{
  "id": 5531, "createdAt": "2026-12-08T03:31:12Z", "type": "RECEIPT_IN", "batchId": 901, "batchNumber": "TNG-261208-0003",
  "variantId": 42, "sku": "CAKE-BF-500G", "productName": "Black Forest Cake", "variantName": "500 g", "quantity": 24,
  "availableDelta": 24, "reservedDelta": 0, "availableAfter": 24, "reservedAfter": 0,
  "referenceType": "STOCK_RECEIPT", "referenceId": "TNG-261208-0003", "actor": "STAFF:12", "actorRole": "BRANCH_STAFF"
}
```

## 6. Published API for Other Modules (InventoryApi)

`com.bakeflow.inventory.InventoryApi` (module root). Writes run in a new transaction with deadlock retry, or join the caller's transaction when one is active; then the caller's boundary retries (`TransactionRetry`, ADR-064). Callers check sellability and pricing through `CatalogApi`.

| Method | Effect |
|--------|--------|
| `allocate(AllocationRequest)` | `AllocationRequest(organizationId, branchId, purpose COUNTER\|ONLINE, StockReference(type, id), lines[variantId, quantity])`. FEFO across sellable batches; batches locked by primary key in ascending ID order (ADR-064). **COUNTER** sells now (`SALE_OUT`, status `SOLD`). **ONLINE** reserves (`RESERVE`, status `RESERVED`, expires after `checkout_reservation_minutes`), excluding batches inside the online cut-off. All-or-nothing; idempotent per reference. Returns `AllocationResult` |
| `release(organizationId, reference, ReleaseReason)` | `RESERVED → RELEASED`; reserved units back to available (`RESERVATION_RELEASE`, BR-10). Repeat → current state, no change |
| `consumeReservation(organizationId, reference)` | `RESERVED → CONSUMED`; reserved → sold (`RESERVED_SALE_OUT`, AS-14). Needs an unexpired reservation (OQ-58, strict) and unexpired batches |
| `extendReservation(organizationId, reference, Instant until)` | Moves the expiry later (after payment, AS-38) |
| `findAllocation(organizationId, reference)` | `Optional<AllocationResult>` |
| `sellableQuantity(organizationId, branchId, variantId, purpose)` | Units allocatable now (POS display, storefront "only N left") |

`AllocationResult(allocationId, reference, purpose, status, expiresAt, replayed, lines[lineNo, variantId, quantity, batches[batchId, batchNumber, expiresAt, quantity]])`. `replayed = true` when an earlier result for the same reference was returned.

Limits: 1 – 100 lines, quantity per line `1 – 10000`, reference type `^[A-Z][A-Z_]{1,29}$`, reference ID 1 – 64 printable characters. Lines for the same variant are allowed (they draw from the batches in turn).

## 9. Stock Adjustments (3.6, ADR-066)

`POST /adjustments` `{ "batchId": 901, "direction": "DECREASE", "quantity": 2, "reason": "COUNT_CORRECTION", "comment": "Shelf count 18, system 20" }` → `201 AdjustmentResponse`:

```json
{ "id": 77, "batchId": 901, "batchNumber": "TNG-261208-0003", "variantId": 42, "sku": "CAKE-BF-500G", "productName": "Black Forest Cake",
  "variantName": "500 g", "direction": "DECREASE", "quantity": 2, "reason": "COUNT_CORRECTION", "comment": "Shelf count 18, system 20",
  "status": "APPLIED", "requiresApproval": false, "requestedBy": "STAFF:12", "createdAt": "…Z", "expiresAt": null,
  "decidedBy": null, "decidedAt": null, "decisionComment": null, "appliedAt": "…Z", "version": 0,
  "approvalReason": null, "unitCost": null, "valueAtCost": null }
```

- Approval needed when quantity > the unit threshold, value at standard cost > the value threshold, or no standard cost exists → `status: "PENDING"` (expires after 48 h). Otherwise applied at once.
- `approvalReason`, `unitCost`, `valueAtCost` are filled **only for callers with `CATALOG_COST_VIEW`** (ORG_ADMIN); always `null` for others.
- Reason/direction mismatch (for example `FOUND_STOCK` decrease) → `400`. Expired batch → `409 INVENTORY_BATCH_EXPIRED`. Decrease larger than available → `409 INVENTORY_ADJUSTMENT_EXCEEDS_STOCK`.
- `GET /adjustments?status=PENDING&page=0&size=50` → `PageResponse<AdjustmentResponse>`, newest first; approvers see the branch's, others only their own.
- `POST /adjustments/{id}/approve` `{ "comment": null, "version": 0 }`: not the creator (`403 INVENTORY_SELF_APPROVAL`), must be `PENDING` (`409 INVENTORY_ADJUSTMENT_NOT_PENDING`) and not past its expiry (`409 INVENTORY_ADJUSTMENT_EXPIRED`); stock re-checked under lock (`409 INVENTORY_ADJUSTMENT_EXCEEDS_STOCK`, `409 INVENTORY_BATCH_EXPIRED`). `POST …/reject` `{ "comment": "…", "version": 0 }` (comment required). `POST …/cancel` `{ "version": 0 }` (creator only, `403 INVENTORY_NOT_CREATOR`).

## 10. Expiry Write-off (3.6, ADR-067)

`POST /expiry-write-offs` `{ "batchIds": [901, 905] }` (1 – 100 IDs) → `201 [WriteOffResponse]` `{ "id", "batchId", "batchNumber", "variantId", "sku", "productName", "variantName", "quantity", "createdAt" }`. Every batch must have expired and have available units (`409 INVENTORY_BATCH_NOT_EXPIRED`, `409 INVENTORY_NOTHING_TO_WRITE_OFF`); all-or-nothing. No values.

## 11. Block / Unblock (3.6, FR-BR-34)

`POST /batches/{batchId}/block` `{ "reason": "Suspected cream spoilage", "version": 3 }` → `BatchResponse` (`status: "BLOCKED"`); the batch needs stock (`409 INVENTORY_BATCH_EMPTY`). `POST /batches/{batchId}/unblock` `{ "reason": "Checked: fine", "version": 4 }` → `ACTIVE` (or `DEPLETED`). Stale `version` → `409 SHARED_CONFLICT`. Not blocked → `409 INVENTORY_BATCH_NOT_BLOCKED`.

## 12. Alerts (3.6, ADR-068)

`GET /alerts` → `{ "nearExpiry": [BatchResponse], "expired": [BatchResponse], "lowStock": [{ "variantId", "sku", "productName", "variantName", "sellableQuantity", "threshold" }], "blocked": [BatchResponse], "pendingAdjustments": [AdjustmentResponse], "nearExpiryHours": 4 }`.
`GET /alerts/summary` → `{ "nearExpiry": 3, "expired": 1, "lowStock": 2, "blocked": 0, "pendingAdjustments": 1, "total": 7 }`.

## 7. Error Codes

| Code | HTTP | When |
|------|------|------|
| `INVENTORY_VARIANT_NOT_STOCKED` | 409 | Receipt for a variant that is inactive or not switched on at the branch |
| `INVENTORY_MANUFACTURED_AT_OUT_OF_RANGE` | 422 | Manufactured time in the future or more than 180 days back (OQ-57) |
| `INVENTORY_EXPIRY_INVALID` | 422 | Expiry not after manufacture, already past, or more than 2 years after manufacture |
| `INVENTORY_BATCH_SEQUENCE_EXHAUSTED` | 409 | More than 9,999 batches at one branch on one IST day |
| `INVENTORY_INSUFFICIENT_STOCK` | 409 | A line cannot be filled; `errors[]` has one entry per short line: `field` `lines[0].quantity`, `message` `Requested 5, sellable 3` |
| `INVENTORY_REFERENCE_REUSED` | 422 | Same reference with different lines or purpose |
| `INVENTORY_RESERVATION_NOT_ACTIVE` | 409 | Consume/extend a released or consumed reservation, or a COUNTER allocation |
| `INVENTORY_RESERVATION_EXPIRED` | 409 | Consume/extend after the reservation expired (OQ-58) |
| `INVENTORY_BATCH_EXPIRED` | 409 | Consume when a reserved batch has expired since the reservation (BR-05) |
| `INVENTORY_BRANCH_INACTIVE` | 409 | `InventoryApi` call for an inactive branch |
| `INVENTORY_ADJUSTMENT_EXCEEDS_STOCK` | 409 | Decrease larger than the available quantity (now) |
| `INVENTORY_ADJUSTMENT_NOT_PENDING` | 409 | Approve/reject/cancel an adjustment that is not pending |
| `INVENTORY_ADJUSTMENT_EXPIRED` | 409 | Approve an adjustment pending for more than 48 h |
| `INVENTORY_SELF_APPROVAL` | 403 | Approving or rejecting one's own adjustment |
| `INVENTORY_NOT_CREATOR` | 403 | Cancelling someone else's adjustment |
| `INVENTORY_BATCH_NOT_EXPIRED` | 409 | Writing off a batch that has not expired |
| `INVENTORY_NOTHING_TO_WRITE_OFF` | 409 | Expired batch without available units |
| `INVENTORY_BATCH_BLOCKED` | 409 | Consuming a reservation on a blocked batch |
| `INVENTORY_BATCH_EMPTY` | 409 | Blocking a batch without stock |
| `INVENTORY_BATCH_NOT_BLOCKED` | 409 | Unblocking a batch that is not blocked |

## 8. Audit

3.6 adds `STOCK_ADJUSTMENT_APPLIED`, `_REQUESTED`, `_APPROVED`, `_REJECTED`, `_CANCELLED`, `_EXPIRED` (entity `STOCK_ADJUSTMENT`; no cost or value), `EXPIRED_STOCK_WRITTEN_OFF` (entity `INVENTORY_BATCH`), `BATCH_BLOCKED`, `BATCH_UNBLOCKED`.

`STOCK_RECEIVED` (entity `INVENTORY_BATCH`, scope organization + branch; snapshot: batch number, SKU, quantity, dates, supplier lot). Allocation, reservation, release and sales are **not** written to the audit log: the ledger already records actor, time, reference and quantities for every movement (ADR-063), and the documents (invoices, orders) are audited by their own modules.
