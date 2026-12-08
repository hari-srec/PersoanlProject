# BakeFlow – Data Dictionary

> **Created:** Phase 2 (07-Dec-2026) · **Status:** Living document – each Phase 3 module's DESIGN step adds its tables here before any code is written · **Rules:** [coding-conventions.md §4](../01-technology-stack/coding-conventions.md#4-database-conventions), [ADR-029](../02-system-design/design-decisions.md#adr-029--database-naming-conventions-and-flyway-versioning)

## Table of Contents

1. [How to Read This Document](#1-how-to-read-this-document)
2. [Table Index](#2-table-index)
3. [Module: audit](#3-module-audit)
4. [Module: auth (3.1)](#4-module-auth-31)
5. [Module: organization (3.2 – implemented)](#5-module-organization-32--implemented)
6. [Module: catalog (3.3)](#6-module-catalog-33)
7. [Module: inventory (3.4 – 3.5)](#7-module-inventory-34--35)
8. [Test-Only Tables](#8-test-only-tables)
9. [Flyway Migration History](#9-flyway-migration-history)

---

## 1. How to Read This Document

- Database: MySQL 8.4, InnoDB, `utf8mb4` / `utf8mb4_0900_ai_ci`, server time zone UTC.
- All timestamps are `DATETIME(6)` holding **UTC**; Java type `Instant`.
- **Format checks use `REGEXP_LIKE(col, pattern, 'c')`.** Plain `REGEXP` follows the column collation, and `utf8mb4_0900_ai_ci` is case-insensitive, so `^[A-Z]…` would also accept lower case. MySQL reports a violated check as error 3819 (SQL state `HY000`).
- "Null" column: **N** = `NOT NULL`, **Y** = nullable.
- Each table section lists columns, constraints, indexes, the owning module, the creating migration, and the requirements it serves.
- The schema is owned by Flyway; Hibernate only validates it (`ddl-auto=validate`).

## 2. Table Index

| Table | Module | Kind | Created by | Requirements |
|-------|--------|------|------------|--------------|
| [`audit_log`](#audit_log) | audit | Append-only | `V202612061600__audit_create_audit_log.sql` | BR-15, NFR-29, NFR-30 |
| [`role`](#role) | auth | Reference | `V202612071000__auth_create_role.sql` | AS-22 |
| [`permission`](#permission) | auth | Reference | `V202612071010__auth_create_permission.sql` | AS-22, NFR-15 |
| [`role_permission`](#role_permission) | auth | Reference | `V202612071020__auth_create_role_permission.sql` | AS-22 |
| [`staff_user`](#staff_user) | auth | Mutable | `V202612071040__auth_create_staff_user.sql` | FR-ADM-13, NFR-13, NFR-19 |
| [`staff_session`](#staff_session) | auth | Security record | `V202612071050__auth_create_staff_session.sql` | NFR-14 |
| [`staff_refresh_token`](#staff_refresh_token) | auth | Security record | `V202612071055__auth_create_staff_refresh_token.sql` | NFR-14 |
| [`organization`](#organization) | organization | Mutable (tenant root) | `V202612071200` | FR-ADM-01, AS-02, AS-04 |
| [`organization_setting`](#organization_setting) | organization | Mutable | 3.2 | FR-ADM-16 |
| [`branch`](#branch) | organization | Mutable | 3.2 | FR-ADM-02 |
| [`branch_opening_hours`](#branch_opening_hours) | organization | Mutable | 3.2 | FR-ADM-02, AS-32 |
| [`staff_branch_assignment`](#staff_branch_assignment) | organization | Relation | 3.2 | FR-ADM-03, FR-BR-38, BR-14 |
| [`category`](#category) | catalog | Mutable | `V202612081000` | FR-ADM-05, OQ-08 |
| [`hsn_code`](#hsn_code) | catalog | Mutable | 3.3 | FR-ADM-06, ADR-006 |
| [`gst_rate`](#gst_rate) | catalog | Effective-dated | 3.3 | FR-ADM-06, ADR-006, AS-05 |
| [`product`](#product) | catalog | Mutable | 3.3 | FR-ADM-04 |
| [`product_allergen`](#product_allergen) | catalog | Relation | 3.3 | FR-ADM-04 |
| [`product_variant`](#product_variant) | catalog | Mutable | 3.3 | FR-ADM-04, OQ-09, OQ-19 |
| [`variant_price`](#variant_price) | catalog | Effective-dated | 3.3 | FR-ADM-06, ADR-014, OQ-01 |
| [`variant_cost`](#variant_cost) | catalog | Effective-dated (confidential) | 3.3 | FR-ADM-08, AS-25 |
| [`branch_variant_availability`](#branch_variant_availability) | catalog | Mutable | 3.3 | FR-BR-01, FR-BR-02 |
| [`product_image`](#product_image) | catalog | Insert/delete | 3.3 | FR-ADM-04, ADR-031 |
| [`inventory_batch`](#inventory_batch) | inventory | Mutable (quantities under row lock) | `V202612081100` | BR-01–03, BR-13, FR-BR-05, FR-BR-06 |
| [`inventory_batch_sequence`](#inventory_batch_sequence) | inventory | Technical counter | 3.4 | OQ-56 |
| [`stock_movement`](#stock_movement) | inventory | Append-only | 3.4 | BR-08, FR-BR-07, NFR-22, NFR-30 |
| [`stock_allocation`](#stock_allocation) | inventory | Mutable (status) | 3.5 | BR-04, BR-09, BR-10, ADR-011 |
| [`stock_allocation_item`](#stock_allocation_item) | inventory | Insert-only | 3.5 | OQ-15, AS-56 |
| [`shedlock`](#shedlock) | shared | Technical (job locks) | `V202612081200` | ADR-025, NFR-35 |
| [`stock_adjustment`](#stock_adjustment) | inventory | Mutable (status) | `V202612081210` | FR-BR-11, AS-54 |
| [`expiry_write_off`](#expiry_write_off) | inventory | Insert-only | 3.6 | FR-BR-13, BR-05 |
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
| `ck_audit_log_action_format` | Check | `REGEXP_LIKE(action, '^[A-Z][A-Z0-9_]*$', 'c')` (case-sensitive since `V202612071100`; the original `REGEXP` followed the case-insensitive collation and accepted lower case) |
| `ck_audit_log_entity_type_format` | Check | `REGEXP_LIKE(entity_type, '^[A-Z][A-Z0-9_]*$', 'c')` (case-sensitive since `V202612071100`) |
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

## 4. Module: auth (3.1)

> **Status:** Implemented (module 3.1, 07-Dec-2026). Decisions: [ADR-035](../02-system-design/design-decisions.md#adr-035--staff-accounts-are-owned-by-the-auth-module) – [ADR-043](../02-system-design/design-decisions.md#adr-043--audit-records-the-actors-role-explicit-actor-for-authentication-events). Security design: [authentication-and-authorization.md](../06-security/authentication-and-authorization.md).

### 4.1 ER diagram

```mermaid
erDiagram
    role ||--o{ role_permission : "grants"
    permission ||--o{ role_permission : "is granted by"
    role ||--o{ staff_user : "is held by"
    staff_user ||--o{ staff_session : "has"
    staff_session ||--o{ staff_refresh_token : "rotates through"
    organization |o--o{ staff_user : "employs (FK added in 3.2)"

    role {
        BIGINT id PK
        VARCHAR code UK "SUPER_ADMIN, ORG_ADMIN, ..."
        VARCHAR name
        VARCHAR scope "SYSTEM, ORGANIZATION, BRANCH"
    }
    permission {
        BIGINT id PK
        VARCHAR code UK "AUTH_PASSWORD_CHANGE_OWN, ..."
        VARCHAR module
    }
    role_permission {
        BIGINT id PK
        BIGINT role_id FK
        BIGINT permission_id FK
    }
    staff_user {
        BIGINT id PK
        BIGINT organization_id "NULL for SUPER_ADMIN"
        BIGINT role_id FK
        VARCHAR username UK
        VARCHAR full_name
        VARCHAR email UK "optional"
        VARCHAR password_hash
        BOOLEAN is_active
        BOOLEAN is_password_change_required
        INT failed_login_count
        DATETIME locked_until
    }
    staff_session {
        BIGINT id PK
        BIGINT staff_user_id FK
        DATETIME expires_at "absolute end"
        DATETIME revoked_at
        VARCHAR revoked_reason
    }
    staff_refresh_token {
        BIGINT id PK
        BIGINT staff_session_id FK
        CHAR token_hash UK "SHA-256 hex"
        DATETIME expires_at
        DATETIME used_at "set on rotation"
    }
    organization {
        BIGINT id PK "table created in 3.2"
    }
```

### 4.2 Table kinds introduced

| Kind | Standard columns | Tables |
|------|------------------|--------|
| **Reference** (new, ADR-036): seeded and changed **only by Flyway migrations**, never by the application | `id`, `code`, `created_at`, `created_by` (`SYSTEM`) | `role`, `permission`, `role_permission` (no `code`) |
| Mutable | `id`, `created_at`, `created_by`, `updated_at`, `updated_by`, `version` | `staff_user` |
| Append-mostly security records: rows are inserted, then only their revocation or use columns are set once | `id`, `created_at`, `created_by` | `staff_session`, `staff_refresh_token` |

### role

Fixed staff roles (AS-22). `CUSTOMER` is not a row: customers are a separate principal type (ADR-009) and get their own model in 3.9.

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `code` | `VARCHAR(30)` | N | – | `SUPER_ADMIN`, `ORG_ADMIN`, `BRANCH_MANAGER`, `BRANCH_STAFF`. Used in the access token `role` claim and in `audit_log.actor_role` |
| `name` | `VARCHAR(60)` | N | – | Display name, for example `Branch manager` |
| `scope` | `VARCHAR(20)` | N | – | Data scope of the role: `SYSTEM`, `ORGANIZATION` or `BRANCH` (roles doc §2) |
| `display_order` | `INT` | N | – | Order for lists; also the basis for "roles at or below" rules in 3.2 (FR-BR-38) |
| `created_at` | `DATETIME(6)` | N | – | UTC |
| `created_by` | `VARCHAR(64)` | N | – | `SYSTEM` (migration) |

| Constraint / index | Rule |
|--------------------|------|
| `pk_role` | `id` |
| `uk_role_code` | `code` unique |
| `ck_role_code_format` | `REGEXP_LIKE(code, '^[A-Z][A-Z0-9_]*$', 'c')` |
| `ck_role_scope` | `REGEXP_LIKE(scope, '^(SYSTEM\|ORGANIZATION\|BRANCH)$', 'c')` (case-sensitive since V202612071400, TD-20) |

Seed (migration): SUPER_ADMIN (SYSTEM, 1), ORG_ADMIN (ORGANIZATION, 2), BRANCH_MANAGER (BRANCH, 3), BRANCH_STAFF (BRANCH, 4).

### permission

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `code` | `VARCHAR(60)` | N | – | `<MODULE>_<RESOURCE>_<ACTION>`, for example `AUTH_PASSWORD_CHANGE_OWN`; equals the Spring authority name |
| `module` | `VARCHAR(30)` | N | – | Owning module, lower case (`auth`, `inventory`, …) |
| `description` | `VARCHAR(200)` | N | – | What the permission allows, in plain English |
| `created_at` | `DATETIME(6)` | N | – | UTC |
| `created_by` | `VARCHAR(64)` | N | – | `SYSTEM` |

| Constraint / index | Rule |
|--------------------|------|
| `pk_permission` | `id` |
| `uk_permission_code` | `code` unique |
| `ck_permission_code_format` | `REGEXP_LIKE(code, '^[A-Z][A-Z0-9_]*$', 'c')` |

Seed in 3.1: `AUTH_PROFILE_VIEW_OWN`, `AUTH_PASSWORD_CHANGE_OWN` ([permission-matrix.md](../06-security/permission-matrix.md)).

### role_permission

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `role_id` | `BIGINT` | N | – | → `role.id` |
| `permission_id` | `BIGINT` | N | – | → `permission.id` |
| `created_at` | `DATETIME(6)` | N | – | UTC |
| `created_by` | `VARCHAR(64)` | N | – | `SYSTEM` |

| Constraint / index | Rule |
|--------------------|------|
| `pk_role_permission` | `id` |
| `uk_role_permission_role_id_permission_id` | (`role_id`, `permission_id`) unique; also serves look-ups by role |
| `fk_role_permission_role_id` | → `role(id)` |
| `fk_role_permission_permission_id` | → `permission(id)` |
| `idx_role_permission_permission_id` | `permission_id` (foreign-key index) |

### staff_user

A staff account (ADR-009, ADR-035). Owned by the auth module; managed in 3.2 through `StaffAccountApi`.

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key; appears in actor keys as `STAFF:<id>` |
| `organization_id` | `BIGINT` | Y | – | Employer organization. **`NULL` only for SUPER_ADMIN** (application rule). Foreign key to `organization` added in 3.2 |
| `role_id` | `BIGINT` | N | – | → `role.id`; one role per staff user (ADR-036) |
| `username` | `VARCHAR(50)` | N | – | Login name (OQ-27). The application lower-cases it before saving and looking it up; the check constraint allows only lower case, and the case-insensitive collation (`utf8mb4_0900_ai_ci`) makes the unique key case-insensitive as well |
| `full_name` | `VARCHAR(150)` | N | – | Shown in the header and in audit views |
| `email` | `VARCHAR(254)` | Y | – | Optional contact address, stored lower case; not used for login in 3.1 |
| `password_hash` | `VARCHAR(100)` | N | – | `{bcrypt}$2a$12$…` (68 characters today; room for another algorithm). **Never returned, logged or audited** |
| `password_changed_at` | `DATETIME(6)` | N | – | Last password change (UTC) |
| `is_password_change_required` | `BOOLEAN` | N | `FALSE` | When true, only own-profile and own-password actions are allowed (ADR-039) |
| `is_active` | `BOOLEAN` | N | `TRUE` | Inactive accounts cannot log in; deactivation (3.2) also revokes sessions |
| `failed_login_count` | `INT` | N | `0` | Failures in the current window (ADR-040) |
| `last_failed_login_at` | `DATETIME(6)` | Y | – | Time of the latest failure; starts a new window when older than 15 minutes |
| `locked_until` | `DATETIME(6)` | Y | – | Account locked while `now < locked_until` |
| `last_login_at` | `DATETIME(6)` | Y | – | Last successful login |
| `created_at`, `created_by`, `updated_at`, `updated_by`, `version` | standard | N | – | Mutable-table columns. **Login bookkeeping (`failed_login_count`, `last_failed_login_at`, `locked_until`, `last_login_at`) is written with targeted `UPDATE`s that do not touch `version` or `updated_*`** (ADR-040) |

| Constraint / index | Rule |
|--------------------|------|
| `pk_staff_user` | `id` |
| `uk_staff_user_username` | `username` unique |
| `uk_staff_user_email` | `email` unique (several `NULL`s allowed) |
| `fk_staff_user_role_id` | → `role(id)` |
| `ck_staff_user_username_format` | `REGEXP_LIKE(username, '^[a-z0-9][a-z0-9._-]{2,49}$', 'c')` |
| `ck_staff_user_failed_login_count_non_negative` | `failed_login_count >= 0` |
| `idx_staff_user_role_id` | `role_id` (foreign-key index) |
| `idx_staff_user_organization_id` | `organization_id` (future foreign key; staff lists per organization in 3.2) |
| `fk_staff_user_organization_id` | **Planned in 3.2** → `organization(id)` |

### staff_session

One login on one device: the refresh token "family" (ADR-037).

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key; carried in the access token as `sid` |
| `staff_user_id` | `BIGINT` | N | – | → `staff_user.id` |
| `expires_at` | `DATETIME(6)` | N | – | Absolute end of the session: login time + configured lifetime (12 h, OQ-29) |
| `last_refreshed_at` | `DATETIME(6)` | Y | – | Last successful refresh |
| `revoked_at` | `DATETIME(6)` | Y | – | Set once when the session ends early |
| `revoked_reason` | `VARCHAR(30)` | Y | – | `LOGOUT`, `REUSE_DETECTED`, `PASSWORD_CHANGED`, `ACCOUNT_LOCKED` (lock reached on change-password), `ACCOUNT_DEACTIVATED` (3.2), `ROLE_CHANGED` (3.2), `ADMIN_REVOKED` (3.2) |
| `user_agent` | `VARCHAR(255)` | Y | – | Browser user-agent, truncated; helps staff recognise their sessions (OQ-35) |
| `client_ip` | `VARCHAR(45)` | Y | – | IP address at login (IPv4 or IPv6) (OQ-35) |
| `created_at` | `DATETIME(6)` | N | – | Login time (UTC) |
| `created_by` | `VARCHAR(64)` | N | – | `STAFF:<id>` of the account that logged in |

| Constraint / index | Rule |
|--------------------|------|
| `pk_staff_session` | `id` |
| `fk_staff_session_staff_user_id` | → `staff_user(id)` |
| `ck_staff_session_revoked_reason` | `revoked_reason IS NULL OR REGEXP_LIKE(revoked_reason, '^(LOGOUT\|REUSE_DETECTED\|PASSWORD_CHANGED\|ACCOUNT_LOCKED\|ACCOUNT_DEACTIVATED\|ROLE_CHANGED\|ADMIN_REVOKED)$', 'c')` (case-sensitive since V202612071400, TD-20) |
| `ck_staff_session_revocation_consistent` | `(revoked_at IS NULL) = (revoked_reason IS NULL)` |
| `idx_staff_session_staff_user_id_revoked_at` | (`staff_user_id`, `revoked_at`): "revoke all active sessions of user X" |
| `idx_staff_session_expires_at` | `expires_at`: clean-up job (3.6, TD-14) |

### staff_refresh_token

Every refresh token ever issued for a session. Only the hash is stored.

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `staff_session_id` | `BIGINT` | N | – | → `staff_session.id` |
| `token_hash` | `CHAR(64)` | N | – | Lower-case hex SHA-256 of the token. **The token itself is never stored or logged** |
| `expires_at` | `DATETIME(6)` | N | – | Equals the session's `expires_at` |
| `used_at` | `DATETIME(6)` | Y | – | Set when the token is rotated. Presenting a token whose `used_at` is set means **reuse** (ADR-037) |
| `created_at` | `DATETIME(6)` | N | – | Issue time (UTC) |
| `created_by` | `VARCHAR(64)` | N | – | `STAFF:<id>` |

| Constraint / index | Rule |
|--------------------|------|
| `pk_staff_refresh_token` | `id` |
| `uk_staff_refresh_token_token_hash` | `token_hash` unique: the look-up path on every refresh |
| `fk_staff_refresh_token_staff_session_id` | → `staff_session(id)` |
| `idx_staff_refresh_token_staff_session_id` | `staff_session_id` (foreign-key index) |
| `ck_staff_refresh_token_token_hash_format` | `REGEXP_LIKE(token_hash, '^[0-9a-f]{64}$', 'c')` |

**Notes for the auth tables**

- **Volume:** 50 staff (AS-30) × about 48 refreshes per 12-hour session gives roughly 2,400 token rows per day. A clean-up job deletes sessions and tokens 30 days after expiry (module 3.6, with ShedLock; TD-14).
- **Personal data:** `full_name`, `email`, `user_agent`, `client_ip`. Never written to logs; `client_ip` is kept only as long as the session row (OQ-35).
- **Foreign key behaviour:** no `ON DELETE CASCADE`. Staff accounts are deactivated, never deleted.

### 4.3 Change to an existing table: audit_log (3.1)

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `actor_role` | `VARCHAR(30)` | Y | – | Role code of the actor at the time of the action (NFR-29, ADR-043). `NULL` for `SYSTEM`, `ANONYMOUS` and rows written before 3.1 |

Added by a new migration (applied migrations are never edited). The actor key gains the value **`ANONYMOUS`** for failed logins.

---

## 5. Module: organization (3.2 – implemented)

> **Status:** Implemented 08-Dec-2026 (migrations `V202612071200` – `V202612071410`). Decisions: [ADR-044](../02-system-design/design-decisions.md#adr-044--organization-settings-as-typed-columns-in-one-row-per-organization) – [ADR-053](../02-system-design/design-decisions.md#adr-053--audit_log-stays-without-foreign-keys). Access model: [branch-access-control.md](../06-security/branch-access-control.md).

### 5.1 ER diagram

```mermaid
erDiagram
    organization ||--|| organization_setting : "has"
    organization ||--o{ branch : "operates"
    branch ||--|{ branch_opening_hours : "opens (7 rows)"
    organization ||--o{ staff_user : "employs (FK added in 3.2)"
    staff_user ||--o{ staff_branch_assignment : "works in"
    branch ||--o{ staff_branch_assignment : "is staffed by"
    role ||--o{ staff_user : "is held by"

    organization {
        BIGINT id PK
        VARCHAR legal_name
        VARCHAR display_name
        CHAR gstin UK "15 chars, state 33"
        CHAR state_code "33 = Tamil Nadu"
        BOOLEAN is_active
    }
    organization_setting {
        BIGINT id PK
        BIGINT organization_id UK, FK
        INT adjustment_approval_qty_threshold "5"
        DECIMAL adjustment_approval_value_threshold "500.00"
        INT checkout_reservation_minutes "15"
        INT online_sale_cutoff_minutes "120"
        VARCHAR no_show_refund_policy "FULL_REFUND"
        DECIMAL no_show_refund_percent "only for PARTIAL_REFUND"
    }
    branch {
        BIGINT id PK
        BIGINT organization_id FK
        CHAR code "ANN, unique per org, immutable"
        VARCHAR name
        BOOLEAN has_pickup
        BOOLEAN has_delivery
        BOOLEAN is_active
    }
    branch_opening_hours {
        BIGINT id PK
        BIGINT branch_id FK
        TINYINT day_of_week "1 = Monday"
        TIME opens_at "IST"
        TIME closes_at "IST"
        BOOLEAN is_closed
    }
    staff_branch_assignment {
        BIGINT id PK
        BIGINT organization_id "composite FKs"
        BIGINT staff_user_id FK
        BIGINT branch_id FK
    }
    staff_user {
        BIGINT id PK
        BIGINT organization_id FK
        DATETIME temporary_password_expires_at "new in 3.2"
    }
    role {
        BIGINT id PK
        VARCHAR code UK
    }
```

### organization

A bakery business (tenant). One in the MVP (AS-02), but every query is organization-scoped (NFR-34, ADR-049).

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `legal_name` | `VARCHAR(200)` | N | – | Registered legal name, printed on invoices |
| `display_name` | `VARCHAR(150)` | N | – | Trading name shown in the app, for example `Chennai Delights Bakery` |
| `gstin` | `CHAR(15)` | N | – | GST identification number (AS-04: one GSTIN, Tamil Nadu). Format and check digit validated by the application |
| `state_code` | `CHAR(2)` | N | `'33'` | GST state code; `33` = Tamil Nadu (AS-03). Must equal the first two characters of `gstin` |
| `state_name` | `VARCHAR(50)` | N | `'Tamil Nadu'` | Printed with the address |
| `address_line1` | `VARCHAR(150)` | N | – | Registered address |
| `address_line2` | `VARCHAR(150)` | Y | – | |
| `city` | `VARCHAR(80)` | N | – | |
| `pincode` | `CHAR(6)` | N | – | Indian PIN code, six digits |
| `phone` | `VARCHAR(15)` | N | – | E.164, for example `+914423456789` |
| `email` | `VARCHAR(254)` | N | – | Contact email, lower case |
| `is_active` | `BOOLEAN` | N | `TRUE` | Inactive organizations: staff cannot log in or refresh (ADR-050, OQ-46) |
| `created_at`, `created_by`, `updated_at`, `updated_by`, `version` | standard | N | – | Mutable-table columns |

| Constraint / index | Rule |
|--------------------|------|
| `pk_organization` | `id` |
| `uk_organization_gstin` | `gstin` unique (one GSTIN belongs to one business) |
| `ck_organization_gstin_format` | `REGEXP_LIKE(gstin, '^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$', 'c')` |
| `ck_organization_gstin_state` | `LEFT(gstin, 2) = state_code` |
| `ck_organization_state_code` | `REGEXP_LIKE(state_code, '^[0-9]{2}$', 'c')` |
| `ck_organization_pincode` | `REGEXP_LIKE(pincode, '^[1-9][0-9]{5}$', 'c')` |

Note: the organization table itself has no `organization_id` (it is the tenant root, coding-conventions §4.2).

### organization_setting

Exactly one row per organization, created with it (ADR-044). Read by later modules through `OrganizationSettingsApi`.

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | → `organization.id`; one row per organization |
| `adjustment_approval_qty_threshold` | `INT` | N | `5` | Stock adjustments (increase or decrease) **above** this many units need manager approval (AS-54, OQ-13, OQ-23). Used from 3.6 |
| `adjustment_approval_value_threshold` | `DECIMAL(12,2)` | N | `500.00` | … or above this value in ₹ (at standard unit cost). Used from 3.6 |
| `checkout_reservation_minutes` | `INT` | N | `15` | How long checkout holds stock before payment (AS-13, OQ-10). Used from 3.10 |
| `online_sale_cutoff_minutes` | `INT` | N | `120` | A batch is not offered online if it expires within this many minutes (AS-27). Used from 3.9 |
| `no_show_refund_policy` | `VARCHAR(30)` | N | `'FULL_REFUND'` | `FULL_REFUND`, `PARTIAL_REFUND` or `NO_REFUND` (AS-32, OQ-04; MVP default full refund). Used from 3.11 |
| `no_show_refund_percent` | `DECIMAL(5,2)` | Y | – | Percentage refunded; **required for and only for** `PARTIAL_REFUND` |
| `near_expiry_hours` | `INT` | N | `4` | Batches expiring within this many hours are "near expiry" in alerts (OQ-63, ADR-068); 1 – 72. Added in 3.6 |
| `created_at`, `created_by`, `updated_at`, `updated_by`, `version` | standard | N | – | `version` gives optimistic locking for concurrent admin edits |

| Constraint / index | Rule |
|--------------------|------|
| `pk_organization_setting` | `id` |
| `uk_organization_setting_organization_id` | `organization_id` unique |
| `fk_organization_setting_organization_id` | → `organization(id)` |
| `ck_organization_setting_qty_threshold` | `adjustment_approval_qty_threshold BETWEEN 0 AND 10000` |
| `ck_organization_setting_value_threshold` | `adjustment_approval_value_threshold BETWEEN 0 AND 1000000` |
| `ck_organization_setting_reservation_minutes` | `checkout_reservation_minutes BETWEEN 5 AND 60` |
| `ck_organization_setting_online_cutoff` | `online_sale_cutoff_minutes BETWEEN 0 AND 1440` |
| `ck_organization_setting_near_expiry_hours` | `near_expiry_hours BETWEEN 1 AND 72` (3.6) |
| `ck_organization_setting_no_show_policy` | `REGEXP_LIKE(no_show_refund_policy, '^(FULL_REFUND\|PARTIAL_REFUND\|NO_REFUND)$', 'c')` (case-sensitive; `IN (…)` would accept `full_refund` under the default collation) |
| `ck_organization_setting_no_show_percent` | `REGEXP_LIKE(no_show_refund_policy, '^PARTIAL_REFUND$', 'c') = (no_show_refund_percent IS NOT NULL) AND (no_show_refund_percent IS NULL OR no_show_refund_percent > 0 AND no_show_refund_percent < 100)` (case-sensitive since V202612071410) |

### branch

A shop of the organization. Never hard-deleted (deactivated).

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | → `organization.id` |
| `code` | `CHAR(3)` | N | – | Three capital letters, for example `ANN`. Prefix of invoice and credit note numbers (ADR-010). **Unique per organization including inactive branches, never reused, immutable** (ADR-045) |
| `name` | `VARCHAR(100)` | N | – | For example `Anna Nagar` (also a blocked password word, ADR-050) |
| `address_line1` | `VARCHAR(150)` | N | – | |
| `address_line2` | `VARCHAR(150)` | Y | – | |
| `city` | `VARCHAR(80)` | N | – | |
| `pincode` | `CHAR(6)` | N | – | |
| `phone` | `VARCHAR(15)` | N | – | E.164 |
| `has_pickup` | `BOOLEAN` | N | `TRUE` | Offers online orders for pickup (FR-ADM-02) |
| `has_delivery` | `BOOLEAN` | N | `FALSE` | Delivery is not in the MVP (OS-05/06); kept for later |
| `is_active` | `BOOLEAN` | N | `TRUE` | Inactive branches: no access for branch roles; no new business (later modules) |
| `created_at`, `created_by`, `updated_at`, `updated_by`, `version` | standard | N | – | |

| Constraint / index | Rule |
|--------------------|------|
| `pk_branch` | `id` |
| `uk_branch_organization_id_code` | (`organization_id`, `code`) unique |
| `uk_branch_organization_id_name` | (`organization_id`, `name`) unique |
| `uk_branch_organization_id_id` | (`organization_id`, `id`) unique – target of composite foreign keys (ADR-049) |
| `fk_branch_organization_id` | → `organization(id)` |
| `ck_branch_code_format` | `REGEXP_LIKE(code, '^[A-Z]{3}$', 'c')` |
| `ck_branch_pincode` | `REGEXP_LIKE(pincode, '^[1-9][0-9]{5}$', 'c')` |

### branch_opening_hours

Weekly schedule (ADR-046): exactly seven rows per branch, created with the branch and updated in place.

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `branch_id` | `BIGINT` | N | – | → `branch.id` |
| `day_of_week` | `TINYINT` | N | – | ISO day: 1 = Monday … 7 = Sunday |
| `is_closed` | `BOOLEAN` | N | `FALSE` | Closed all day |
| `opens_at` | `TIME` | Y | – | Local IST time; `NULL` when closed |
| `closes_at` | `TIME` | Y | – | Local IST time, after `opens_at` (no overnight opening); `NULL` when closed. No-show cancellation runs at this time (AS-32) |
| `created_at`, `created_by`, `updated_at`, `updated_by`, `version` | standard | N | – | |

| Constraint / index | Rule |
|--------------------|------|
| `pk_branch_opening_hours` | `id` |
| `uk_branch_opening_hours_branch_id_day_of_week` | (`branch_id`, `day_of_week`) unique |
| `fk_branch_opening_hours_branch_id` | → `branch(id)` |
| `ck_branch_opening_hours_day` | `day_of_week BETWEEN 1 AND 7` |
| `ck_branch_opening_hours_times` | `(is_closed AND opens_at IS NULL AND closes_at IS NULL) OR (NOT is_closed AND opens_at IS NOT NULL AND closes_at IS NOT NULL AND opens_at < closes_at)` |

### staff_branch_assignment

Which branches a staff member works in (the brief's "user_branch_mapping"). One role per staff user applies to all assigned branches (OQ-28). Rows are deleted on unassignment; the history is in `audit_log`.

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | Same organization as staff and branch; enforced by composite foreign keys |
| `staff_user_id` | `BIGINT` | N | – | → `staff_user.id` |
| `branch_id` | `BIGINT` | N | – | → `branch.id` |
| `created_at` | `DATETIME(6)` | N | – | UTC |
| `created_by` | `VARCHAR(64)` | N | – | Actor key |

| Constraint / index | Rule |
|--------------------|------|
| `pk_staff_branch_assignment` | `id` |
| `uk_staff_branch_assignment_staff_user_id_branch_id` | (`staff_user_id`, `branch_id`) unique |
| `fk_staff_branch_assignment_org_staff` | (`organization_id`, `staff_user_id`) → `staff_user(organization_id, id)` |
| `fk_staff_branch_assignment_org_branch` | (`organization_id`, `branch_id`) → `branch(organization_id, id)` |
| `idx_staff_branch_assignment_branch_id` | `branch_id` – "who works in this branch" |
| `idx_staff_branch_assignment_org_staff` / `_org_branch` | indexes backing the composite foreign keys |

### 5.2 Changes to existing tables (3.2)

| Table | Change | Reason |
|-------|--------|--------|
| `staff_user` | Add `fk_staff_user_organization_id` → `organization(id)` | Planned in ADR-035 |
| `staff_user` | Add unique key `uk_staff_user_organization_id_id` (`organization_id`, `id`) | Target of the composite foreign key from `staff_branch_assignment` |
| `staff_user` | Add `temporary_password_expires_at DATETIME(6) NULL` | ADR-051: temporary passwords expire after 72 hours |
| `audit_log` | **No change** – no foreign keys | ADR-053 (closes TD-04) |
| `staff_session.revoked_reason` | Already allows `ACCOUNT_DEACTIVATED`, `ROLE_CHANGED`, `ADMIN_REVOKED` | Used from 3.2 |

### 5.3 Data volumes (AS-30)

1 organization, up to 10 branches (70 opening-hours rows), 50 staff, about 60 assignments. No partitioning or special indexing needed.

---

## 6. Module: catalog (3.3)

> **Status:** Implemented 08-Dec-2026 (migrations `V202612081000` – `V202612081050`). Decisions: [ADR-055](../02-system-design/design-decisions.md#adr-055--catalog-model-products-variants-hsn-codes-allergens) – [ADR-061](../02-system-design/design-decisions.md#adr-061--schema-ready-for-branch-price-overrides-not-implemented). API: [catalog-api.md](../04-api-documentation/catalog-api.md).

### 6.1 ER diagram

```mermaid
erDiagram
    organization ||--o{ category : "owns"
    organization ||--o{ hsn_code : "maintains"
    hsn_code ||--|{ gst_rate : "rate history"
    category ||--o{ product : "groups"
    hsn_code ||--o{ product : "taxes"
    product ||--|{ product_variant : "sold as"
    product ||--o{ product_allergen : "contains"
    product ||--o{ product_image : "shown with"
    product_variant ||--o{ variant_price : "price history"
    product_variant ||--o{ variant_cost : "cost history"
    product_variant ||--o{ branch_variant_availability : "offered at"
    branch ||--o{ branch_variant_availability : "offers"
```

### 6.2 Effective-dated periods (ADR-056)

`variant_price`, `variant_cost` and `gst_rate` hold **half-open periods** `[effective_from, effective_to)`; `effective_to` `NULL` = open-ended. For one parent (variant or HSN code) the periods form one **contiguous timeline without overlaps**: a new period starts strictly after the start of the latest one, closes it (`effective_to` = new start) and becomes the open period. Started periods are never edited or deleted; only the **last** period may be cancelled **before it starts**, which reopens the previous one. Writers lock the parent row first (`SELECT … FOR UPDATE`), so concurrent changes are serialised; `(parent, effective_from)` is unique and `effective_to > effective_from` is checked as a database backstop.

| Table | `effective_from` / `effective_to` type | Lookup key | Earliest allowed start |
|-------|----------------------------------------|------------|------------------------|
| `variant_price`, `variant_cost` | `DATETIME(6)` UTC instants | the instant of the sale or event | now (owner decision OQ-52) |
| `gst_rate` | `DATE` (IST business days) | the IST business date of the sale (ADR-005, ADR-006) | today in IST |

### category

Product groups of the organization (FR-ADM-05, OQ-08). Branches only choose visibility and order (FR-BR-04, post-MVP).

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | → `organization.id` |
| `name` | `VARCHAR(100)` | N | – | For example `Cakes`; unique in the organization |
| `description` | `VARCHAR(500)` | Y | – | |
| `display_order` | `INT` | N | `0` | Order in lists (ascending); set by reordering |
| `is_active` | `BOOLEAN` | N | `TRUE` | Inactive categories cannot receive new products |
| standard mutable columns | | | | `created_*`, `updated_*`, `version` |

Constraints: `uk_category_organization_id_name`, `uk_category_organization_id_id`, `fk_category_organization_id`, `ck_category_display_order` (`>= 0`).

### hsn_code

HSN codes the organization uses (ADR-006, AS-05). BakeFlow stores what the admin configures; it does not decide tax law.

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | → `organization.id` |
| `code` | `VARCHAR(8)` | N | – | 4, 6 or 8 digits; unique in the organization; immutable |
| `description` | `VARCHAR(200)` | N | – | |
| standard mutable columns | | | | |

Constraints: `uk_hsn_code_organization_id_code`, `uk_hsn_code_organization_id_id`, `fk_hsn_code_organization_id`, `ck_hsn_code_code_format` (`REGEXP_LIKE(code, '^([0-9]{4}|[0-9]{6}|[0-9]{8})$', 'c')`).

### gst_rate

GST rate history per HSN code (ADR-006). The rate is the **total** GST percentage; the CGST/SGST split is calculated at billing (3.8).

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | Same as the HSN code's (composite FK) |
| `hsn_code_id` | `BIGINT` | N | – | → `hsn_code.id` |
| `rate` | `DECIMAL(5,2)` | N | – | Percent, `0.00` – `99.99` (ADR-004) |
| `effective_from` | `DATE` | N | – | First IST business day the rate applies |
| `effective_to` | `DATE` | Y | – | First day it no longer applies (exclusive); `NULL` = open |
| standard mutable columns | | | | |

Constraints: `uk_gst_rate_hsn_code_id_effective_from`, `fk_gst_rate_org_hsn_code` (`(organization_id, hsn_code_id)` → `hsn_code(organization_id, id)`), `ck_gst_rate_rate` (`rate >= 0 AND rate < 100`), `ck_gst_rate_period` (`effective_to IS NULL OR effective_to > effective_from`).

### product

A product of the organization (FR-ADM-04). Every sellable item is a **variant** (OQ-09, AS-51).

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | → `organization.id` |
| `category_id` | `BIGINT` | N | – | → `category` (same organization) |
| `hsn_code_id` | `BIGINT` | N | – | → `hsn_code` (same organization); all variants share it (ADR-055) |
| `name` | `VARCHAR(150)` | N | – | Unique in the organization, for example `Black Forest Cake` |
| `description` | `VARCHAR(2000)` | Y | – | |
| `food_type` | `VARCHAR(10)` | N | – | `VEG`, `EGG` or `NON_VEG` (FSSAI veg/non-veg marking; `EGG` = eggetarian) |
| `storage_type` | `VARCHAR(10)` | N | `'AMBIENT'` | `AMBIENT`, `CHILLED` or `FROZEN` |
| `default_shelf_life_hours` | `INT` | N | – | 1 – 8,760; suggests batch expiry in 3.4 |
| `is_active` | `BOOLEAN` | N | `TRUE` | Inactive products are not sold anywhere |
| standard mutable columns | | | | |

Constraints: `uk_product_organization_id_name`, `uk_product_organization_id_id`, `fk_product_org_category`, `fk_product_org_hsn_code` (composite), `ck_product_food_type`, `ck_product_storage_type` (case-sensitive `REGEXP_LIKE`), `ck_product_shelf_life` (`BETWEEN 1 AND 8760`).

### product_allergen

Allergens declared for a product (FSSAI labelling list; case-sensitive codes). Replaced as a set on product update.

| Column | Type | Null | Description |
|--------|------|------|-------------|
| `product_id` | `BIGINT` | N | → `product.id` (PK part 1) |
| `allergen` | `VARCHAR(20)` | N | `GLUTEN`, `CRUSTACEANS`, `MILK`, `EGG`, `FISH`, `PEANUTS`, `TREE_NUTS`, `SOY`, `SULPHITES`, `SESAME` (PK part 2) |

### product_variant

A sellable item (OQ-09): for example `Black Forest Cake – 500 g`. Whole units only (OQ-19).

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | Same as the product's (composite FK) |
| `product_id` | `BIGINT` | N | – | → `product.id` |
| `sku` | `VARCHAR(40)` | N | – | Upper case, unique in the organization, immutable; for example `CAKE-BF-500` |
| `name` | `VARCHAR(100)` | N | – | Unique within the product, for example `500 g` |
| `display_order` | `INT` | N | `0` | |
| `is_active` | `BOOLEAN` | N | `TRUE` | |
| standard mutable columns | | | | |

Constraints: `uk_product_variant_organization_id_sku`, `uk_product_variant_product_id_name`, `uk_product_variant_organization_id_id`, `fk_product_variant_org_product`, `ck_product_variant_sku_format` (`REGEXP_LIKE(sku, '^[A-Z0-9][A-Z0-9-]{1,39}$', 'c')`).

### variant_price

GST-inclusive selling price history (FR-ADM-06, OQ-01, ADR-014). Never changed by discounts.

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | Same as the variant's |
| `variant_id` | `BIGINT` | N | – | → `product_variant.id` |
| `branch_id` | `BIGINT` | Y | – | **Reserved for branch overrides (OQ-07, post-MVP); always `NULL` now** (ADR-061) |
| `amount` | `DECIMAL(12,2)` | N | – | ₹, GST-inclusive, `> 0`; paise allowed (OQ-54) |
| `effective_from` | `DATETIME(6)` | N | – | UTC instant |
| `effective_to` | `DATETIME(6)` | Y | – | Exclusive; `NULL` = open |
| standard mutable columns | | | | |

Constraints: `uk_variant_price_variant_id_effective_from`, `fk_variant_price_org_variant`, `ck_variant_price_amount` (`> 0`), `ck_variant_price_period`, `ck_variant_price_no_branch_override` (`branch_id IS NULL`; dropped when OQ-07 is built).

### variant_cost

Standard unit cost history (FR-ADM-08, AS-25). **Confidential:** only roles with `CATALOG_COST_VIEW` can read it (ADR-057).

Same columns as `variant_price` without `branch_id`; `amount >= 0`. Constraints `uk_variant_cost_variant_id_effective_from`, `fk_variant_cost_org_variant`, `ck_variant_cost_amount`, `ck_variant_cost_period`.

### branch_variant_availability

Which variants a branch sells (FR-BR-02). A missing row means "not available".

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | Composite FKs to branch and variant |
| `branch_id` | `BIGINT` | N | – | → `branch.id` |
| `variant_id` | `BIGINT` | N | – | → `product_variant.id` |
| `available_pos` | `BOOLEAN` | N | `FALSE` | Sold at the counter |
| `available_online` | `BOOLEAN` | N | `FALSE` | Offered online (MVP-B) |
| `low_stock_threshold` | `INT` | N | `0` | Units; used for low-stock alerts from 3.4/3.6 |
| standard mutable columns | | | | |

Constraints: `uk_branch_variant_availability_branch_id_variant_id`, `fk_branch_variant_availability_org_branch` (→ `branch(organization_id, id)`), `fk_branch_variant_availability_org_variant` (→ `product_variant(organization_id, id)`), `ck_branch_variant_availability_threshold` (`BETWEEN 0 AND 100000`).

### product_image

Image metadata; the file lives in `FileStorage` (ADR-031, ADR-059). Insert or delete only.

| Column | Type | Null | Description |
|--------|------|------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | Primary key |
| `organization_id` | `BIGINT` | N | Same as the product's |
| `product_id` | `BIGINT` | N | → `product.id` |
| `storage_key` | `VARCHAR(64)` | N | Random server-generated key, for example `5f0c…e2.jpg`; unique; the public URL part |
| `content_type` | `VARCHAR(20)` | N | `image/jpeg` or `image/png` (detected from content) |
| `size_bytes` | `INT` | N | After re-encoding |
| `width`, `height` | `INT` | N | Pixels |
| `display_order` | `INT` | N | `0` = main image |
| `created_at`, `created_by` | | N | |

Constraints: `uk_product_image_storage_key`, `fk_product_image_org_product`, `ck_product_image_content_type`, `ck_product_image_storage_key` (`^[0-9a-f]{32}\.(jpg|png)$`).

---

## 7. Module: inventory (3.4 – 3.5)

> **Status:** Implemented 08/09-Dec-2026 (migrations `V202612081100` – `V202612081130`; 3.6: `V202612081200` – `V202612081225`). Decisions: [ADR-062](../02-system-design/design-decisions.md#adr-062--inventory-batch-model-quantity-identity-statuses-fixed-dates-server-batch-numbers) – [ADR-065](../02-system-design/design-decisions.md#adr-065--inventoryapi-allocation-idempotency-per-reference-reservations). API: [inventory-api.md](../04-api-documentation/inventory-api.md).

### 7.1 ER diagram

```mermaid
erDiagram
    branch ||--o{ inventory_batch : "holds"
    product_variant ||--o{ inventory_batch : "stocked as"
    inventory_batch ||--|{ stock_movement : "history"
    branch ||--o{ inventory_batch_sequence : "numbers batches per day"
    stock_allocation ||--|{ stock_allocation_item : "takes"
    inventory_batch ||--o{ stock_allocation_item : "taken from"
```

### 7.2 Quantity identity (ADR-062, ADR-063)

For every batch, and for the deltas of every ledger row:

`received + adjusted = available + reserved + sold + wasted + transferred_out`

| Movement type | received | available | reserved | sold | wasted | adjusted | transferred_out | Module |
|---------------|:-:|:-:|:-:|:-:|:-:|:-:|:-:|--------|
| `RECEIPT_IN` / `PRODUCTION_IN` / `TRANSFER_IN` | +q | +q | | | | | | 3.4 / 3.7 / 3.14 |
| `RESERVE` | | −q | +q | | | | | 3.5 |
| `RESERVATION_RELEASE` | | +q | −q | | | | | 3.5 |
| `SALE_OUT` (counter) | | −q | | +q | | | | 3.5 |
| `RESERVED_SALE_OUT` (online handover) | | | −q | +q | | | | 3.5 |
| `ADJUSTMENT_IN` / `ADJUSTMENT_OUT` | | ±q | | | | ±q | | 3.6 |
| `WASTAGE_OUT` / `EXPIRY_WRITE_OFF` | | −q | | | +q | | | 3.13 / 3.6 |
| `TRANSFER_OUT` | | −q | | | | | +q | 3.14 |

### inventory_batch

| Column | Type | Null | Default | Description |
|--------|------|------|---------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | – | Primary key |
| `organization_id` | `BIGINT` | N | – | Composite FKs to branch and variant (ADR-049) |
| `branch_id` | `BIGINT` | N | – | → `branch.id` (BR-01) |
| `variant_id` | `BIGINT` | N | – | → `product_variant.id` |
| `batch_number` | `VARCHAR(16)` | N | – | `TNG-261208-0003` (ADR-062); unique per branch; immutable |
| `source` | `VARCHAR(20)` | N | – | `RECEIPT` (3.4), `PRODUCTION` (3.7), `TRANSFER_IN` (3.14) |
| `supplier_lot` | `VARCHAR(60)` | Y | – | Supplier's lot number for bought-in goods (optional) |
| `manufactured_at` | `DATETIME(6)` | N | – | UTC; immutable (OQ-57) |
| `expires_at` | `DATETIME(6)` | N | – | UTC; `> manufactured_at`; immutable (OQ-57) |
| `qty_received` | `INT` | N | – | Units received or produced; `> 0` |
| `qty_available` | `INT` | N | – | Free units; `>= 0` (BR-13) |
| `qty_reserved` | `INT` | N | `0` | Units held by online reservations; `>= 0` |
| `qty_sold` | `INT` | N | `0` | `>= 0` |
| `qty_wasted` | `INT` | N | `0` | Wastage and expiry write-offs; `>= 0` |
| `qty_adjusted` | `INT` | N | `0` | Signed net of adjustments (3.6) |
| `qty_transferred_out` | `INT` | N | `0` | `>= 0` (3.14) |
| `status` | `VARCHAR(20)` | N | `ACTIVE` | `ACTIVE`, `DEPLETED`, `EXPIRED`, `BLOCKED` (ADR-062) |
| standard mutable columns | | | | `version` = optimistic lock (ADR-008) |

Constraints: `uk_inventory_batch_branch_id_batch_number`, `uk_inventory_batch_organization_id_id`, `fk_inventory_batch_org_branch` (→ `branch(organization_id, id)`), `fk_inventory_batch_org_variant` (→ `product_variant(organization_id, id)`), `ck_inventory_batch_number_format` (`^[A-Z]{3}-[0-9]{6}-[0-9]{4}$`), `ck_inventory_batch_source`, `ck_inventory_batch_status`, `ck_inventory_batch_supplier_lot`, `ck_inventory_batch_dates` (`expires_at > manufactured_at`), `ck_inventory_batch_quantities` (all ≥ 0 except adjusted; received > 0), `ck_inventory_batch_identity`, `ck_inventory_batch_depleted_empty` (`DEPLETED` ⇒ available = reserved = 0). Indexes: `idx_inventory_batch_fefo (organization_id, branch_id, variant_id, expires_at)` (non-locking candidate read of an allocation; rows are then locked by primary key, ADR-064), `idx_inventory_batch_expiry (organization_id, branch_id, expires_at)` (expiring list).

### inventory_batch_sequence

Daily batch-number counter per branch (ADR-062). Technical table: no standard columns.

| Column | Type | Null | Description |
|--------|------|------|-------------|
| `organization_id` | `BIGINT` | N | With `branch_id`, FK → `branch(organization_id, id)` |
| `branch_id` | `BIGINT` | N | Part of the primary key |
| `business_date` | `DATE` | N | IST date; part of the primary key |
| `last_number` | `INT` | N | Last number issued, `1 – 9999` |

### stock_movement

The append-only ledger (ADR-015, ADR-063). Never updated or deleted.

| Column | Type | Null | Description |
|--------|------|------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | Primary key; also the order of events per batch |
| `organization_id`, `branch_id`, `variant_id` | `BIGINT` | N | Copied from the batch (filters without joins) |
| `batch_id` | `BIGINT` | N | → `inventory_batch(organization_id, id)` |
| `movement_type` | `VARCHAR(30)` | N | See §7.2 |
| `quantity` | `INT` | N | Units moved, `> 0` |
| `received_delta`, `available_delta`, `reserved_delta`, `sold_delta`, `wasted_delta`, `adjusted_delta`, `transferred_out_delta` | `INT` | N | Signed changes of the batch columns; identity checked per row |
| `available_after`, `reserved_after` | `INT` | N | Batch values after the change, `>= 0` |
| `reference_type` | `VARCHAR(30)` | N | For example `STOCK_RECEIPT`, `INVOICE`, `ONLINE_ORDER` (`^[A-Z][A-Z_]{1,29}$`) |
| `reference_id` | `VARCHAR(64)` | N | Document ID or number |
| `correlation_id` | `VARCHAR(64)` | Y | Request correlation ID (NFR-45); `NULL` for jobs |
| `created_at` | `DATETIME(6)` | N | UTC |
| `created_by` | `VARCHAR(64)` | N | Actor key (ADR-043), for example `STAFF:12`, `SYSTEM` |
| `actor_role` | `VARCHAR(30)` | Y | Role at that moment |

Constraints: `fk_stock_movement_org_batch`, `fk_stock_movement_org_branch`, `ck_stock_movement_type`, `ck_stock_movement_quantity`, `ck_stock_movement_identity`, `ck_stock_movement_after` (≥ 0), `ck_stock_movement_reference_type`. Indexes: `(batch_id, id)`, `(organization_id, branch_id, created_at)`, `(organization_id, branch_id, variant_id, created_at)`, `(organization_id, reference_type, reference_id)`.

### stock_allocation

One allocation or reservation per reference (ADR-065).

| Column | Type | Null | Description |
|--------|------|------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | Primary key |
| `organization_id`, `branch_id` | `BIGINT` | N | FK → `branch(organization_id, id)` |
| `purpose` | `VARCHAR(10)` | N | `COUNTER` or `ONLINE` |
| `reference_type`, `reference_id` | `VARCHAR(30)`, `VARCHAR(64)` | N | Caller's document; unique per organization |
| `request_hash` | `CHAR(64)` | N | SHA-256 (hex) of the canonical request; a replay must match |
| `total_quantity` | `INT` | N | Units of all lines (`> 0`); release/consume check the unlocked item read against it (ADR-064) |
| `status` | `VARCHAR(10)` | N | `SOLD` (COUNTER); `RESERVED`, `RELEASED`, `CONSUMED` (ONLINE) |
| `expires_at` | `DATETIME(6)` | Y | Reservation expiry (ONLINE only) |
| `release_reason` | `VARCHAR(20)` | Y | `CANCELLED`, `PAYMENT_FAILED`, `EXPIRED`, `NO_SHOW`, `OTHER` when released |
| `closed_at` | `DATETIME(6)` | Y | When released or consumed |
| standard mutable columns | | | |

Constraints: `uk_stock_allocation_reference (organization_id, reference_type, reference_id)`, `uk_stock_allocation_organization_id_id`, `fk_stock_allocation_org_branch`, `ck_stock_allocation_purpose_status` (COUNTER ⇒ SOLD without expiry; ONLINE ⇒ RESERVED/RELEASED/CONSUMED with expiry), `ck_stock_allocation_release_reason` (only when RELEASED), `ck_stock_allocation_hash`, `ck_stock_allocation_total_quantity`. Index `(status, expires_at)` for the release job.

### stock_allocation_item

Which batches each request line drew from (OQ-15: invoice lines split per batch). Insert-only.

| Column | Type | Null | Description |
|--------|------|------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | Primary key |
| `organization_id` | `BIGINT` | N | Composite FKs |
| `allocation_id` | `BIGINT` | N | → `stock_allocation(organization_id, id)` |
| `line_no` | `INT` | N | Index of the request line (0-based) |
| `variant_id` | `BIGINT` | N | Requested variant |
| `batch_id` | `BIGINT` | N | → `inventory_batch(organization_id, id)` |
| `batch_number`, `batch_expires_at` | `VARCHAR(16)`, `DATETIME(6)` | N | Copied from the batch, so a replayed result needs no other table |
| `quantity` | `INT` | N | `> 0` |

Constraints: `uk_stock_allocation_item_line_batch (allocation_id, line_no, batch_id)`, FKs as above, `ck_stock_allocation_item_quantity`.

### stock_adjustment

One requested correction of a batch (ADR-066). Applied adjustments write `ADJUSTMENT_IN`/`ADJUSTMENT_OUT` with reference `STOCK_ADJUSTMENT`/`<id>`.

| Column | Type | Null | Description |
|--------|------|------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | Primary key |
| `organization_id`, `branch_id` | `BIGINT` | N | Composite FKs |
| `batch_id` | `BIGINT` | N | → `inventory_batch(organization_id, id)` |
| `variant_id` | `BIGINT` | N | Copied from the batch |
| `direction` | `VARCHAR(10)` | N | `INCREASE` or `DECREASE` |
| `quantity` | `INT` | N | 1 – 10,000 units |
| `reason` | `VARCHAR(30)` | N | `COUNT_CORRECTION`, `FOUND_STOCK` (increase only), `RECEIPT_CORRECTION`, `QUALITY_HOLD` (decrease only), `OTHER` |
| `comment` | `VARCHAR(500)` | N | Mandatory explanation (3 – 500 characters) |
| `status` | `VARCHAR(10)` | N | `APPLIED`, `PENDING`, `REJECTED`, `CANCELLED`, `EXPIRED` |
| `requires_approval` | `BOOLEAN` | N | Above a threshold at request time |
| `approval_reason` | `VARCHAR(10)` | Y | `QUANTITY`, `VALUE`, `NO_COST` (confidential: shown only with `CATALOG_COST_VIEW`) |
| `unit_cost`, `value_at_cost` | `DECIMAL(12,2)` | Y | Standard cost at request time and quantity × cost (confidential, ADR-057); `NULL` without a cost |
| `expires_at` | `DATETIME(6)` | Y | Pending until (created + 48 h, OQ-62); only for approval-requiring adjustments |
| `decided_by`, `decided_at`, `decision_comment` | `VARCHAR(64)`, `DATETIME(6)`, `VARCHAR(500)` | Y | Approver or rejecter (or `SYSTEM` for expiry), when, and why |
| `applied_at` | `DATETIME(6)` | Y | When the stock changed |
| standard mutable columns | | | `created_by` = requester (ADR-043) |

Constraints: `fk_stock_adjustment_org_batch`, `fk_stock_adjustment_org_branch`, `ck_stock_adjustment_direction`, `ck_stock_adjustment_reason_direction`, `ck_stock_adjustment_status`, `ck_stock_adjustment_quantity`, `ck_stock_adjustment_comment`, `ck_stock_adjustment_approval_reason`, `ck_stock_adjustment_pending` (pending ⇒ approval required and `expires_at` set), `ck_stock_adjustment_applied` (`APPLIED` ⇔ `applied_at` set). Indexes `(organization_id, branch_id, status, created_at)`, `(status, expires_at)`.

### expiry_write_off

One expired batch written off (ADR-067). Insert-only; the `EXPIRY_WRITE_OFF` ledger row references it (`EXPIRY_WRITE_OFF`/`<id>`), and module 3.13 attaches wastage reasons and cost reporting by referencing it.

| Column | Type | Null | Description |
|--------|------|------|-------------|
| `id` | `BIGINT AUTO_INCREMENT` | N | Primary key |
| `organization_id`, `branch_id`, `variant_id` | `BIGINT` | N | Copied from the batch |
| `batch_id` | `BIGINT` | N | → `inventory_batch(organization_id, id)` |
| `quantity` | `INT` | N | Units written off (`> 0`) |
| `created_at`, `created_by`, `actor_role` | | N/N/Y | When, who (ADR-043) |

Constraints: `fk_expiry_write_off_org_batch`, `fk_expiry_write_off_org_branch`, `ck_expiry_write_off_quantity`. Index `(organization_id, branch_id, created_at)`.

### shedlock

ShedLock's job locks (shared, 3.6, ADR-025). One row per job name; managed by ShedLock only.

| Column | Type | Null | Description |
|--------|------|------|-------------|
| `name` | `VARCHAR(64)` | N | Job lock name, for example `inventory.reservation-release`; primary key |
| `lock_until` | `DATETIME(3)` | N | Held until (database UTC time) |
| `locked_at` | `DATETIME(3)` | N | When taken |
| `locked_by` | `VARCHAR(255)` | N | Host name of the holding instance |

---

## 8. Test-Only Tables

Created only in the test database from `src/test/resources/db/testmigration`, which is added to the Flyway locations only by `application-test.yml`. They never exist in development or production.

| Table | Migration | Purpose |
|-------|-----------|---------|
| `test_widget` | `V202612061601__test_create_test_widget.sql` | A minimal mutable table with all `BaseEntity` standard columns (`id`, `created_at`, `created_by`, `updated_at`, `updated_by`, `version`), used by `BaseEntityAuditingIT` to prove JPA auditing fills the `created_*`/`updated_*` columns and that `version` increments on update |

---

## 9. Flyway Migration History

| Version | File | Module | Description |
|---------|------|--------|-------------|
| `202612061600` | `V202612061600__audit_create_audit_log.sql` | audit | Creates `audit_log` (Phase 2) |
| `202612070130` | `V202612070130__audit_add_actor_role.sql` | audit | Adds `actor_role` (3.1 slice 1) |
| `202612071000` | `V202612071000__auth_create_role.sql` | auth | Creates `role` |
| `202612071010` | `V202612071010__auth_create_permission.sql` | auth | Creates `permission` |
| `202612071020` | `V202612071020__auth_create_role_permission.sql` | auth | Creates `role_permission` |
| `202612071030` | `V202612071030__auth_seed_roles_and_permissions.sql` | auth | Seeds 4 roles, 2 permissions and their grants |
| `202612071040` | `V202612071040__auth_create_staff_user.sql` | auth | Creates `staff_user` |
| `202612071050` | `V202612071050__auth_create_staff_session.sql` | auth | Creates `staff_session` |
| `202612071055` | `V202612071055__auth_create_staff_refresh_token.sql` | auth | Creates `staff_refresh_token` |
| `202612071100` | `V202612071100__audit_make_code_checks_case_sensitive.sql` | audit | Makes the `audit_log` format checks case-sensitive (fix forward) |
| `202612071200` | `V202612071200__organization_create_organization.sql` | organization | Creates `organization` |
| `202612071210` | `V202612071210__organization_create_organization_setting.sql` | organization | Creates `organization_setting` |
| `202612071220` | `V202612071220__organization_create_branch.sql` | organization | Creates `branch` |
| `202612071230` | `V202612071230__organization_create_branch_opening_hours.sql` | organization | Creates `branch_opening_hours` |
| `202612071240` | `V202612071240__auth_alter_staff_user_for_organization.sql` | auth | `staff_user`: FK to `organization`, `(organization_id, id)` key, `temporary_password_expires_at` |
| `202612071250` | `V202612071250__organization_create_staff_branch_assignment.sql` | organization | Creates `staff_branch_assignment` (composite FKs) |
| `202612071300` | `V202612071300__organization_seed_permissions.sql` | organization | Seeds the 10 `ORGANIZATION_*` permissions and grants |
| `202612071400` | `V202612071400__auth_make_enum_checks_case_sensitive.sql` | auth | Makes `ck_role_scope` and `ck_staff_session_revoked_reason` case-sensitive (TD-20) |
| `202612071410` | `V202612071410__organization_make_no_show_percent_check_case_sensitive.sql` | organization | Makes `ck_organization_setting_no_show_percent` case-sensitive |
| `202612081000` | `V202612081000__catalog_create_category.sql` | catalog | Creates `category` |
| `202612081005` | `V202612081005__catalog_create_hsn_code.sql` | catalog | Creates `hsn_code` |
| `202612081010` | `V202612081010__catalog_create_gst_rate.sql` | catalog | Creates `gst_rate` |
| `202612081015` | `V202612081015__catalog_create_product.sql` | catalog | Creates `product` |
| `202612081020` | `V202612081020__catalog_create_product_allergen.sql` | catalog | Creates `product_allergen` |
| `202612081025` | `V202612081025__catalog_create_product_variant.sql` | catalog | Creates `product_variant` |
| `202612081030` | `V202612081030__catalog_create_variant_price.sql` | catalog | Creates `variant_price` (branch overrides reserved) |
| `202612081035` | `V202612081035__catalog_create_variant_cost.sql` | catalog | Creates `variant_cost` |
| `202612081040` | `V202612081040__catalog_create_branch_variant_availability.sql` | catalog | Creates `branch_variant_availability` |
| `202612081045` | `V202612081045__catalog_create_product_image.sql` | catalog | Creates `product_image` |
| `202612081050` | `V202612081050__catalog_seed_permissions.sql` | catalog | Seeds the 8 `CATALOG_*` permissions and grants |
| `202612081100` | `V202612081100__inventory_create_inventory_batch.sql` | inventory | Creates `inventory_batch` |
| `202612081105` | `V202612081105__inventory_create_inventory_batch_sequence.sql` | inventory | Creates `inventory_batch_sequence` |
| `202612081110` | `V202612081110__inventory_create_stock_movement.sql` | inventory | Creates `stock_movement` (append-only) |
| `202612081115` | `V202612081115__inventory_create_stock_allocation.sql` | inventory | Creates `stock_allocation` |
| `202612081120` | `V202612081120__inventory_create_stock_allocation_item.sql` | inventory | Creates `stock_allocation_item` |
| `202612081125` | `V202612081125__inventory_seed_permissions.sql` | inventory | Seeds `INVENTORY_BATCH_VIEW`, `INVENTORY_STOCK_RECEIVE` and grants |
| `202612081130` | `V202612081130__inventory_add_allocation_total_quantity.sql` | inventory | Adds `stock_allocation.total_quantity` (ADR-064) |
| `202612081200` | `V202612081200__shared_create_shedlock.sql` | shared | Creates `shedlock` (ADR-025) |
| `202612081205` | `V202612081205__organization_add_near_expiry_hours.sql` | organization | Adds `organization_setting.near_expiry_hours` (OQ-63) |
| `202612081210` | `V202612081210__inventory_create_stock_adjustment.sql` | inventory | Creates `stock_adjustment` |
| `202612081215` | `V202612081215__inventory_create_expiry_write_off.sql` | inventory | Creates `expiry_write_off` |
| `202612081225` | `V202612081225__inventory_seed_36_permissions.sql` | inventory | Seeds the four 3.6 inventory permissions and grants |

Test-only: `V202612061601__test_create_test_widget.sql`, `V202612071301__test_seed_test_organization.sql` (`src/test/resources/db/testmigration`).
