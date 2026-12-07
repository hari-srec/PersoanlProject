# BakeFlow – Data Dictionary

> **Created:** Phase 2 (07-Dec-2026) · **Status:** Living document – each Phase 3 module's DESIGN step adds its tables here before any code is written · **Rules:** [coding-conventions.md §4](../01-technology-stack/coding-conventions.md#4-database-conventions), [ADR-029](../02-system-design/design-decisions.md#adr-029--database-naming-conventions-and-flyway-versioning)

## Table of Contents

1. [How to Read This Document](#1-how-to-read-this-document)
2. [Table Index](#2-table-index)
3. [Module: audit](#3-module-audit)
4. [Module: auth (3.1)](#4-module-auth-31)
5. [Test-Only Tables](#5-test-only-tables)
6. [Flyway Migration History](#6-flyway-migration-history)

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

> **Status:** Tables implemented in 3.1 slice 2 (07-Dec-2026); the module is still in progress. Decisions: [ADR-035](../02-system-design/design-decisions.md#adr-035--staff-accounts-are-owned-by-the-auth-module) – [ADR-043](../02-system-design/design-decisions.md#adr-043--audit-records-the-actors-role-explicit-actor-for-authentication-events). Security design: [authentication-and-authorization.md](../06-security/authentication-and-authorization.md).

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
| `ck_role_scope` | `scope IN ('SYSTEM','ORGANIZATION','BRANCH')` |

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
| `ck_staff_session_revoked_reason` | `revoked_reason IS NULL OR revoked_reason IN ('LOGOUT','REUSE_DETECTED','PASSWORD_CHANGED','ACCOUNT_LOCKED','ACCOUNT_DEACTIVATED','ROLE_CHANGED','ADMIN_REVOKED')` |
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

## 5. Test-Only Tables

Created only in the test database from `src/test/resources/db/testmigration`, which is added to the Flyway locations only by `application-test.yml`. They never exist in development or production.

| Table | Migration | Purpose |
|-------|-----------|---------|
| `test_widget` | `V202612061601__test_create_test_widget.sql` | A minimal mutable table with all `BaseEntity` standard columns (`id`, `created_at`, `created_by`, `updated_at`, `updated_by`, `version`), used by `BaseEntityAuditingIT` to prove JPA auditing fills the `created_*`/`updated_*` columns and that `version` increments on update |

---

## 6. Flyway Migration History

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
