# BakeFlow – Organization API

> **Module:** 3.2 `organization` · **Status:** Implemented 08-Dec-2026 (3.2) · **Requirements:** FR-ADM-01, FR-ADM-16, AS-02 – AS-04, NFR-34 · **Decisions:** ADR-044, ADR-049, ADR-050 · **Error format:** [error-response-format.md](error-response-format.md) · **Permissions:** [permission-matrix.md](../06-security/permission-matrix.md)

## Table of Contents

1. [Overview](#1-overview)
2. [Common Rules](#2-common-rules)
3. [Response Bodies](#3-response-bodies)
4. [Platform Endpoints (SUPER_ADMIN)](#4-platform-endpoints-super_admin)
5. [Own Organization Endpoints](#5-own-organization-endpoints)
6. [Settings Endpoints](#6-settings-endpoints)
7. [Error Codes](#7-error-codes)

---

## 1. Overview

| Method | URL (prefix `/api/v1`) | Permission | Notes |
|--------|------------------------|------------|-------|
| `GET` | `/platform/organizations` | `ORGANIZATION_ORGANIZATION_MANAGE` | All organizations (SUPER_ADMIN) |
| `POST` | `/platform/organizations` | `ORGANIZATION_ORGANIZATION_MANAGE` | Creates organization **and** its settings row with defaults |
| `GET` | `/platform/organizations/{organizationId}` | `ORGANIZATION_ORGANIZATION_MANAGE` | |
| `PUT` | `/platform/organizations/{organizationId}` | `ORGANIZATION_ORGANIZATION_MANAGE` | Profile |
| `POST` | `/platform/organizations/{organizationId}/deactivate` | `ORGANIZATION_ORGANIZATION_MANAGE` | Revokes all sessions of its staff; login blocked (OQ-46) |
| `POST` | `/platform/organizations/{organizationId}/reactivate` | `ORGANIZATION_ORGANIZATION_MANAGE` | |
| `GET` | `/platform/organizations/{organizationId}/branches` | `ORGANIZATION_ORGANIZATION_MANAGE` | Read-only support view |
| `GET` | `/organization` | `ORGANIZATION_PROFILE_VIEW` | The caller's own organization |
| `PUT` | `/organization` | `ORGANIZATION_PROFILE_MANAGE` | ORG_ADMIN edits own profile |
| `GET` | `/organization/settings` | `ORGANIZATION_SETTINGS_VIEW` | |
| `PUT` | `/organization/settings` | `ORGANIZATION_SETTINGS_MANAGE` | Optimistic locking |

Staff of an organization, including its first ORG_ADMIN, are created through the [staff API](staff-api.md) (SUPER_ADMIN passes `organizationId`).

## 2. Common Rules

- **Own organization** (`/organization…`) is always taken from the access token; there is no ID in the URL (ADR-049, coding-conventions §5.1). SUPER_ADMIN has no own-organization permission and gets `403 SHARED_FORBIDDEN` here (the permission check runs first; the service would answer `404` for an account without organization).
- **Optimistic locking:** every `PUT` body carries the `version` from the last read. A stale version returns `409 SHARED_CONFLICT` ("Someone else changed this record. Reload and try again."). The response contains the new `version`.
- **GSTIN:** 15 characters, upper case, format `NNAAAAANNNNAXZC`, valid check digit, state code `33` (Tamil Nadu, AS-03). Lower-case input is upper-cased before validation.
- **Audit:** `ORGANIZATION_CREATED`, `ORGANIZATION_UPDATED`, `ORGANIZATION_DEACTIVATED`, `ORGANIZATION_REACTIVATED`, `ORGANIZATION_SETTINGS_UPDATED`, with before/after snapshots of the changed fields.
- All timestamps are UTC ISO-8601; money values are strings (`"500.00"`).

## 3. Response Bodies

### `OrganizationResponse`

```json
{
  "id": 1,
  "legalName": "Chennai Delights Foods Private Limited",
  "displayName": "Chennai Delights Bakery",
  "gstin": "33AABCC1234D1ZI",
  "stateCode": "33",
  "stateName": "Tamil Nadu",
  "address": { "line1": "12, 2nd Avenue", "line2": "Anna Nagar", "city": "Chennai", "pincode": "600040" },
  "phone": "+914423456789",
  "email": "accounts@chennaidelights.in",
  "active": true,
  "version": 3,
  "createdAt": "2026-12-08T04:30:00Z",
  "updatedAt": "2026-12-08T05:10:00Z"
}
```

### `OrganizationSettingsResponse`

```json
{
  "adjustmentApprovalQtyThreshold": 5,
  "adjustmentApprovalValueThreshold": "500.00",
  "checkoutReservationMinutes": 15,
  "onlineSaleCutoffMinutes": 120,
  "nearExpiryHours": 4,
  "noShowRefundPolicy": "FULL_REFUND",
  "noShowRefundPercent": null,
  "version": 0,
  "updatedAt": "2026-12-08T04:30:00Z"
}
```

---

## 4. Platform Endpoints (SUPER_ADMIN)

### POST /platform/organizations

```json
{
  "legalName": "Chennai Delights Foods Private Limited",
  "displayName": "Chennai Delights Bakery",
  "gstin": "33AABCC1234D1ZI",
  "address": { "line1": "12, 2nd Avenue", "line2": "Anna Nagar", "city": "Chennai", "pincode": "600040" },
  "phone": "+914423456789",
  "email": "accounts@chennaidelights.in"
}
```

| Field | Rules |
|-------|-------|
| `legalName` | Required, 1–200 |
| `displayName` | Required, 1–150 |
| `gstin` | Required, valid GSTIN with state `33` |
| `address.line1`, `address.city` | Required, ≤ 150 / ≤ 80 |
| `address.line2` | Optional, ≤ 150 |
| `address.pincode` | Required, six digits, not starting with 0 |
| `phone` | Required, E.164 (`+91…`) |
| `email` | Required, valid email, ≤ 254 |

| Status | Code | When |
|--------|------|------|
| `201` | – | `OrganizationResponse`; `Location: /api/v1/platform/organizations/{id}`; settings row created with defaults |
| `400` | `SHARED_VALIDATION_FAILED` | Field errors (for example `gstin`: "is not a valid Tamil Nadu GSTIN") |
| `409` | `ORGANIZATION_GSTIN_TAKEN` | Another organization uses this GSTIN |
| `401` / `403` | `SHARED_UNAUTHORIZED` / `SHARED_FORBIDDEN` | Not signed in / not SUPER_ADMIN |

### GET /platform/organizations

`?active=true|false` (optional), `?page=0&size=20&sort=displayName,asc`. Returns the standard page envelope of `OrganizationResponse`.

### GET /platform/organizations/{organizationId} · PUT /platform/organizations/{organizationId}

`PUT` body = the `POST` body plus `version`. `404 SHARED_RESOURCE_NOT_FOUND` for unknown IDs; `409 SHARED_CONFLICT` for a stale version; `409 ORGANIZATION_GSTIN_TAKEN`.

### POST /platform/organizations/{organizationId}/deactivate · /reactivate

Body `{ "version": 3 }`. Deactivation sets `is_active = false`, revokes every active session of the organization's staff (reason `ADMIN_REVOKED`), and from then on login and refresh fail with the generic errors (`StaffLoginEligibility`, ADR-050). Returns `200 OrganizationResponse`. Deactivating an already inactive organization, or reactivating an active one: `409 SHARED_CONFLICT`.

### GET /platform/organizations/{organizationId}/branches

*(Implemented with the branch API in 3.2 slice 3.)*

Read-only list of `BranchResponse` ([branch API](branch-api.md#3-response-bodies)) for support. SUPER_ADMIN cannot change branches (ORG_ADMIN does).

---

## 5. Own Organization Endpoints

### GET /organization

Any staff member with `ORGANIZATION_PROFILE_VIEW` (ORG_ADMIN, BRANCH_MANAGER, BRANCH_STAFF): `200 OrganizationResponse`. SUPER_ADMIN: `403 SHARED_FORBIDDEN`. Caller's organization inactive: `403 ORGANIZATION_INACTIVE` (checked from current data on every request; applies to all `/organization…` endpoints).

### PUT /organization

ORG_ADMIN only. Body as `POST /platform/organizations` plus `version`. Changing the **GSTIN** is allowed (correction) but audited with before/after; invoices already issued keep the GSTIN they were issued with (snapshot in 3.8).

| Status | Code | When |
|--------|------|------|
| `200` | – | Updated `OrganizationResponse` |
| `400` | `SHARED_VALIDATION_FAILED` | Field errors |
| `409` | `SHARED_CONFLICT` / `ORGANIZATION_GSTIN_TAKEN` | Stale version / GSTIN used elsewhere |

---

## 6. Settings Endpoints

### GET /organization/settings

ORG_ADMIN and BRANCH_MANAGER (`ORGANIZATION_SETTINGS_VIEW`): `200 OrganizationSettingsResponse`. Other modules read settings server-side through `OrganizationSettingsApi`, not over HTTP.

### PUT /organization/settings

ORG_ADMIN only (`ORGANIZATION_SETTINGS_MANAGE`).

```json
{
  "adjustmentApprovalQtyThreshold": 5,
  "adjustmentApprovalValueThreshold": "500.00",
  "checkoutReservationMinutes": 15,
  "onlineSaleCutoffMinutes": 120,
  "nearExpiryHours": 4,
  "noShowRefundPolicy": "PARTIAL_REFUND",
  "noShowRefundPercent": "50.00",
  "version": 0
}
```

| Field | Rules (same as the database checks, data-dictionary §5) |
|-------|---------------------------------------------------------|
| `adjustmentApprovalQtyThreshold` | Integer 0 – 10,000 |
| `adjustmentApprovalValueThreshold` | Decimal string, 0.00 – 1,000,000.00, two decimals |
| `checkoutReservationMinutes` | Integer 5 – 60 |
| `onlineSaleCutoffMinutes` | Integer 0 – 1,440 |
| `nearExpiryHours` | Integer 1 – 72 (3.6: inventory near-expiry alert window, default 4, OQ-63) |
| `noShowRefundPolicy` | `FULL_REFUND`, `PARTIAL_REFUND` or `NO_REFUND` |
| `noShowRefundPercent` | Required only for `PARTIAL_REFUND`, decimal string between 0 and 100 exclusive; must be `null` otherwise |
| `version` | Required |

| Status | Code | When |
|--------|------|------|
| `200` | – | Updated `OrganizationSettingsResponse` |
| `400` | `SHARED_VALIDATION_FAILED` | For example `noShowRefundPercent`: "is required for a partial refund" |
| `409` | `SHARED_CONFLICT` | Stale version |

Audit `ORGANIZATION_SETTINGS_UPDATED` with before/after of the changed fields only. Changes apply to new operations from the next request (for example a reservation already created keeps its expiry).

---

## 7. Error Codes

Module error codes (`OrganizationErrorCode`), shared by the organization, branch and staff APIs:

| `code` | Status | `detail` (example) |
|--------|--------|--------------------|
| `ORGANIZATION_GSTIN_TAKEN` | 409 | `This GSTIN is already registered for another organization.` |
| `ORGANIZATION_INACTIVE` | 403 | `Your organization is inactive. Contact the platform administrator.` (every request of its staff, and actions inside an inactive organization) |
| `ORGANIZATION_BRANCH_CODE_TAKEN` | 409 | `Branch code ANN is already used in this organization (codes are never reused).` |
| `ORGANIZATION_BRANCH_NAME_TAKEN` | 409 | `A branch named Anna Nagar already exists.` |
| `ORGANIZATION_BRANCH_ACCESS_DENIED` | 403 | `You are not assigned to this branch.` |
| `ORGANIZATION_BRANCH_INACTIVE` | 409 | `This branch is inactive; changes are not possible until it is reactivated.` (writes to a deactivated branch; reads stay allowed for ORG_ADMIN) |
| `ORGANIZATION_STAFF_USERNAME_TAKEN` | 409 | `This username is already taken.` |
| `ORGANIZATION_STAFF_MANAGEMENT_DENIED` | 403 | `You are not allowed to manage this staff member or assign this role or branch.` |
| `ORGANIZATION_SELF_MANAGEMENT_DENIED` | 422 | `You cannot change your own role, branches, status, lock or password here.` |
| `ORGANIZATION_LAST_ORG_ADMIN` | 422 | `An organization must keep at least one active organization administrator.` |
| `ORGANIZATION_INVALID_BRANCH_ASSIGNMENT` | 422 | `Branch managers and staff need at least one active branch of this organization; organization admins have none.` |

Shared codes used: `SHARED_VALIDATION_FAILED`, `SHARED_RESOURCE_NOT_FOUND`, `SHARED_CONFLICT`, `SHARED_UNAUTHORIZED`, `SHARED_FORBIDDEN`, `SHARED_DATA_CONFLICT` (database constraint race, for example two admins creating the same branch code at once).
