# BakeFlow – Audit Framework

> **Created:** Phase 2 (07-Dec-2026) · **Status:** Implemented (capture). Viewing and searching: module 3.15 · **Requirements:** BR-15, NFR-29, NFR-30 · **Table:** [`audit_log`](../03-database-design/data-dictionary.md#audit_log)

The audit framework records **who changed what, when, and from which request** for important business changes: stock adjustments, price changes, invoice cancellations, refunds, discount approvals, role changes and similar. Every Phase 3 module uses it from its first write operation.

## Table of Contents

1. [Rules](#1-rules)
2. [How a Module Records an Audit Entry](#2-how-a-module-records-an-audit-entry)
3. [What Is Filled In Automatically](#3-what-is-filled-in-automatically)
4. [Choosing Action, Entity Type and Snapshots](#4-choosing-action-entity-type-and-snapshots)
5. [How It Works](#5-how-it-works)
6. [Testing](#6-testing)
7. [Phase 2 Limitations](#7-phase-2-limitations)

---

## 1. Rules

1. **Same transaction.** The audit row is written in the **same database transaction** as the business change, so either both are saved or neither is. `AuditRecorder.record(...)` must be called from inside a `@Transactional` application service method; without an active transaction it throws `IllegalTransactionStateException`.
2. **Append-only.** Audit rows are never updated or deleted. The entity is `@Immutable` and the repository has no update or delete methods.
3. **Snapshot rule – no secrets.** **Audit snapshots must never contain passwords, password hashes, tokens, OTPs, or full card/UPI payment details. Snapshot only the fields needed to explain the change.** Masked values (for example the last 4 digits of a card, or a payment gateway reference ID) are acceptable when needed.
4. **Small, explicit snapshots.** Pass a small record built for the audit entry, never a JPA entity. Entities can contain lazy relationships, internal fields and, later, sensitive columns, and their JSON shape changes whenever the entity changes.
5. **No personal data beyond what explains the change.** For example, auditing a customer address change records the address fields that changed, not the whole customer profile.
6. **Business code decides what to audit.** There is no automatic "audit every entity" listener. Each module's design step lists its audited actions.

## 2. How a Module Records an Audit Entry

Inject the published interface `com.bakeflow.audit.AuditRecorder` (module root package, so Spring Modulith allows it) into an `application` service:

```java
@Service
public class StockAdjustmentService {

    private final StockAdjustmentRepository repository;
    private final AuditRecorder auditRecorder;

    public StockAdjustmentService(StockAdjustmentRepository repository, AuditRecorder auditRecorder) {
        this.repository = repository;
        this.auditRecorder = auditRecorder;
    }

    @Transactional
    public StockAdjustmentResponse approve(long branchId, long adjustmentId) {
        StockAdjustment adjustment = repository.findByIdAndBranchId(adjustmentId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Stock adjustment", adjustmentId));

        AdjustmentSnapshot before = AdjustmentSnapshot.of(adjustment);   // small record, no entity
        adjustment.approve();                                            // the business change
        AdjustmentSnapshot after = AdjustmentSnapshot.of(adjustment);

        auditRecorder.record(AuditEntryRequest
                .of("STOCK_ADJUSTMENT_APPROVED", "STOCK_ADJUSTMENT", adjustment.getId())
                .withScope(adjustment.getOrganizationId(), adjustment.getBranchId())
                .withChange(before, after)
                .withSummary("Approved adjustment of -6 units (damaged)"));

        return mapper.toResponse(adjustment);
    }

    /** Only the fields needed to explain the change (snapshot rule). */
    record AdjustmentSnapshot(String status, int quantityChange, String reason) {
        static AdjustmentSnapshot of(StockAdjustment a) {
            return new AdjustmentSnapshot(a.getStatus().name(), a.getQuantityChange(), a.getReason());
        }
    }
}
```

`AuditEntryRequest` builder methods:

| Method | Sets | Notes |
|--------|------|-------|
| `of(action, entityType, entityId)` | `action`, `entityType`, `entityId` | `entityId` may be any object (converted with `toString()`) or `null` for actions not about one entity |
| `withScope(organizationId, branchId)` | `organizationId`, `branchId` | Either may be `null` (for example platform-level or organization-level changes) |
| `withChange(before, after)` | `beforeState`, `afterState` | Any objects that serialise to JSON, typically records. `before` is `null` on create; `after` is `null` on deactivation if nothing remains to show |
| `withSummary(text)` | `summary` | Short human-readable sentence, maximum 500 characters |

Validation in `AuditEntryRequest` (throws `IllegalArgumentException`): `action` and `entityType` must be `UPPER_SNAKE_CASE` and at most 60 characters; `entityId` at most 64 characters; `summary` at most 500 characters. The database repeats the format check with constraints `ck_audit_log_action_format` and `ck_audit_log_entity_type_format`.

## 3. What Is Filled In Automatically

| Column | Source |
|--------|--------|
| `created_by` | The **actor key** from `CurrentActorProvider` (`shared.security`): `SYSTEM` in Phase 2; from module 3.1 `STAFF:<id>` or `CUSTOMER:<id>` for user requests, and `SYSTEM` for scheduled jobs. The same provider fills `created_by` / `updated_by` on all `BaseEntity` tables |
| `created_at` | `Instant.now(clock)` from the injected UTC `Clock`, stored as `DATETIME(6)` UTC |
| `correlation_id` | The request's `X-Correlation-Id` (from the logging context), so an audit entry can be matched to its log lines. `NULL` outside a web request |
| `before_state`, `after_state` | Snapshots serialised to JSON by the application's Jackson `JsonMapper` (money as strings, timestamps ISO-8601 UTC) |

## 4. Choosing Action, Entity Type and Snapshots

| Item | Convention | Examples |
|------|-----------|----------|
| `entityType` | The business object, `UPPER_SNAKE_CASE`, usually the table name in upper case | `PRODUCT`, `PRODUCT_PRICE`, `STOCK_ADJUSTMENT`, `INVOICE`, `STAFF_USER` |
| `action` | `<ENTITY>_<PAST_TENSE_VERB>` | `PRODUCT_PRICE_CHANGED`, `STOCK_ADJUSTMENT_APPROVED`, `INVOICE_CANCELLED`, `STAFF_USER_ROLE_CHANGED` |
| `entityId` | The entity's primary key, or a business number when more useful | `5531`, `ANN/2627/000123` |
| Snapshots | Only changed or explanatory fields | `{ "status": "PENDING" }` → `{ "status": "APPROVED" }` |

Examples of what **not** to snapshot: `passwordHash`, refresh tokens, password reset tokens, OTPs, full card numbers, full UPI IDs, raw payment gateway payloads, and Razorpay signatures.

## 5. How It Works

```mermaid
sequenceDiagram
    participant C as Controller (api)
    participant S as Module service (application, @Transactional)
    participant R as AuditRecorder (audit module)
    participant DB as MySQL
    C->>S: approve(branchId, id)
    activate S
    Note over S,DB: one transaction
    S->>DB: UPDATE stock_adjustment ...
    S->>R: record(AuditEntryRequest)
    R->>DB: INSERT INTO audit_log ... (same transaction, MANDATORY)
    S-->>C: response DTO
    deactivate S
    Note over DB: COMMIT both rows, or ROLLBACK both
```

| Part | Package | Role |
|------|---------|------|
| `AuditRecorder` | `com.bakeflow.audit` (published) | Interface other modules call |
| `AuditEntryRequest` | `com.bakeflow.audit` (published) | Immutable request record with builder methods and validation |
| `AuditService` | `audit.application` (internal) | Implementation; `@Transactional(propagation = MANDATORY)` |
| `AuditLogEntry` | `audit.domain` (internal) | `@Immutable` JPA entity; JSON columns mapped with `@JdbcTypeCode(SqlTypes.JSON)` |
| `AuditLogRepository` | `audit.infrastructure.persistence` (internal) | Extends Spring Data `Repository` (not `JpaRepository`), so only `save`, `findById`, `findByEntityTypeAndEntityIdOrderByIdAsc` and `count` exist |
| `CurrentActorProvider` | `com.bakeflow.shared.security` | Actor key for audit and JPA auditing; Phase 2 implementation `SystemActorProvider` always returns `SYSTEM` |

## 6. Testing

`AuditRecorderIT` (Testcontainers MySQL) proves the three core guarantees:

1. An entry recorded inside a transaction can be read back, with actor `SYSTEM`, UTC time and JSON snapshots.
2. When the surrounding transaction rolls back, the audit row disappears too.
3. Calling `record(...)` without a transaction throws `IllegalTransactionStateException`.

`AuditEntryRequestTest` covers the validation rules. Each module's integration tests should assert that its audited actions write the expected `action`, `entityType` and snapshot fields, and that no secret fields appear in the snapshots.

## 7. Phase 2 Limitations

| Limitation | Resolved in |
|-----------|-------------|
| Actor is always `SYSTEM` (TD-03) | 3.1 – a `CurrentActorProvider` based on the authenticated user |
| `organization_id` and `branch_id` have no foreign keys, because those tables do not exist yet (TD-04) | 3.2 – migration adds `fk_audit_log_organization_id` and `fk_audit_log_branch_id` |
| NFR-29 asks for the actor's **role** as well as the user ID. The actor key (`STAFF:12`) holds only type and ID (TD-12) | 3.1 design step – for example an `actor_role` column added by migration, or the role resolved from the role history |
| NFR-30: the production database user should have no `UPDATE`/`DELETE` rights on `audit_log` (the application already never updates or deletes) | Phase 5 – database grants |
| No API or screen to view audit entries | 3.15 |
| No retention or archiving policy | Phase 5 review |
