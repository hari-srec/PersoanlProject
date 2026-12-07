# BakeFlow – Branch Access Control and Organization Isolation

> **Module:** 3.2 `organization` (used by every later module) · **Status:** Accepted 07-Dec-2026 (implementation in progress) · **Requirements:** BR-14, NFR-15, NFR-34 · **Decisions:** [ADR-047](../02-system-design/design-decisions.md#adr-047--who-may-manage-whom-staff-management-authority), [ADR-048](../02-system-design/design-decisions.md#adr-048--branch-access-control-one-service-one-annotation-404-outside-the-organization-and-403-inside), [ADR-049](../02-system-design/design-decisions.md#adr-049--organization-isolation-in-data-access) · Builds on [authentication-and-authorization.md](authentication-and-authorization.md)

BR-14 is the rule most likely to be broken by accident: a T. Nagar employee must never see or change Anna Nagar data, even by editing an ID in a request. This document defines the model, how it is enforced in code and in the database, and how tests prove it.

## Table of Contents

1. [Three Layers of Checks](#1-three-layers-of-checks)
2. [Who May Access Which Branch](#2-who-may-access-which-branch)
3. [403 or 404](#3-403-or-404)
4. [Enforcement in Code](#4-enforcement-in-code)
5. [Organization Isolation in Data Access](#5-organization-isolation-in-data-access)
6. [Staff Management Authority](#6-staff-management-authority)
7. [How It Is Tested](#7-how-it-is-tested)
8. [Threats Considered](#8-threats-considered)
9. [Rules for Later Modules](#9-rules-for-later-modules)

---

## 1. Three Layers of Checks

| Layer | Question | Mechanism | Failure |
|-------|----------|-----------|---------|
| 1. Authentication (3.1) | Who is calling? | JWT → `AuthenticatedStaff` (staff ID, organization ID, role) | `401` |
| 2. Permission (3.1) | May this role do this kind of action? | `@RequiresPermission` / `@RequiresBranchPermission` → authority from the role | `403 SHARED_FORBIDDEN` |
| 3. Scope (3.2) | In **this** organization and **this** branch? | `BranchAccessApi` (database look-up per request) and organization-scoped queries | `404` outside the organization, `403 ORGANIZATION_BRANCH_ACCESS_DENIED` inside |

The organization ID and role come from the validated token; **organization status, branch status and branch assignments always come from the database** (current data, never token claims; cached at most for one request), so changes apply on the next request. **No organization or branch ID from the request is trusted without a check.**

## 2. Who May Access Which Branch

| Role | Branch-scoped endpoints (`/api/v1/branches/{branchId}/…`) |
|------|--------------------------------------------------------|
| **SUPER_ADMIN** | **None.** SUPER_ADMIN has no organization, so every branch is "outside the organization" → `404`. Platform support uses `/api/v1/platform/organizations/{organizationId}/…` (read-only branch view, organization and staff management) and, from 3.15, the audit views (OQ-42) |
| **ORG_ADMIN** | Every branch of **their** organization: active branches for reads and writes; **inactive branches for reads only** (history, reports) and reactivation |
| **BRANCH_MANAGER** | Branches they are **assigned** to, **active** only |
| **BRANCH_STAFF** | Branches they are **assigned** to, **active** only |

Permissions still apply on top: a BRANCH_STAFF assigned to TNG may *view* TNG, but cannot call TNG's staff list (no `ORGANIZATION_STAFF_VIEW`).

## 3. 403 or 404

| Situation | Answer | Why |
|-----------|--------|-----|
| `branchId` does not exist | `404 SHARED_RESOURCE_NOT_FOUND` | – |
| `branchId` belongs to **another organization** | `404` – identical to "does not exist" | Do not reveal which IDs exist in other tenants (ADR-028: "404 for resources of another organization") |
| Branch of the caller's organization, **not assigned** (branch roles) | `403 ORGANIZATION_BRANCH_ACCESS_DENIED` | Branches of one's own organization are not secret (everyone sees the branch list); a clear "not assigned" message helps staff and support |
| Branch of the caller's organization, **inactive** (branch roles) | `403 ORGANIZATION_BRANCH_ACCESS_DENIED` | Same reasoning |
| **Write** to an **inactive** branch (ORG_ADMIN) | `409 ORGANIZATION_BRANCH_INACTIVE` | The request is valid, but the branch's current state conflicts with it; reactivation resolves it (coding-conventions §5.4: 409 = state conflict; 422 = rule broken regardless of state) |
| Caller's **organization inactive** | `403 ORGANIZATION_INACTIVE` | Checked on every request from current data |
| Resource inside a branch that belongs to a **different branch** (for example `/branches/1/batches/99` where batch 99 is in branch 2) | `404` | Repositories look up by `id` **and** `branch_id` **and** `organization_id`; anything else is "not found here" |
| Staff member the caller may not *see* | `404` | Same as other resources |
| Staff member the caller may see but not *manage* | `403 ORGANIZATION_STAFF_MANAGEMENT_DENIED` | The caller already knows the person exists |

The check order is fixed: authentication → permission → branch scope. So a caller without the permission gets `403 SHARED_FORBIDDEN` **before** any branch look-up, and learns nothing about the branch.

## 4. Enforcement in Code

### 4.1 `BranchAccessApi` (organization module root, published)

```java
public interface BranchAccessApi {

    /** Reads (@RequiresBranchPermission, bean "branchAccess"): ORG_ADMIN may read inactive branches. */
    boolean canRead(long branchId);   // 404 / 403 exceptions as in section 3

    /** Writes (@RequiresBranchWritePermission): as canRead, and the branch must be active (409). */
    boolean canWrite(long branchId);

    /** For application services called by other modules (defence in depth). */
    void requireAccess(long branchId);

    /** Branches the current caller may use: drives GET /branches and the header branch switcher. */
    List<AccessibleBranch> accessibleBranches();
}
```

Implementation (`BranchAccessService`): per request it reads the caller's organization status, the branch (`id`, `organization_id`, `is_active`) and the caller's assignment (`staff_user_id`, `branch_id`), all on indexed keys, **from the database**. A **request-scoped** cache (kept in the current request's attributes) avoids repeating the same queries within one request; nothing is cached across requests, so unassigning a branch, deactivating a branch or the organization takes effect on the very next request. ORG_ADMIN skips the assignment query. The service reads the caller from the security context; it never accepts a staff or organization ID as a parameter.

### 4.2 `@RequiresBranchPermission`

```java
// shared.security – each annotation covers permission AND branch scope
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('{value}') and @branchAccess.canRead(#branchId)")
public @interface RequiresBranchPermission {        // reads
    String value();
}

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('{value}') and @branchAccess.canWrite(#branchId)")
public @interface RequiresBranchWritePermission {   // writes: branch must also be active (409)
    String value();
}

// usage (3.4 example)
@GetMapping("/api/v1/branches/{branchId}/inventory/batches")
@RequiresBranchPermission(InventoryPermissions.INVENTORY_BATCH_VIEW)
public PageResponse<InventoryBatchResponse> list(@PathVariable long branchId, …) { … }
```

`hasAuthority` is evaluated first (Spring's `and` short-circuits), matching the check order in section 3.

### 4.2a Enforced before the request body is read (TD-21, implemented in 3.2 slice 3)

Method security runs only after Spring MVC has bound and validated the body. To keep the order of section 3 strict, **`AccessRuleInterceptor`** (`shared.security`, a `HandlerInterceptor`) evaluates the endpoint's access annotation **before argument resolution**:

1. **Authentication:** no authenticated staff → `401`.
2. **Permission** (`@RequiresPermission` / `@RequiresBranchPermission` / `@RequiresBranchWritePermission`): missing → `403 SHARED_FORBIDDEN`, no branch look-up.
3. **Branch scope:** the `{branchId}` URI template variable goes to `BranchScopeGuard.checkRead` / `checkWrite` (implemented by `BranchAccessService`): `404` (unknown, another organization, or non-numeric), `403 ORGANIZATION_BRANCH_ACCESS_DENIED`, `403 ORGANIZATION_INACTIVE`, `409 ORGANIZATION_BRANCH_INACTIVE` for writes.

Only then is the body read and validated (`400` with field errors for permitted callers). The `@PreAuthorize` meta-annotations above remain as a **second layer**; both layers share the per-request cache. "Reactivate branch" uses `@RequiresBranchPermission` + `@InactiveBranchAllowed` (the read variant), so both layers allow it on an inactive branch.

### 4.3 Build rules (ArchUnit)

1. **Every controller method with a `branchId` path variable** carries `@RequiresBranchPermission` or `@RequiresBranchWritePermission`. A forgotten annotation fails the build.
2. **`POST`/`PUT`/`PATCH`/`DELETE` methods with `branchId` use the write variant**, or the read variant together with `@InactiveBranchAllowed` (only "reactivate branch"); `@InactiveBranchAllowed` is allowed nowhere else.
3. Both count as the single access annotation of ADR-042 (exactly one of `@PublicEndpoint`, `@AuthenticatedOnly`, `@RequiresPermission`, `@RequiresBranchPermission`, `@RequiresBranchWritePermission`). A method with either **must** have a parameter named `branchId` (otherwise the SpEL `#branchId` would silently be `null`).
4. Repositories of `OrganizationOwned` entities expose no `findById`, `findAll`, `existsById`, `deleteById` (section 5).

Each rule gets a self-test proving it fails on a bad example, as for the 3.1 access rule.

## 5. Organization Isolation in Data Access

| Measure | Detail |
|---------|--------|
| Organization from the token | `CurrentStaff.organizationId()` (from `AuthenticatedStaff`); request bodies have no `organizationId` except where SUPER_ADMIN must name one (documented per endpoint) |
| Scoped repository methods | `findByIdAndOrganizationId`, `findAllByOrganizationId…`; entities implement `OrganizationOwned`; the ArchUnit rule forbids unscoped look-ups |
| Composite foreign keys | `staff_branch_assignment (organization_id, staff_user_id)` → `staff_user (organization_id, id)` and `(organization_id, branch_id)` → `branch (organization_id, id)`: the database refuses cross-organization assignments even if the code had a bug |
| Platform endpoints | SUPER_ADMIN's organization comes from the URL `/platform/organizations/{organizationId}` and is checked to exist; there is no "current organization" for SUPER_ADMIN elsewhere |
| Logs | Denied scope checks are logged at INFO with staff ID, organization ID, branch ID and correlation ID, for investigation |

## 6. Staff Management Authority

Staff management is where privilege escalation would happen. `StaffManagementPolicy` (pure Java, organization module) implements ADR-047 and returns an explicit decision (`ALLOWED`, `SELF`, `RANK`, `ORGANIZATION`, `BRANCH`, `LAST_ORG_ADMIN`, `INVALID_ASSIGNMENT`) that the service maps to the documented error. Summary:

- never yourself; never a role at or above your own (SUPER_ADMIN excepted for SUPER_ADMINs);
- ORG_ADMIN accounts only by SUPER_ADMIN;
- BRANCH_MANAGER: only BRANCH_STAFF whose branches are all the manager's, only own branches assigned;
- the last active ORG_ADMIN can be neither demoted nor deactivated;
- role and branch assignment must fit (ORG_ADMIN none, branch roles ≥ 1 active branch).

Role changes and deactivation **revoke all the target's sessions immediately** (rule from 3.1); branch assignment changes need no revocation because assignments are read per request.

## 7. How It Is Tested

| Test | What it proves |
|------|----------------|
| `StaffManagementPolicyTest` (unit, table-driven) | Every actor × target × requested change combination of section 6, including self, rank, peer ORG_ADMIN, manager outside own branches, last ORG_ADMIN |
| `BranchAccessServiceTest` / `BranchAccessIT` | Each role × (own branch, other branch same organization, inactive branch read and write, other organization's branch, unknown ID) → allowed / 403 / 404 / 409 |
| `CurrentDataAccessIT` | **Unassign → next request 403; reassign → next request 200; deactivate branch → next write 409 and branch roles 403; deactivate organization → next request 403 `ORGANIZATION_INACTIVE`** (same access token throughout, proving nothing comes from token claims) |
| `LastOrgAdminConcurrencyIT` | Two simultaneous deactivations of the last two active ORG_ADMINs → exactly one succeeds, the other `422 ORGANIZATION_LAST_ORG_ADMIN` |
| **`BranchScopeContractIT`** | Finds **every** controller method with a `branchId` path variable at run time and calls it as TNG staff with ANN's ID and with another organization's branch ID; expects 403 / 404 and **no data**. New endpoints in later modules are covered automatically |
| `CrossOrganizationIT` | A second organization with its own branch and staff: every 3.2 endpoint with IDs from organization 2 returns 404 to organization 1's users and vice versa |
| `StaffManagementIT` | The negative cases end to end: T. Nagar staff calling an Anna Nagar endpoint, branch manager granting ORG_ADMIN, changing own role, deactivating self, cross-organization staff IDs, sessions revoked on deactivate and role change |
| ArchUnit rules + self-tests | Section 4.3 rules cannot be bypassed silently |

## 8. Threats Considered

| Threat | Example | Mitigation | Residual risk |
|--------|---------|------------|---------------|
| **ID tampering (horizontal)** | TNG staff changes `branchId` 2 → 1 in the URL | `@RequiresBranchPermission` + `BranchAccessApi`; build rule forces the annotation; contract test covers every endpoint | A resource ID inside a branch must also be scoped by the module's repository (section 9 rule) |
| **Cross-organization access** | A user of organization 1 tries a branch or staff ID of organization 2 | Organization from the token; scoped repositories; composite FKs; `404` | – |
| **Privilege escalation (vertical)** | A manager grants ORG_ADMIN, changes own role, or manages a peer manager | `StaffManagementPolicy` (rank, self, branch, ORG_ADMIN-only-by-SUPER_ADMIN); table-driven tests | – |
| **Stale privileges** | A demoted or deactivated user keeps acting | Sessions revoked immediately; access token ≤ 15 min (OQ-36); organization status, branch status and assignments read from the database on every request | Up to 15 minutes with an existing access token after **role change or account deactivation** (role and account status come from the token); branch and organization changes apply immediately |
| **Race on the last ORG_ADMIN** | Two admins deactivate each other at the same moment | Organization row lock (`SELECT … FOR UPDATE`) around count + change (ADR-047) | – |
| **Orphaned organization** | The last ORG_ADMIN is deactivated, nobody can manage staff | Last-ORG_ADMIN rule; SUPER_ADMIN can always create a new ORG_ADMIN | – |
| **Mass assignment** | Client sends `organizationId` or `code` in a body | Request DTOs do not contain those fields (or reject them with `400` where present for SUPER_ADMIN only) | – |
| **Enumeration of other tenants** | Probing IDs for 403 vs 404 | Other organization's IDs always `404`, same as non-existent | Branch IDs of one's own organization are known to staff (by design) |
| **Temporary password leaks** | Password visible in logs, audit or browser cache | Shown once, `Cache-Control: no-store`, never logged or audited, expires in 72 h, forced change | The admin must pass it on securely |

## 9. Rules for Later Modules

1. Every branch-scoped endpoint is under `/api/v1/branches/{branchId}/…` and uses `@RequiresBranchPermission`.
2. Every repository look-up of a branch-owned entity includes `branchId` **and** `organizationId` (`findByIdAndBranchIdAndOrganizationId`); a mismatch is `404`.
3. Application services that other modules can call use `BranchAccessApi.requireAccess(branchId)` or receive an already-checked branch.
4. Each module's design step lists its branch-scoped endpoints; `BranchScopeContractIT` must pass.
