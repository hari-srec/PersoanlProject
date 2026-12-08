# BakeFlow – Permission Matrix

> **Status:** In effect since module 3.1 (07-Dec-2026); grows with each module's design step · **Model:** [ADR-036](../02-system-design/design-decisions.md#adr-036--roles-and-permissions-reference-tables-one-role-per-staff-user-permissions-resolved-on-the-server), [ADR-042](../02-system-design/design-decisions.md#adr-042--endpoint-authorization-with-requirespermission-deny-by-default) · **High-level capabilities:** [user-roles-and-personas.md §5](../00-project-overview/user-roles-and-personas.md#5-high-level-role-vs-capability-matrix)

This is the **reviewed source of truth** for which role holds which permission. Flyway migrations implement it, and an integration test checks that code, database and this matrix agree.

## Table of Contents

1. [How to Read the Matrix](#1-how-to-read-the-matrix)
2. [Roles](#2-roles)
3. [Permissions in Effect (3.1)](#3-permissions-in-effect-31)
4. [Endpoint → Permission Map (3.1)](#4-endpoint--permission-map-31)
5. [Module 3.2 – Permissions (accepted)](#5-module-32--permissions-implemented)
6. [Module 3.3 – Catalog Permissions](#6-module-33--catalog-permissions-implemented)
7. [Module 3.4 – 3.6 – Inventory Permissions](#7-module-34--36--inventory-permissions)
8. [Planned Permission Families (indicative)](#8-planned-permission-families-indicative)
9. [How a Module Adds Permissions](#9-how-a-module-adds-permissions)
10. [Rules](#10-rules)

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

## 5. Module 3.2 – Permissions (implemented)

**Status: Implemented 08-Dec-2026.** Seeded by `V202612071300__organization_seed_permissions.sql`; verified by `RolePermissionMatrixIT`. Scope rules (organization, branch assignment, who-manages-whom) apply on top: [branch-access-control.md](branch-access-control.md).

### 5.1 Permissions

| Permission | Description | SUPER_ADMIN | ORG_ADMIN | BRANCH_MANAGER | BRANCH_STAFF |
|------------|-------------|:-:|:-:|:-:|:-:|
| `ORGANIZATION_ORGANIZATION_MANAGE` | Create, view, edit, deactivate organizations; read-only branch list of any organization (platform) | ✅ | — | — | — |
| `ORGANIZATION_PROFILE_VIEW` | View own organization's profile | — | ✅ | ✅ | ✅ |
| `ORGANIZATION_PROFILE_MANAGE` | Edit own organization's profile (including GSTIN, audited) | — | ✅ | — | — |
| `ORGANIZATION_SETTINGS_VIEW` | View organization settings | — | ✅ | ✅ | — |
| `ORGANIZATION_SETTINGS_MANAGE` | Edit organization settings | — | ✅ | — | — |
| `ORGANIZATION_BRANCH_VIEW` | View branches (branch roles: assigned branches only) | — | ✅ | ✅ | ✅ |
| `ORGANIZATION_BRANCH_MANAGE` | Create, edit, set opening hours, deactivate, reactivate branches | — | ✅ | — | — |
| `ORGANIZATION_STAFF_VIEW` | View staff (managers: staff of their branches) | ✅ | ✅ | ✅ | — |
| `ORGANIZATION_STAFF_MANAGE` | Create staff, edit profile, change role, assign branches, deactivate, reactivate | ✅ | ✅ | ✅ | — |
| `ORGANIZATION_STAFF_SECURITY_MANAGE` | Unlock, reset password, list and revoke sessions of other staff | ✅ | ✅ | ✅ | — |

SUPER_ADMIN has no branch or own-organization permissions: it works through platform endpoints and the staff API with an explicit `organizationId` (OQ-42). The earlier planned code `AUTH_STAFF_MANAGE` is replaced by the three `ORGANIZATION_STAFF_*` codes (staff management lives in the organization module, ADR-050).

### 5.2 Who may manage whom (ADR-047)

Rows = actor, columns = target's role (current **and** new). ✅ allowed · 🔸 only BRANCH_STAFF whose branches are all the manager's, and only the manager's branches assigned · — never.

| Actor ↓ / Target → | SUPER_ADMIN | ORG_ADMIN | BRANCH_MANAGER | BRANCH_STAFF |
|--------------------|:-:|:-:|:-:|:-:|
| SUPER_ADMIN | ✅ (OQ-39), never self | ✅ any organization | ✅ | ✅ |
| ORG_ADMIN | — | — (OQ-38) | ✅ own organization | ✅ own organization |
| BRANCH_MANAGER | — | — | — (no peers) | 🔸 (OQ-40) |
| BRANCH_STAFF | — | — | — | — |

Always: no action on yourself; the last active ORG_ADMIN cannot be demoted or deactivated; role and branches must fit (ORG_ADMIN none, branch roles ≥ 1 active branch).

### 5.3 Endpoint → permission map (3.2)

| Endpoint | Annotation | Permission |
|----------|------------|------------|
| `GET/POST /api/v1/platform/organizations`, `GET/PUT …/{organizationId}`, `POST …/deactivate`, `…/reactivate`, `GET …/branches` | `@RequiresPermission` | `ORGANIZATION_ORGANIZATION_MANAGE` |
| `GET /api/v1/organization` | `@RequiresPermission` | `ORGANIZATION_PROFILE_VIEW` |
| `PUT /api/v1/organization` | `@RequiresPermission` | `ORGANIZATION_PROFILE_MANAGE` |
| `GET /api/v1/organization/settings` | `@RequiresPermission` | `ORGANIZATION_SETTINGS_VIEW` |
| `PUT /api/v1/organization/settings` | `@RequiresPermission` | `ORGANIZATION_SETTINGS_MANAGE` |
| `GET /api/v1/branches` | `@RequiresPermission` | `ORGANIZATION_BRANCH_VIEW` |
| `POST /api/v1/branches` | `@RequiresPermission` | `ORGANIZATION_BRANCH_MANAGE` |
| `GET /api/v1/branches/{branchId}` | `@RequiresBranchPermission` | `ORGANIZATION_BRANCH_VIEW` |
| `PUT /api/v1/branches/{branchId}`, `PUT …/opening-hours`, `POST …/deactivate` | `@RequiresBranchWritePermission` | `ORGANIZATION_BRANCH_MANAGE` |
| `POST /api/v1/branches/{branchId}/reactivate` | `@RequiresBranchPermission` + `@InactiveBranchAllowed` | `ORGANIZATION_BRANCH_MANAGE` |
| `GET /api/v1/branches/{branchId}/staff` | `@RequiresBranchPermission` | `ORGANIZATION_STAFF_VIEW` |
| `GET /api/v1/staff`, `GET /api/v1/staff/{staffId}` | `@RequiresPermission` | `ORGANIZATION_STAFF_VIEW` |
| `POST /api/v1/staff`, `PUT /api/v1/staff/{staffId}`, `PUT …/role`, `PUT …/branches`, `POST …/deactivate`, `POST …/reactivate` | `@RequiresPermission` | `ORGANIZATION_STAFF_MANAGE` |
| `POST /api/v1/staff/{staffId}/unlock`, `POST …/password-reset`, `GET …/sessions`, `POST …/sessions/{sessionId}/revoke`, `POST …/sessions/revoke-all` | `@RequiresPermission` | `ORGANIZATION_STAFF_SECURITY_MANAGE` |

"Who manages whom" for the staff endpoints is enforced by `StaffManagementPolicy` in the service (it depends on the target, so it cannot be an annotation).

## 6. Module 3.3 – Catalog Permissions (implemented)

**Status: Implemented 08-Dec-2026 (owner decision OQ-53).** Seeded by `V202612081050__catalog_seed_permissions.sql`; verified by `RolePermissionMatrixIT`. SUPER_ADMIN has none (no organization; platform support does not need the catalog).

| Permission | Description | SUPER_ADMIN | ORG_ADMIN | BRANCH_MANAGER | BRANCH_STAFF |
|------------|-------------|:-:|:-:|:-:|:-:|
| `CATALOG_VIEW` | Categories, HSN codes and GST rates, products, variants, prices (no costs) | — | ✅ | ✅ | ✅ |
| `CATALOG_MANAGE` | Create/edit/order/deactivate categories, products, variants; images | — | ✅ | — | — |
| `CATALOG_TAX_MANAGE` | HSN codes and GST rates | — | ✅ | — | — |
| `CATALOG_PRICE_MANAGE` | Schedule and cancel selling prices | — | ✅ | — | — |
| `CATALOG_COST_VIEW` | Read standard unit costs (confidential, ADR-057) | — | ✅ | — | — |
| `CATALOG_COST_MANAGE` | Schedule and cancel standard unit costs | — | ✅ | — | — |
| `CATALOG_AVAILABILITY_VIEW` | Branch catalog (branch-scoped read) | — | ✅ | ✅ | ✅ |
| `CATALOG_AVAILABILITY_MANAGE` | Branch availability and low-stock thresholds (branch-scoped write) | — | ✅ | ✅ | — |

Branch-scoped endpoints add the ADR-048 rules: branch roles only for assigned active branches.

## 7. Module 3.4 – 3.6 – Inventory Permissions

**Status: Implemented 08-Dec-2026 (3.4, OQ-60) and 09-Dec-2026 (3.6, OQ-64, OQ-67).** Seeded by `V202612081125__inventory_seed_permissions.sql` (3.4) and `V202612081225__inventory_seed_36_permissions.sql` (3.6). Alerts use `INVENTORY_BATCH_VIEW`. Branch-scoped: branch roles only in their assigned active branches (ADR-048). SUPER_ADMIN has none (no organization context). Allocation and reservations have no HTTP endpoint; billing (3.8) and orders (3.10) call `InventoryApi` behind their own permissions.

| Permission | Description | SUPER_ADMIN | ORG_ADMIN | BRANCH_MANAGER | BRANCH_STAFF |
|------------|-------------|:-:|:-:|:-:|:-:|
| `INVENTORY_BATCH_VIEW` | Branch stock totals, batches, expiring list, movement history | — | ✅ | ✅ | ✅ |
| `INVENTORY_STOCK_RECEIVE` | Receive stock into a new batch (FR-BR-05) | — | ✅ | ✅ | ✅ |
| `INVENTORY_ADJUSTMENT_RECORD` | Request stock adjustments; see own (3.6, FR-BR-11) | — | ✅ | ✅ | ✅ |
| `INVENTORY_ADJUSTMENT_APPROVE` | Approve or reject others' pending adjustments; see all of the branch (3.6) | — | ✅ | ✅ | — |
| `INVENTORY_EXPIRY_WRITE_OFF` | Write off expired stock (3.6, OQ-64) | — | ✅ | ✅ | ✅ |
| `INVENTORY_BATCH_BLOCK` | Block and unblock batches (3.6, FR-BR-34, OQ-67) | — | ✅ | ✅ | — |

## 8. Planned Permission Families (indicative)

**Not seeded yet.** 3.2's permissions are in section 5, 3.3's in section 6, 3.4's in section 7. Each module's design step finalises its own list. These rows show the intended shape so the model is checked against real needs (derived from the capability matrix in user-roles-and-personas.md §5).

| Planned permission | Module | SUPER_ADMIN | ORG_ADMIN | BRANCH_MANAGER | BRANCH_STAFF |
|--------------------|--------|:-:|:-:|:-:|:-:|
| `BILLING_BILL_CREATE` | billing (3.8) | — | ✅ | ✅ | ✅ |
| `BILLING_REFUND_CREATE` | billing (3.8) | — | ✅ | ✅ | — |
| `AUDIT_LOG_VIEW` | audit (3.15) | ✅ | ✅ | ✅ | — |

Rows with different reach for different roles (for example `AUTH_STAFF_MANAGE` for a BRANCH_MANAGER) are limited by scope and business rules in the service, not by separate permission codes, unless the module design decides a separate code is clearer.

## 9. How a Module Adds Permissions

1. **Design step:** add the permissions to section 3 (role columns filled) and the endpoints to section 4. The owner reviews.
2. **Code:** constants in `com.bakeflow.<module>.<Module>Permissions` (root package, published), for example `public static final String INVENTORY_ADJUSTMENT_APPROVE = "INVENTORY_ADJUSTMENT_APPROVE";`.
3. **Migration:** `V<timestamp>__<module>_seed_permissions.sql` inserts the `permission` rows and the `role_permission` grants (by role and permission **code**, never by hard-coded IDs).
4. **Controllers:** `@RequiresPermission(<Module>Permissions.X)` on each method.
5. **Tests:** web-layer tests for allowed and denied roles; the matrix consistency test passes automatically when steps 2–4 agree.

Changing a grant later is a new migration, with the change recorded here and in the change log.

## 10. Rules

1. **Explicit grants only.** No wildcard, no role hierarchy. SUPER_ADMIN holds only what is listed, so platform operators do not silently gain day-to-day branch powers (roles doc §3.1: "does not bill customers or change branch stock").
2. **Deny by default.** A controller method without a permission annotation fails the build (ADR-042).
3. **The UI never decides.** `permissions` in `/me` only hides buttons; the server checks every request.
4. **Scope is separate.** Holding a permission never grants access to another organization's or an unassigned branch's data (BR-14).
5. **Every grant change is reviewed** here first, then implemented by migration.
