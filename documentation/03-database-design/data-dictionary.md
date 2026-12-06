# BakeFlow – Data Dictionary

> **Created:** Phase 2 (07-Dec-2026) · **Status:** Living document – each Phase 3 module's DESIGN step adds its tables here before any code is written · **Rules:** [coding-conventions.md §4](../01-technology-stack/coding-conventions.md#4-database-conventions), [ADR-029](../02-system-design/design-decisions.md#adr-029--database-naming-conventions-and-flyway-versioning)

## Table of Contents

1. [How to Read This Document](#1-how-to-read-this-document)
2. [Table Index](#2-table-index)
3. [Module: audit](#3-module-audit)
4. [Test-Only Tables](#4-test-only-tables)
5. [Flyway Migration History](#5-flyway-migration-history)

---

## 1. How to Read This Document

- Database: MySQL 8.4, InnoDB, `utf8mb4` / `utf8mb4_0900_ai_ci`, server time zone UTC.
- All timestamps are `DATETIME(6)` holding **UTC**; Java type `Instant`.
- "Null" column: **N** = `NOT NULL`, **Y** = nullable.
- Each table section lists columns, constraints, indexes, the owning module, the creating migration, and the requirements it serves.
- The schema is owned by Flyway; Hibernate only validates it (`ddl-auto=validate`).

## 2. Table Index

| Table | Module | Kind | Created by | Requirements |
|-------|--------|------|------------|--------------|
| [`audit_log`](#audit_log) | audit | Append-only | `V202612061600__audit_create_audit_log.sql` | BR-15, NFR-29, NFR-30 |
| `flyway_schema_history` | (Flyway) | Managed by Flyway | Flyway itself | ADR-003 – never edit by hand |

---

## 3. Module: audit

### audit_log

Append-only record of important business changes: who did what, to which entity, when, in which organization and branch, and from which request. Rows are **never updated or deleted**. How modules write to it: [audit-framework.md](../02-system-design/audit-framework.md).

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | Y | – | Organization the change belongs to. `NULL` for platform-level actions. Foreign key to `organization` added in 3.2 |
| `branch_id` | `BIGINT` | Y | – | Branch the change belongs to; `NULL` for organization-level actions. Foreign key to `branch` added in 3.2 |
| `action` | `VARCHAR(60)` | N | – | What happened, `UPPER_SNAKE_CASE`, for example `STOCK_ADJUSTMENT_APPROVED` |
| `entity_type` | `VARCHAR(60)` | N | – | Kind of entity changed, `UPPER_SNAKE_CASE`, for example `STOCK_ADJUSTMENT` |
| `entity_id` | `VARCHAR(64)` | Y | – | Identifier of the entity (primary key or business number such as `ANN/2627/000123`); text so any identifier fits. `NULL` for actions not about one entity |
| `summary` | `VARCHAR(500)` | Y | – | Short human-readable description |
| `before_state` | `JSON` | Y | – | Snapshot of the relevant fields before the change; `NULL` on create. **Never contains passwords, password hashes, tokens, OTPs, or full card/UPI payment details** |
| `after_state` | `JSON` | Y | – | Snapshot after the change; same rule |
| `correlation_id` | `VARCHAR(64)` | Y | – | `X-Correlation-Id` of the HTTP request (links to log lines); `NULL` for scheduled jobs |
| `created_at` | `DATETIME(6)` | N | – | When the change happened (UTC), set from the application `Clock` |
| `created_by` | `VARCHAR(64)` | N | – | Actor key: `SYSTEM`, `STAFF:<id>` or `CUSTOMER:<id>` (Phase 2: always `SYSTEM`) |

**Constraints**

| Name | Type | Rule |
|------|------|------|
| `pk_audit_log` (MySQL names it `PRIMARY`) | Primary key | `id` |
| `ck_audit_log_action_format` | Check | `action REGEXP '^[A-Z][A-Z0-9_]*$'` |
| `ck_audit_log_entity_type_format` | Check | `entity_type REGEXP '^[A-Z][A-Z0-9_]*$'` |
| `fk_audit_log_organization_id` | Foreign key | **Planned in 3.2** → `organization(id)` |
| `fk_audit_log_branch_id` | Foreign key | **Planned in 3.2** → `branch(id)` |

**Indexes**

| Name | Columns | Supports |
|------|---------|----------|
| `idx_audit_log_entity_type_entity_id` | `entity_type, entity_id` | History of one entity ("show all changes to adjustment 77") |
| `idx_audit_log_organization_id_created_at` | `organization_id, created_at` | Organization-wide audit trail by date (3.15) |
| `idx_audit_log_branch_id_created_at` | `branch_id, created_at` | Branch audit trail by date (3.15) |
| `idx_audit_log_created_by_created_at` | `created_by, created_at` | "What did this user change?" |

**Notes**

- Append-only table: standard columns are `id`, `created_at`, `created_by` only (no `updated_*`, no `version`), per coding-conventions §4.2.
- JSON columns are written by Jackson from small snapshot records, so money appears as strings and timestamps as ISO-8601 UTC.
- Volume estimate: a few hundred rows per branch per day; no partitioning needed for the MVP.
- NFR-30 (production database user without `UPDATE`/`DELETE` rights on this table) is applied in Phase 5.

**Example row** (as it will look after module 3.1):

| Column | Value |
|--------|-------|
| `id` | `1042` |
| `organization_id` / `branch_id` | `1` / `1` |
| `action` | `STOCK_ADJUSTMENT_APPROVED` |
| `entity_type` / `entity_id` | `STOCK_ADJUSTMENT` / `77` |
| `summary` | `Approved adjustment of -6 units (damaged)` |
| `before_state` | `{"status": "PENDING", "quantityChange": -6, "reason": "DAMAGED"}` |
| `after_state` | `{"status": "APPROVED", "quantityChange": -6, "reason": "DAMAGED"}` |
| `correlation_id` | `3f6b2a9c-1d4e-4a7b-9c2f-8e5d1a0b7c64` |
| `created_at` | `2026-12-15 05:42:07.512000` (UTC = 11:12 AM IST) |
| `created_by` | `STAFF:12` |

---

## 4. Test-Only Tables

Created only in the test database from `src/test/resources/db/testmigration`, which is added to the Flyway locations only by `application-test.yml`. They never exist in development or production.

| Table | Migration | Purpose |
|-------|-----------|---------|
| `test_widget` | `V202612061601__test_create_test_widget.sql` | A minimal mutable table with all `BaseEntity` standard columns (`id`, `created_at`, `created_by`, `updated_at`, `updated_by`, `version`), used by `BaseEntityAuditingIT` to prove JPA auditing fills the `created_*`/`updated_*` columns and that `version` increments on update |

---

## 5. Flyway Migration History

| Version | File | Module | Description |
|---------|------|--------|-------------|
| `202612061600` | `V202612061600__audit_create_audit_log.sql` | audit | Creates `audit_log` (Phase 2) |
