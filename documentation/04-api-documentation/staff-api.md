# BakeFlow – Staff API (employee management)

> **Module:** 3.2 `organization` (accounts via auth's `StaffAccountApi`) · **Status:** Implemented 08-Dec-2026 (3.2 slice 4) · **Requirements:** FR-ADM-03, FR-BR-38, BR-14, BR-15, NFR-13, NFR-14 · **Decisions:** ADR-035, ADR-047, ADR-050, ADR-051 · **Error codes:** [organization-api.md §7](organization-api.md#7-error-codes)

## Table of Contents

1. [Overview](#1-overview)
2. [Who May Manage Whom](#2-who-may-manage-whom)
3. [Response Bodies](#3-response-bodies)
4. [Endpoints](#4-endpoints)
5. [Audit](#5-audit)

---

## 1. Overview

| Method | URL (prefix `/api/v1`) | Permission | Effect on sessions |
|--------|------------------------|------------|--------------------|
| `GET` | `/staff` | `ORGANIZATION_STAFF_VIEW` | – |
| `POST` | `/staff` | `ORGANIZATION_STAFF_MANAGE` | – (returns a one-time temporary password) |
| `GET` | `/staff/{staffId}` | `ORGANIZATION_STAFF_VIEW` | – |
| `PUT` | `/staff/{staffId}` | `ORGANIZATION_STAFF_MANAGE` | – (profile only) |
| `PUT` | `/staff/{staffId}/role` | `ORGANIZATION_STAFF_MANAGE` | **All revoked** (`ROLE_CHANGED`) |
| `PUT` | `/staff/{staffId}/branches` | `ORGANIZATION_STAFF_MANAGE` | None needed: branch access is checked per request (ADR-048) |
| `POST` | `/staff/{staffId}/deactivate` | `ORGANIZATION_STAFF_MANAGE` | **All revoked** (`ACCOUNT_DEACTIVATED`) |
| `POST` | `/staff/{staffId}/reactivate` | `ORGANIZATION_STAFF_MANAGE` | – |
| `POST` | `/staff/{staffId}/unlock` | `ORGANIZATION_STAFF_SECURITY_MANAGE` | – |
| `POST` | `/staff/{staffId}/password-reset` | `ORGANIZATION_STAFF_SECURITY_MANAGE` | **All revoked** (`ADMIN_REVOKED`); returns a one-time temporary password |
| `GET` | `/staff/{staffId}/sessions` | `ORGANIZATION_STAFF_SECURITY_MANAGE` | – |
| `POST` | `/staff/{staffId}/sessions/{sessionId}/revoke` | `ORGANIZATION_STAFF_SECURITY_MANAGE` | That session (`ADMIN_REVOKED`) |
| `POST` | `/staff/{staffId}/sessions/revoke-all` | `ORGANIZATION_STAFF_SECURITY_MANAGE` | All (`ADMIN_REVOKED`) |

A revoked session's access token stays valid for at most 15 minutes (OQ-36); the next refresh fails.

## 2. Who May Manage Whom

Summary of ADR-047 (full matrix in [permission-matrix.md §5](../06-security/permission-matrix.md)):

| Actor | May view | May create / change / deactivate / unlock / reset / revoke sessions of |
|-------|----------|-----------------------------------------------------------------------|
| SUPER_ADMIN | Staff of any organization (`organizationId` required in list and create) | Any staff, including ORG_ADMIN and other SUPER_ADMINs (OQ-39) |
| ORG_ADMIN | All staff of own organization | BRANCH_MANAGER and BRANCH_STAFF of own organization (**not** other ORG_ADMINs, OQ-38) |
| BRANCH_MANAGER | Staff assigned to at least one of the manager's branches | BRANCH_STAFF whose branches are **all** among the manager's branches; may assign only own branches (OQ-40) |
| BRANCH_STAFF | – | – |

Always: **never yourself** (`422 ORGANIZATION_SELF_MANAGEMENT_DENIED`), **never a role at or above your own** (`403 ORGANIZATION_STAFF_MANAGEMENT_DENIED`), **never the last active ORG_ADMIN** (`422 ORGANIZATION_LAST_ORG_ADMIN`). A staff member the caller may not *view* returns `404`; one the caller may view but not *manage* returns `403`.

## 3. Response Bodies

### `StaffResponse`

```json
{
  "id": 21,
  "organizationId": 1,
  "username": "priya.an",
  "fullName": "Priya Kumar",
  "email": null,
  "role": { "code": "BRANCH_STAFF", "name": "Branch staff", "scope": "BRANCH" },
  "branches": [ { "id": 1, "code": "ANN", "name": "Anna Nagar", "active": true } ],
  "hasActiveBranch": true,
  "active": true,
  "locked": false,
  "lockedUntil": null,
  "passwordChangeRequired": true,
  "temporaryPasswordExpiresAt": "2026-12-11T05:00:00Z",
  "lastLoginAt": null,
  "activeSessionCount": 0,
  "manageable": true,
  "version": 0,
  "createdAt": "2026-12-08T05:00:00Z",
  "updatedAt": "2026-12-08T05:00:00Z"
}
```

`manageable` tells the UI whether to show management buttons for the current caller (cosmetic; the server checks every action). `StaffSummaryResponse` (lists) has `id`, `username`, `fullName`, `role`, `branches`, `hasActiveBranch`, `active`, `locked`, `lastLoginAt`, `manageable`. `hasActiveBranch` is `false` for a BRANCH_MANAGER or BRANCH_STAFF whose branches are all deactivated; the admin UI flags such staff ("No active branch").

### `TemporaryPasswordResponse` (create and reset only)

```json
{
  "staff": { "…": "StaffResponse" },
  "temporaryPassword": "cardamom-rusk-tray-dawn-42",
  "expiresAt": "2026-12-11T05:00:00Z"
}
```

Shown **once**. Never stored in clear text, never logged, never audited (ADR-051). Response header `Cache-Control: no-store`.

### `SessionResponse`

```json
{
  "id": 345,
  "createdAt": "2026-12-08T01:00:00Z",
  "lastRefreshedAt": "2026-12-08T04:45:00Z",
  "expiresAt": "2026-12-08T13:00:00Z",
  "userAgent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/…",
  "clientIp": "203.0.113.0/24"
}
```

`clientIp` is masked to the network (`/24` for IPv4, `/48` for IPv6) in this view (OQ-49).

---

## 4. Endpoints

### GET /staff

Query: `?role=BRANCH_STAFF&branchId=1&active=true&q=priy&page=0&size=20&sort=fullName,asc`. SUPER_ADMIN must add `organizationId=…`; for everyone else `organizationId` is not allowed (`400`). Results are limited to what the caller may view (section 2). Standard page envelope of `StaffSummaryResponse`.

### POST /staff

```json
{
  "username": "priya.an",
  "fullName": "Priya Kumar",
  "email": null,
  "roleCode": "BRANCH_STAFF",
  "branchIds": [1]
}
```

| Field | Rules |
|-------|-------|
| `username` | Required; stored lower case; `^[a-z0-9][a-z0-9._-]{2,49}$`; unique platform-wide; **cannot be changed later** (OQ-47) |
| `fullName` | Required, 1–150 |
| `email` | Optional, valid, unique when present |
| `roleCode` | Required; must rank below the caller's role (SUPER_ADMIN: any) |
| `branchIds` | ORG_ADMIN: must be empty. BRANCH_MANAGER / BRANCH_STAFF: ≥ 1 active branch of the organization; a BRANCH_MANAGER caller may list only own branches |
| `organizationId` | SUPER_ADMIN only and then required (for example creating the first ORG_ADMIN); others must omit it |

| Status | Code | When |
|--------|------|------|
| `201` | – | `TemporaryPasswordResponse`; `Location: /api/v1/staff/{id}` |
| `400` | `SHARED_VALIDATION_FAILED` | Field errors |
| `403` | `ORGANIZATION_STAFF_MANAGEMENT_DENIED` | Role too high for the caller, or a branch outside the manager's branches |
| `409` | `ORGANIZATION_STAFF_USERNAME_TAKEN` | Username in use |
| `422` | `ORGANIZATION_INVALID_BRANCH_ASSIGNMENT` | Role/branch combination invalid, or a branch of another organization or inactive |

### GET /staff/{staffId}

`200 StaffResponse`; `404` if the caller may not view the staff member.

### PUT /staff/{staffId}

Profile: `{ "fullName": "…", "email": "…", "version": 3 }`. Rules of section 2 apply. `200 StaffResponse`; `409 SHARED_CONFLICT`.

### PUT /staff/{staffId}/role

`{ "roleCode": "BRANCH_MANAGER", "branchIds": [1, 2], "version": 3 }`. `branchIds` is required when the new role needs a different branch set (for example ORG_ADMIN → none). Revokes **all** sessions of the target immediately (`ROLE_CHANGED`). Errors: `403 ORGANIZATION_STAFF_MANAGEMENT_DENIED` (granting a role at or above your own, for example a manager granting ORG_ADMIN), `422 ORGANIZATION_SELF_MANAGEMENT_DENIED` (own role), `422 ORGANIZATION_LAST_ORG_ADMIN` (race-safe: the organization row is locked while the remaining active ORG_ADMINs are counted, ADR-047), `422 ORGANIZATION_INVALID_BRANCH_ASSIGNMENT`.

### PUT /staff/{staffId}/branches

`{ "branchIds": [1, 3], "version": 3 }` replaces the set. A BRANCH_MANAGER may add or remove only own branches and must not leave the staff member without any branch. Takes effect on the next request (no session revocation needed, ADR-048).

### POST /staff/{staffId}/deactivate · /reactivate

`{ "version": 3, "reason": "Left the company" }` (`reason` optional, ≤ 200, stored in the audit summary). Deactivation revokes all sessions (`ACCOUNT_DEACTIVATED`); login then fails generically (`ACCOUNT_INACTIVE` in the audit). Reactivation does not unlock or reset the password.

### POST /staff/{staffId}/unlock

Clears `failed_login_count` and `locked_until`. `200 StaffResponse`. Audit `STAFF_UNLOCKED`.

### POST /staff/{staffId}/password-reset

Generates a temporary password (ADR-051: `SecureRandom`, four EFF words + two digits, ≈ 58 bits, checked against the full policy), sets `passwordChangeRequired = true` and `temporaryPasswordExpiresAt = now + 72 h`, unlocks the account, revokes all sessions. `200 TemporaryPasswordResponse`. Self: `422 ORGANIZATION_SELF_MANAGEMENT_DENIED` (use `POST /auth/staff/me/password`).

### GET /staff/{staffId}/sessions

Active sessions only (not revoked, not expired), newest first. `200 [SessionResponse]`.

### POST /staff/{staffId}/sessions/{sessionId}/revoke · /sessions/revoke-all

`204`. Revoking a session of another staff member through the wrong `staffId` path → `404`.

### Implementation notes (3.2 slice 4)

| Topic | Behaviour |
|-------|-----------|
| Order of checks | Authentication → permission (before the body is read, TD-21) → staff visible? (`404`) → self (`422`) → rank (`403`) → manager's branches (`403`) → role/branch fit (`422`) → last ORG_ADMIN (`422`) |
| `organizationId` on create | Non-SUPER_ADMIN: must be absent (`400`). SUPER_ADMIN: required for organization roles, absent for `SUPER_ADMIN`; unknown organization → `400` (`organizationId`: "does not exist"); inactive organization → `403 ORGANIZATION_INACTIVE` |
| `email` already used by another account | `400`, field `email`: "is already used by another account" |
| `PUT …/role` to the same role | `400`, field `roleCode`: "is already the staff member's role" (no sessions revoked) |
| Platform ↔ organization role | `SUPER_ADMIN` cannot become an organization role and vice versa → `422 ORGANIZATION_INVALID_BRANCH_ASSIGNMENT` |
| `branchIds` omitted on `PUT …/role` | Current assignments kept; the new role must fit them |
| `PUT …/branches` | Increments the staff member's `version` (optimistic locking covers assignments) |
| Deactivate an inactive / reactivate an active staff member | `409 SHARED_CONFLICT` |
| `GET /staff` | Filters and sort (`fullName`, `username`, `createdAt`, `lastLoginAt`) are applied in memory over the organization's staff (≤ 50, AS-30); other sort fields → `400` |
| Last ORG_ADMIN | Only for an **active** organization (ADR-047); organization row locked first, active admins counted with a locking read (`FOR SHARE`); `LastOrgAdminConcurrencyIT` |
| Temporary password | `crumpet-lagoon-velvet-orbit-42` format, 18–42 characters, from the 7,772 usable EFF words (ADR-051) |

## 5. Audit

| Action | Entity | Snapshot (never passwords, hashes, tokens) |
|--------|--------|--------------------------------------------|
| `STAFF_CREATED` | `STAFF_USER/<id>` | after: username, fullName, role, branchIds |
| `STAFF_UPDATED` | `STAFF_USER/<id>` | changed profile fields |
| `STAFF_ROLE_CHANGED` | `STAFF_USER/<id>` | before/after role (and branchIds if changed), `sessionsRevoked` |
| `STAFF_BRANCHES_CHANGED` | `STAFF_USER/<id>` | before/after branchIds |
| `STAFF_DEACTIVATED` / `STAFF_REACTIVATED` | `STAFF_USER/<id>` | before/after active, `sessionsRevoked`, reason in summary |
| `STAFF_UNLOCKED` | `STAFF_USER/<id>` | before: failedLoginCount, lockedUntil |
| `STAFF_PASSWORD_RESET` | `STAFF_USER/<id>` | after: passwordChangeRequired, temporaryPasswordExpiresAt, `sessionsRevoked` |
| `STAFF_SESSION_REVOKED` | `STAFF_SESSION/<id>` | staffUserId |
| `STAFF_SESSIONS_REVOKED` | `STAFF_USER/<id>` | `sessionsRevoked` |

Actor = the signed-in manager/admin (`STAFF:<id>` with role); scope = the target's organization (and the branch for branch-scoped calls).
