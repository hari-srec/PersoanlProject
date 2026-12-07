# BakeFlow – Authentication API (Staff)

> **Module:** 3.1 `auth` · **Status:** DESIGN approved 07-Dec-2026 (implementation in progress) · **Requirements:** FR-ADM-13, NFR-13, NFR-14, NFR-19 · **Decisions:** [ADR-023](../02-system-design/design-decisions.md#adr-023--jwt-with-spring-security-resource-server-nimbus-not-jjwt), [ADR-024](../02-system-design/design-decisions.md#adr-024--token-storage-in-the-browser-and-same-origin-deployment), ADR-035 – ADR-043 · **Error format:** [error-response-format.md](error-response-format.md)

## Table of Contents

1. [Overview](#1-overview)
2. [Common Rules](#2-common-rules)
3. [Shared Response Bodies](#3-shared-response-bodies)
4. [POST /auth/staff/login](#4-post-authstafflogin)
5. [POST /auth/staff/refresh](#5-post-authstaffrefresh)
6. [POST /auth/staff/logout](#6-post-authstafflogout)
7. [GET /auth/staff/me](#7-get-authstaffme)
8. [POST /auth/staff/me/password](#8-post-authstaffmepassword)
9. [Error Codes of This Module](#9-error-codes-of-this-module)
10. [Behaviour of All Other Endpoints](#10-behaviour-of-all-other-endpoints)

---

## 1. Overview

| Method | URL (prefix `/api/v1`) | Authentication | Permission | Success |
|--------|------------------------|----------------|------------|---------|
| `POST` | `/auth/staff/login` | None (public) + allowed `Origin` | – | `200` tokens + refresh cookie |
| `POST` | `/auth/staff/refresh` | Refresh cookie + allowed `Origin` | – | `200` new tokens + rotated cookie |
| `POST` | `/auth/staff/logout` | Refresh cookie + allowed `Origin` | – | `204`, cookie cleared |
| `GET` | `/auth/staff/me` | Bearer access token | `AUTH_PROFILE_VIEW_OWN` | `200` profile |
| `POST` | `/auth/staff/me/password` | Bearer access token | `AUTH_PASSWORD_CHANGE_OWN` | `200` new tokens + new cookie |

Customer authentication (3.9) will use a separate family, `/api/v1/auth/customer/…`, with its own cookie (ADR-009).

## 2. Common Rules

**Access token.** A JWT (HS256), valid for **15 minutes**, sent as `Authorization: Bearer <token>`. The frontend keeps it **in memory only** (ADR-024).

**Refresh cookie.** Set by login, refresh and password change:

```http
Set-Cookie: bakeflow_staff_refresh=Q2hvY29sYXRlUGFzdHJ5LTQyLWZha2UtZXhhbXBsZQ; Path=/api/v1/auth/staff; Max-Age=43200; HttpOnly; Secure; SameSite=Strict
```

| Attribute | Value | Why |
|-----------|-------|-----|
| Name | `bakeflow_staff_refresh` | Staff only; customers get their own cookie in 3.9 |
| Value | 43-character random token (opaque) | Only its SHA-256 hash is stored (ADR-037) |
| `Path` | `/api/v1/auth/staff` | Sent only to the staff auth endpoints, never to business APIs |
| `Max-Age` | Seconds until the session's absolute end (12 h at login, OQ-29) | The cookie disappears with the session |
| `HttpOnly` | yes | JavaScript cannot read it (XSS) |
| `Secure` | yes; `dev` profile: no | HTTPS only. Some browsers reject `Secure` on `http://localhost` |
| `SameSite` | `Strict` | Never sent on cross-site requests (CSRF, ADR-038) |

**Origin check.** `login`, `refresh` and `logout` require an `Origin` header that is on the allow-list; requests **without** `Origin` are rejected with `403 AUTH_ORIGIN_REJECTED` in the standard error format, with `Cache-Control: no-store` (`bakeflow.auth.allowed-origins`, for example `http://localhost:5173` in development). Browsers send it automatically. Non-browser clients must add it, for example `curl -H 'Origin: http://localhost:5173'`.

**Caching.** Responses from login, refresh, logout, `/me` and password change (including errors) carry `Cache-Control: no-store`.

**Usernames** are trimmed and converted to lower case before look-up; they are stored in lower case and are unique regardless of case.

**Correlation ID.** As everywhere: `X-Correlation-Id` is returned and appears as `traceId` in errors.

## 3. Shared Response Bodies

### 3.1 `AuthTokenResponse` (login, refresh, password change)

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOiJiYWtlZmxvdyIsInN1YiI6IjEyIn0.c2lnbmF0dXJl",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "accessTokenExpiresAt": "2026-12-15T05:57:07Z",
  "sessionExpiresAt": "2026-12-15T17:42:07Z",
  "user": { "…": "StaffProfileResponse, see 3.2" }
}
```

| Field | Type | Description |
|-------|------|-------------|
| `accessToken` | string | JWT for the `Authorization` header |
| `tokenType` | string | Always `Bearer` |
| `expiresIn` | integer | Seconds until the access token expires (900) |
| `accessTokenExpiresAt` | string (UTC) | Same moment as an ISO-8601 instant |
| `sessionExpiresAt` | string (UTC) | Absolute end of the session; after this a new login is needed |
| `user` | object | The signed-in staff member (3.2), so a page reload needs only one call |

### 3.2 `StaffProfileResponse` (`user` above, and `GET /me`)

```json
{
  "id": 12,
  "username": "karthik.tn",
  "fullName": "Karthik Raman",
  "email": "karthik@chennaidelights.in",
  "organizationId": 1,
  "role": { "code": "BRANCH_MANAGER", "name": "Branch manager", "scope": "BRANCH" },
  "permissions": ["AUTH_PASSWORD_CHANGE_OWN", "AUTH_PROFILE_VIEW_OWN"],
  "passwordChangeRequired": false
}
```

| Field | Type | Description |
|-------|------|-------------|
| `id` | integer | Staff user ID |
| `username` | string | Login name (lower case) |
| `fullName` | string | Display name |
| `email` | string or `null` | Optional |
| `organizationId` | integer or `null` | `null` for SUPER_ADMIN |
| `role` | object | `code`, display `name` and data `scope` (`SYSTEM`, `ORGANIZATION`, `BRANCH`) |
| `permissions` | string[] | Effective permissions, sorted. **For showing or hiding UI only**; the server checks every request. While `passwordChangeRequired` is true, only the two "own" permissions are listed |
| `passwordChangeRequired` | boolean | When true, the UI must send the user to the change-password screen |

Branch assignments are added to this response in 3.2.

---

## 4. POST /auth/staff/login

Exchanges username and password for an access token and a refresh cookie, and creates a new session.

**Request**

```http
POST /api/v1/auth/staff/login HTTP/1.1
Origin: http://localhost:5173
Content-Type: application/json

{ "username": "karthik.tn", "password": "tray of warm buns at six" }
```

| Field | Rules |
|-------|-------|
| `username` | Required, 1–50 characters |
| `password` | Required, 1–64 characters. The password policy is **not** applied at login. A password over 72 UTF-8 bytes cannot match any stored hash and is treated as a failed login |

**Responses**

| Status | Code | When | Body / headers |
|--------|------|------|----------------|
| `200` | – | Credentials correct, account active and not locked | `AuthTokenResponse`; `Set-Cookie` refresh cookie |
| `400` | `SHARED_VALIDATION_FAILED` | Missing or too-long field | `errors` per field |
| `400` | `SHARED_MALFORMED_REQUEST` | Body is not JSON | – |
| `401` | `AUTH_LOGIN_FAILED` | **Any** failure: unknown username, wrong password, locked account or inactive account. Identical status, code, message and similar timing; the real reason goes only to the audit log | `detail`: `Invalid username or password, or the account is temporarily locked. Try again later or contact your manager.` |
| `403` | `AUTH_ORIGIN_REJECTED` | `Origin` missing or not on the allow-list | – |

**Audit reason.** Every `LOGIN_FAILED` entry has `reason` in its after-snapshot and the summary: `UNKNOWN_USERNAME`, `WRONG_PASSWORD`, `ACCOUNT_LOCKED` or `ACCOUNT_INACTIVE`. This is the only place the real reason appears.

**Side effects**

| Outcome | Database | Audit (`action`, actor) |
|---------|----------|-------------------------|
| Success | New `staff_session` and `staff_refresh_token`; `failed_login_count = 0`, `locked_until = NULL`, `last_login_at = now` | `LOGIN_SUCCEEDED`, actor `STAFF:<id>` with role; after snapshot `{ "sessionId": 345 }` |
| Wrong password | `failed_login_count + 1` (restarts at 1 if the last failure is older than 15 min) | `LOGIN_FAILED`, actor `ANONYMOUS`, entity `STAFF_USER/<id>`, snapshot `{ "reason": "WRONG_PASSWORD", "failedLoginCount": 3 }` |
| 5th failure in the window | Also `locked_until = now + 15 min` | `LOGIN_FAILED` **and** `ACCOUNT_LOCKED` (snapshot `{ "lockedUntil": "…Z" }`) |
| Unknown username | – | `LOGIN_FAILED`, actor `ANONYMOUS`, entity ID `NULL`, reason `UNKNOWN_USERNAME`. **The typed username is not stored** |
| Inactive account | – | `LOGIN_FAILED`, reason `ACCOUNT_INACTIVE` |
| Locked account (**even with the correct password**) | **Nothing changes**: the account stays locked, `failed_login_count` and `locked_until` are not reset, no session is created. The password is still checked for timing; the result is ignored | `LOGIN_FAILED` with reason `ACCOUNT_LOCKED` |

---

## 5. POST /auth/staff/refresh

Rotates the refresh token and returns a new access token. Used on page load and after a `401`.

**Request**

```http
POST /api/v1/auth/staff/refresh HTTP/1.1
Origin: http://localhost:5173
Cookie: bakeflow_staff_refresh=Q2hvY29sYXRlUGFzdHJ5LTQyLWZha2UtZXhhbXBsZQ
```

No body.

**Responses**

| Status | Code | When | Body / headers |
|--------|------|------|----------------|
| `200` | – | Token valid, unused, session active and not expired, account active | `AuthTokenResponse` (same session, new access token); `Set-Cookie` with the **new** refresh token; `Max-Age` = remaining session time |
| `401` | `AUTH_REFRESH_TOKEN_INVALID` | Cookie missing, unknown, expired, session revoked or expired, account inactive, **or the token was already used (reuse)** | `detail`: `Your session has ended. Please sign in again.`; `Set-Cookie` clearing the cookie (`Max-Age=0`) |
| `403` | `AUTH_ORIGIN_REJECTED` | `Origin` missing or not on the allow-list | Cookie not touched |

**Side effects**

| Outcome | Database | Audit |
|---------|----------|-------|
| Success | Old token `used_at = now`; new token row; `staff_session.last_refreshed_at = now` | None. Refreshes are routine; the session row records them |
| Reuse (token already used, or its session already revoked) | Session revoked with `REUSE_DETECTED` (if not already revoked) | `REFRESH_TOKEN_REUSE_DETECTED`, actor `ANONYMOUS`, entity `STAFF_SESSION/<id>`, snapshot `{ "staffUserId": 12 }` |

The role, organization and active flag are read from the database on every refresh, so changes (3.2) reach the access token within 15 minutes at most.

---

## 6. POST /auth/staff/logout

Ends the current session. Works even if the access token has expired.

**Request**

```http
POST /api/v1/auth/staff/logout HTTP/1.1
Origin: http://localhost:5173
Cookie: bakeflow_staff_refresh=Q2hvY29sYXRlUGFzdHJ5LTQyLWZha2UtZXhhbXBsZQ
```

**Responses**

| Status | Code | When | Body / headers |
|--------|------|------|----------------|
| `204` | – | Always when `Origin` is allowed, even if the cookie is missing, invalid or already revoked (logout is idempotent) | `Set-Cookie: bakeflow_staff_refresh=; Path=/api/v1/auth/staff; Max-Age=0; HttpOnly; Secure; SameSite=Strict` |
| `403` | `AUTH_ORIGIN_REJECTED` | `Origin` missing or not allowed | – |

**Side effects:** if the cookie belongs to an active session, the session is revoked with `LOGOUT` and audited as `LOGOUT` (actor `STAFF:<id>`, entity `STAFF_SESSION/<id>`). The access token stays technically valid until it expires (at most 15 minutes); the frontend discards it immediately.

---

## 7. GET /auth/staff/me

Returns the signed-in staff member, read fresh from the database.

```http
GET /api/v1/auth/staff/me HTTP/1.1
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9…
```

| Status | Code | When |
|--------|------|------|
| `200` | – | `StaffProfileResponse` |
| `401` | `SHARED_UNAUTHORIZED` | Missing, expired, invalid or wrong-type access token. Always the same body (`detail`: `Authentication is required.`) and `WWW-Authenticate: Bearer` without `error_description`; the reason is logged at DEBUG only |

Allowed while a password change is required.

---

## 8. POST /auth/staff/me/password

Changes the signed-in user's own password. Ends **all** the user's sessions, including the current one, and starts a fresh session, so other devices are signed out and the new access token no longer carries `pcr`.

**Request**

```http
POST /api/v1/auth/staff/me/password HTTP/1.1
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9…
Content-Type: application/json

{ "currentPassword": "tray of warm buns at six", "newPassword": "cardamom rusk for the night shift" }
```

| Field | Rules |
|-------|-------|
| `currentPassword` | Required, 1–64 characters |
| `newPassword` | Required; password policy (ADR-039): 12–64 characters **and at most 72 bytes in UTF-8**, not on the common-password list, does not contain the username, differs from the current password |

**Responses**

| Status | Code | When | Body / headers |
|--------|------|------|----------------|
| `200` | – | Password changed | `AuthTokenResponse` for the **new** session; `Set-Cookie` with its refresh token |
| `400` | `SHARED_VALIDATION_FAILED` | Missing fields | `errors` per field |
| `400` | `AUTH_PASSWORD_POLICY_VIOLATION` | `newPassword` breaks one or more policy rules | `errors`, one per broken rule, for example `[{ "field": "newPassword", "message": "must be at most 72 bytes in UTF-8" }]` |
| `401` | `SHARED_UNAUTHORIZED` | No valid access token | – |
| `422` | `AUTH_CURRENT_PASSWORD_INCORRECT` | `currentPassword` is wrong, **or the account is locked**; wrong attempts **count towards lockout** (ADR-040). Reaching the limit here also **revokes all the user's sessions** | `detail`: `The current password is incorrect, or the account is temporarily locked.` The frontend then refreshes; if that fails, it shows the login page |

Policy messages (field `newPassword`, code `AUTH_PASSWORD_POLICY_VIOLATION`): `must be at least 12 characters`, `must be at most 64 characters`, `must be at most 72 bytes in UTF-8 (Tamil letters and emoji take 3–4 bytes each)`, `is too common; choose a longer, less predictable passphrase`, `must not contain your username`, `is mostly an easy-to-guess word (such as the bakery's or a branch's name) with digits or symbols; use a passphrase of several words instead`, `must not be one character repeated`, `must not be a simple sequence such as 123456…, abcdef… or qwerty…`, `must be different from your current password`.

**Wrong current password:** audited as `PASSWORD_CHANGE_FAILED` (actor = the signed-in user, after-snapshot `{ "reason": "WRONG_CURRENT_PASSWORD", "failedLoginCount": n }`); the 5th failure also records `ACCOUNT_LOCKED` with `sessionsRevoked`.

**Side effects:** new `password_hash` and `password_changed_at`; `is_password_change_required = false`; every active session revoked with `PASSWORD_CHANGED`; a new session is created. Audit `PASSWORD_CHANGED` (actor `STAFF:<id>`, entity `STAFF_USER/<id>`; snapshots `{ "passwordChangeRequired": true }` → `{ "passwordChangeRequired": false, "sessionsRevoked": 2 }`), never a password or hash.

---

## 9. Error Codes of This Module

Defined in `com.bakeflow.auth.domain.AuthErrorCode`.

| `code` | Status | `title` | Typical `detail` |
|--------|--------|---------|------------------|
| `AUTH_LOGIN_FAILED` | 401 | Login failed | `Invalid username or password, or the account is temporarily locked. Try again later or contact your manager.` |
| `AUTH_REFRESH_TOKEN_INVALID` | 401 | Session ended | `Your session has ended. Please sign in again.` |
| `AUTH_ORIGIN_REJECTED` | 403 | Origin rejected | `This request must come from the BakeFlow application.` (standard Problem Details body, `Cache-Control: no-store`) |
| `AUTH_PASSWORD_CHANGE_REQUIRED` | 403 | Password change required | `You must change your password before continuing.` |
| `AUTH_PASSWORD_POLICY_VIOLATION` | 400 | Password does not meet the policy | `The new password does not meet the password rules.` (rules in `errors`) |
| `AUTH_CURRENT_PASSWORD_INCORRECT` | 422 | Current password incorrect | `The current password is incorrect, or the account is temporarily locked.` |

Shared codes used here: `SHARED_VALIDATION_FAILED`, `SHARED_MALFORMED_REQUEST`, `SHARED_UNAUTHORIZED`, `SHARED_FORBIDDEN`.

## 10. Behaviour of All Other Endpoints

From 3.1 on, the temporary Phase 2 security (TD-01) is replaced:

| Situation | Response |
|-----------|----------|
| Public endpoints (`/api/v1/system/**`, health, OpenAPI/Swagger, the three public auth endpoints) | Work without a token |
| Any other endpoint, no or invalid access token | `401 SHARED_UNAUTHORIZED` + `WWW-Authenticate: Bearer`. The frontend refreshes once and retries |
| Valid token, permission missing | `403 SHARED_FORBIDDEN` |
| Valid token with `pcr: true`, endpoint other than `/me` and `/me/password` | `403 AUTH_PASSWORD_CHANGE_REQUIRED` |
| Unknown path with a valid token | `404 SHARED_RESOURCE_NOT_FOUND` |

Unknown paths **without** a token return `401`, not `404`, so anonymous callers cannot discover which URLs exist.
