# BakeFlow – Permission Matrix

> **Status:** In effect since module 3.1 (07-Dec-2026); grows with each module's design step · **Model:** [ADR-036](../02-system-design/design-decisions.md#adr-036--roles-and-permissions-reference-tables-one-role-per-staff-user-permissions-resolved-on-the-server), [ADR-042](../02-system-design/design-decisions.md#adr-042--endpoint-authorization-with-requirespermission-deny-by-default) · **High-level capabilities:** [user-roles-and-personas.md §5](../00-project-overview/user-roles-and-personas.md#5-high-level-role-vs-capability-matrix)

This is the **reviewed source of truth** for which role holds which permission. Flyway migrations implement it, and an integration test checks that code, database and this matrix agree.

## Table of Contents

1. [How to Read the Matrix](#1-how-to-read-the-matrix)
2. [Roles](#2-roles)
3. [Permissions in Effect (3.1)](#3-permissions-in-effect-31)
4. [Endpoint → Permission Map (3.1)](#4-endpoint--permission-map-31)
5. [Planned Permission Families (indicative)](#5-planned-permission-families-indicative)
6. [How a Module Adds Permissions](#6-how-a-module-adds-permissions)
7. [Rules](#7-rules)

---

## 1. How to Read the Matrix

- ✅ = the role holds the permission. — = it does not.
- A permission says **what** an action is. **Where** it may be used (own organization, assigned branches) is checked separately by scope rules from 3.2 (BR-14). For example, BRANCH_MANAGER may hold `INVENTORY_ADJUSTMENT_APPROVE` but can use it only in assigned branches.
- Permission code format: `<MODULE>_<RESOURCE>_<ACTION>`; the suffix `_OWN` limits it to the caller's own data.

## 2. Roles

| Code | Name | Scope | `display_order` |
|------|------|-------|-----------------|
| `SUPER_ADMIN` | Platform administrator | SYSTEM | 1 |
| `ORG_ADMIN` | Organization administrator | ORGANIZATION | 2 |
| `BRANCH_MANAGER` | Branch manager | BRANCH | 3 |
| `BRANCH_STAFF` | Branch staff | BRANCH | 4 |

`CUSTOMER` is a separate principal type (ADR-009) with its own permission handling in 3.9; it is not a `role` row.

## 3. Permissions in Effect (3.1)

| Permission | Module | Description | SUPER_ADMIN | ORG_ADMIN | BRANCH_MANAGER | BRANCH_STAFF |
|------------|--------|-------------|:-:|:-:|:-:|:-:|
| `AUTH_PROFILE_VIEW_OWN` | auth | View own staff profile, role and permissions | ✅ | ✅ | ✅ | ✅ |
| `AUTH_PASSWORD_CHANGE_OWN` | auth | Change own password | ✅ | ✅ | ✅ | ✅ |

**While a password change is required** (`pcr: true`), every role effectively holds only these two permissions (ADR-039).

Actions that need **no permission**, because their protection is the credential itself: login (username + password), refresh and logout (refresh cookie + Origin).

## 4. Endpoint → Permission Map (3.1)

| Endpoint | Annotation | Permission |
|----------|------------|------------|
| `POST /api/v1/auth/staff/login` | `@PublicEndpoint` | – |
| `POST /api/v1/auth/staff/refresh` | `@PublicEndpoint` | – (cookie + Origin) |
| `POST /api/v1/auth/staff/logout` | `@PublicEndpoint` | – (cookie + Origin) |
| `GET /api/v1/auth/staff/me` | `@RequiresPermission` | `AUTH_PROFILE_VIEW_OWN` |
| `POST /api/v1/auth/staff/me/password` | `@RequiresPermission` | `AUTH_PASSWORD_CHANGE_OWN` |
| `GET /api/v1/system/info` | `@PublicEndpoint` | – |

Every future endpoint gets a row here in its module's design step.

## 5. Planned Permission Families (indicative)

**Not seeded in 3.1.** Each module's design step finalises its own list. These rows show the intended shape so the model is checked against real needs (derived from the capability matrix in user-roles-and-personas.md §5).

| Planned permission | Module | SUPER_ADMIN | ORG_ADMIN | BRANCH_MANAGER | BRANCH_STAFF |
|--------------------|--------|:-:|:-:|:-:|:-:|
| `ORGANIZATION_ORGANIZATION_MANAGE` | organization (3.2) | ✅ | — | — | — |
| `ORGANIZATION_BRANCH_MANAGE` | organization (3.2) | ✅ | ✅ | — | — |
| `ORGANIZATION_BRANCH_VIEW` | organization (3.2) | ✅ | ✅ | ✅ | ✅ |
| `AUTH_STAFF_MANAGE` (create, deactivate, reset password, unlock) | auth via organization (3.2) | ✅ | ✅ | ✅ (own branch, BRANCH_STAFF only) | — |
| `CATALOG_PRODUCT_MANAGE` | catalog (3.3) | — | ✅ | — | — |
| `CATALOG_PRODUCT_VIEW` | catalog (3.3) | ✅ | ✅ | ✅ | ✅ |
| `INVENTORY_BATCH_VIEW` | inventory (3.4) | ✅ | ✅ | ✅ | ✅ |
| `INVENTORY_ADJUSTMENT_RECORD` | inventory (3.6) | — | ✅ | ✅ | ✅ |
| `INVENTORY_ADJUSTMENT_APPROVE` | inventory (3.6) | — | ✅ | ✅ | — |
| `BILLING_BILL_CREATE` | billing (3.8) | — | ✅ | ✅ | ✅ |
| `BILLING_REFUND_CREATE` | billing (3.8) | — | ✅ | ✅ | — |
| `AUDIT_LOG_VIEW` | audit (3.15) | ✅ | ✅ | ✅ | — |

Rows with different reach for different roles (for example `AUTH_STAFF_MANAGE` for a BRANCH_MANAGER) are limited by scope and business rules in the service, not by separate permission codes, unless the module design decides a separate code is clearer.

## 6. How a Module Adds Permissions

1. **Design step:** add the permissions to section 3 (role columns filled) and the endpoints to section 4. The owner reviews.
2. **Code:** constants in `com.bakeflow.<module>.<Module>Permissions` (root package, published), for example `public static final String INVENTORY_ADJUSTMENT_APPROVE = "INVENTORY_ADJUSTMENT_APPROVE";`.
3. **Migration:** `V<timestamp>__<module>_seed_permissions.sql` inserts the `permission` rows and the `role_permission` grants (by role and permission **code**, never by hard-coded IDs).
4. **Controllers:** `@RequiresPermission(<Module>Permissions.X)` on each method.
5. **Tests:** web-layer tests for allowed and denied roles; the matrix consistency test passes automatically when steps 2–4 agree.

Changing a grant later is a new migration, with the change recorded here and in the change log.

## 7. Rules

1. **Explicit grants only.** No wildcard, no role hierarchy. SUPER_ADMIN holds only what is listed, so platform operators do not silently gain day-to-day branch powers (roles doc §3.1: "does not bill customers or change branch stock").
2. **Deny by default.** A controller method without a permission annotation fails the build (ADR-042).
3. **The UI never decides.** `permissions` in `/me` only hides buttons; the server checks every request.
4. **Scope is separate.** Holding a permission never grants access to another organization's or an unassigned branch's data (BR-14).
5. **Every grant change is reviewed** here first, then implemented by migration.
