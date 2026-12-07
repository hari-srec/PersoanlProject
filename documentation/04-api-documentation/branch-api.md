# BakeFlow – Branch API

> **Module:** 3.2 `organization` · **Status:** Accepted 07-Dec-2026 (implementation in progress) · **Requirements:** FR-ADM-02, BR-14, NFR-15 · **Decisions:** ADR-010, ADR-045, ADR-046, ADR-048 · **Error codes:** [organization-api.md §7](organization-api.md#7-error-codes) · **Access model:** [branch-access-control.md](../06-security/branch-access-control.md)

## Table of Contents

1. [Overview](#1-overview)
2. [Common Rules](#2-common-rules)
3. [Response Bodies](#3-response-bodies)
4. [Endpoints](#4-endpoints)

---

## 1. Overview

| Method | URL (prefix `/api/v1`) | Annotation / permission | Branch check |
|--------|------------------------|-------------------------|--------------|
| `GET` | `/branches` | `ORGANIZATION_BRANCH_VIEW` | Returns only branches the caller may access |
| `POST` | `/branches` | `ORGANIZATION_BRANCH_MANAGE` | – (organization level) |
| `GET` | `/branches/{branchId}` | `@RequiresBranchPermission(ORGANIZATION_BRANCH_VIEW)` | Yes |
| `PUT` | `/branches/{branchId}` | `@RequiresBranchWritePermission(ORGANIZATION_BRANCH_MANAGE)` | Yes, branch must be active |
| `PUT` | `/branches/{branchId}/opening-hours` | `@RequiresBranchWritePermission(ORGANIZATION_BRANCH_MANAGE)` | Yes, branch must be active |
| `POST` | `/branches/{branchId}/deactivate` | `@RequiresBranchWritePermission(ORGANIZATION_BRANCH_MANAGE)` | Yes, branch must be active |
| `POST` | `/branches/{branchId}/reactivate` | `@RequiresBranchPermission(ORGANIZATION_BRANCH_MANAGE)` + `@InactiveBranchAllowed` | Yes (the only write allowed on an inactive branch) |
| `GET` | `/branches/{branchId}/staff` | `@RequiresBranchPermission(ORGANIZATION_STAFF_VIEW)` | Yes (implemented with the staff API in 3.2 slice 4) |

## 2. Common Rules

- **Branch check (ADR-048):** evaluated from **current** database data on every request (organization active, branch, assignments; cached at most for one request). Branch unknown **or in another organization → `404 SHARED_RESOURCE_NOT_FOUND`**; branch of the caller's organization but not assigned (or inactive, for branch roles) → `403 ORGANIZATION_BRANCH_ACCESS_DENIED`; caller's organization inactive → `403 ORGANIZATION_INACTIVE`. SUPER_ADMIN holds no branch permission and gets `403 SHARED_FORBIDDEN` (use `/platform/organizations/{id}/branches`). Permission and branch scope are checked **before** the request body is read, so callers who may not act never receive field errors (TD-21).
- **Inactive branches:** reads stay allowed for ORG_ADMIN (history, reports); every write is rejected with **`409 ORGANIZATION_BRANCH_INACTIVE`** (the request is valid but conflicts with the branch's current state; reactivation resolves it), except reactivation itself.
- **Code (ADR-045):** exactly three capital letters; unique per organization **including deactivated branches**; never reused; **cannot be changed** (there is no `code` field in `PUT`).
- **Opening hours (ADR-046):** seven entries, Monday (1) to Sunday (7), times in IST `HH:mm`, `opensAt < closesAt`, or `closed: true`.
- **Optimistic locking** with `version`; stale → `409 SHARED_CONFLICT`.
- **Audit:** `BRANCH_CREATED`, `BRANCH_UPDATED`, `BRANCH_OPENING_HOURS_UPDATED`, `BRANCH_DEACTIVATED`, `BRANCH_REACTIVATED` (scope: organization and branch).

## 3. Response Bodies

### `BranchResponse`

```json
{
  "id": 1,
  "code": "ANN",
  "name": "Anna Nagar",
  "address": { "line1": "12, 2nd Avenue", "line2": null, "city": "Chennai", "pincode": "600040" },
  "phone": "+914426161234",
  "hasPickup": true,
  "hasDelivery": false,
  "active": true,
  "openingHours": [
    { "dayOfWeek": 1, "closed": false, "opensAt": "06:30", "closesAt": "22:00" },
    { "dayOfWeek": 2, "closed": false, "opensAt": "06:30", "closesAt": "22:00" },
    { "dayOfWeek": 3, "closed": false, "opensAt": "06:30", "closesAt": "22:00" },
    { "dayOfWeek": 4, "closed": false, "opensAt": "06:30", "closesAt": "22:00" },
    { "dayOfWeek": 5, "closed": false, "opensAt": "06:30", "closesAt": "22:00" },
    { "dayOfWeek": 6, "closed": false, "opensAt": "06:30", "closesAt": "22:30" },
    { "dayOfWeek": 7, "closed": false, "opensAt": "07:00", "closesAt": "21:00" }
  ],
  "version": 0,
  "createdAt": "2026-12-08T04:35:00Z",
  "updatedAt": "2026-12-08T04:35:00Z"
}
```

`GET /branches` returns `BranchSummaryResponse` items (`id`, `code`, `name`, `active`) to keep the list and the header branch switcher light.

---

## 4. Endpoints

### GET /branches

| Caller | Result |
|--------|--------|
| ORG_ADMIN | Branches of the organization; `?active=true|false|all` (**default `true`**, so deactivated branches are hidden from the switcher; the admin branch list asks for `all`) |
| BRANCH_MANAGER, BRANCH_STAFF | Only **assigned and active** branches (this list drives the header branch switcher); the `active` parameter is ignored |
| SUPER_ADMIN | `403 SHARED_FORBIDDEN` (no branch permission; use the platform endpoint) |

Sorted by `code`. No pagination (at most 10 branches, AS-30).

### POST /branches

ORG_ADMIN. Body = `BranchResponse` fields without `id`, `active`, `version`, timestamps. `openingHours` is optional; when missing, every day defaults to 07:00–21:00.

| Field | Rules |
|-------|-------|
| `code` | Required, `^[A-Z]{3}$` (lower case is rejected, not converted, to avoid surprises in invoice numbers) |
| `name` | Required, 1–100, unique in the organization |
| `address.*`, `phone` | As for organizations |
| `hasPickup` / `hasDelivery` | Optional booleans, defaults `true` / `false` |
| `openingHours` | Optional; if present exactly 7 entries, days 1–7 once each |

| Status | Code | When |
|--------|------|------|
| `201` | – | `BranchResponse`; `Location: /api/v1/branches/{id}` |
| `400` | `SHARED_VALIDATION_FAILED` | Field errors, for example `code`: "must be exactly three capital letters" |
| `409` | `ORGANIZATION_BRANCH_CODE_TAKEN` / `ORGANIZATION_BRANCH_NAME_TAKEN` | Duplicate (also against deactivated branches) |
| `403` | `ORGANIZATION_INACTIVE` | The organization is inactive |

### GET /branches/{branchId}

`200 BranchResponse`; `404` / `403` per the branch check.

### PUT /branches/{branchId}

ORG_ADMIN. Body: `name`, `address`, `phone`, `hasPickup`, `hasDelivery`, `version` (**no `code`**; a `code` property in the body is rejected with `400`, field `code`: "cannot be changed"). `200 BranchResponse`; `409 SHARED_CONFLICT`, `409 ORGANIZATION_BRANCH_NAME_TAKEN`.

### PUT /branches/{branchId}/opening-hours

ORG_ADMIN. Body `{ "openingHours": [ …7 entries… ], "version": 4 }` (the branch's version). Validation: 7 entries, each day once, `closed` entries without times, open entries `opensAt < closesAt`. `200 BranchResponse`. Changes apply from the next no-show run (3.11).

### POST /branches/{branchId}/deactivate · /reactivate

ORG_ADMIN. Body `{ "version": 4 }`. Deactivation keeps staff assignments (so reactivation restores access). From the next request: branch roles have no access to the branch; ORG_ADMIN can still read its data; every write to it returns `409 ORGANIZATION_BRANCH_INACTIVE`. Staff assigned **only** to this branch stay active but have no branch access; they can still log in (UI: "You are not assigned to an active branch"), and the admin staff list flags them (`hasActiveBranch: false`). Deactivating an inactive branch returns `409 ORGANIZATION_BRANCH_INACTIVE`; reactivating an active branch returns `409 SHARED_CONFLICT` ("The branch is already active.").

### GET /branches/{branchId}/staff

ORG_ADMIN and BRANCH_MANAGER (branch check applies, so a manager sees only their own branches' staff). Returns `StaffSummaryResponse` items ([staff API](staff-api.md#3-response-bodies)) of staff assigned to this branch, active and inactive, sorted by full name.
