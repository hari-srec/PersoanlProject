# BakeFlow – Authentication Workflows (Staff)

> **Module:** 3.1 `auth` · **Status:** DESIGN approved 07-Dec-2026 (implementation in progress) · **API:** [auth-api.md](../04-api-documentation/auth-api.md) · **Security design:** [authentication-and-authorization.md](../06-security/authentication-and-authorization.md)

Participants used in the diagrams:

| Name | Meaning |
|------|---------|
| **Browser** | The React SPA (`localhost:5173` in development; the Vite proxy forwards `/api`) |
| **API** | Spring Boot: security filter chain, controllers, `auth` application services |
| **DB** | MySQL: `staff_user`, `staff_session`, `staff_refresh_token`, `audit_log` |

## Table of Contents

1. [Login](#1-login)
2. [Calling an API and Refresh with Rotation](#2-calling-an-api-and-refresh-with-rotation)
3. [Refresh Token Reuse Detection](#3-refresh-token-reuse-detection)
4. [Logout](#4-logout)
5. [Lockout After Failed Logins](#5-lockout-after-failed-logins)
6. [First SUPER_ADMIN Bootstrap](#6-first-super_admin-bootstrap)
7. [Page Reload in the Browser](#7-page-reload-in-the-browser)
8. [Forced Password Change](#8-forced-password-change)
9. [Several Tabs and Concurrent Refresh](#9-several-tabs-and-concurrent-refresh)

---

## 1. Login

**Example:** Karthik (BRANCH_MANAGER, T. Nagar) opens BakeFlow at 6:30 AM.

```mermaid
sequenceDiagram
    actor U as Karthik
    participant B as Browser (SPA)
    participant A as API
    participant DB as MySQL
    U->>B: username "karthik.tn" + password
    B->>A: POST /api/v1/auth/staff/login {username, password}  Origin: http://localhost:5173
    A->>A: Origin on allow-list? (else 403 AUTH_ORIGIN_REJECTED)
    A->>DB: SELECT staff_user + role WHERE username = 'karthik.tn'
    A->>A: BCrypt check against stored hash (dummy hash if unknown) - always runs
    alt locked, inactive, unknown user or wrong password
        A->>DB: UPDATE failed_login_count (known, unlocked user with wrong password only)
        A->>DB: INSERT audit_log LOGIN_FAILED (ANONYMOUS, real reason in summary)
        A-->>B: 401 AUTH_LOGIN_FAILED (one generic message for every case)
    else active, not locked, password matches (BCrypt cost 12, about 250 ms)
        Note over A,DB: one transaction
        A->>DB: UPDATE failed_login_count=0, locked_until=NULL, last_login_at=now
        A->>DB: INSERT staff_session (expires_at = now + 12 h)
        A->>DB: INSERT staff_refresh_token (SHA-256 hash only)
        A->>DB: INSERT audit_log LOGIN_SUCCEEDED (STAFF:12, BRANCH_MANAGER)
        A->>A: sign JWT (sub=12, role, org, sid, exp = now + 15 min)
        A-->>B: 200 {accessToken, user} + Set-Cookie bakeflow_staff_refresh (HttpOnly, SameSite=Strict)
        B->>B: keep access token in memory, then show home page
    end
```

**Rules:** the failure path commits its counter update and audit row even though the response is an error. The service returns a result object; the controller turns it into the error response **after** the transaction commits (ADR-040).

---

## 2. Calling an API and Refresh with Rotation

**Example:** 15 minutes later Karthik opens the stock screen; the access token has just expired.

```mermaid
sequenceDiagram
    participant B as Browser (SPA)
    participant A as API
    participant DB as MySQL
    B->>A: GET /api/v1/... Authorization: Bearer (expired)
    A-->>B: 401 SHARED_UNAUTHORIZED (WWW-Authenticate: Bearer)
    Note over B: Axios interceptor: one refresh for all waiting requests (Web Locks across tabs)
    B->>A: POST /api/v1/auth/staff/refresh  Cookie + Origin
    A->>A: Origin on allow-list?
    A->>DB: SELECT staff_refresh_token WHERE token_hash = sha256(cookie) FOR UPDATE
    A->>DB: check: token unused, session active and not expired, staff active
    Note over A,DB: one transaction
    A->>DB: UPDATE old token SET used_at = now
    A->>DB: INSERT new staff_refresh_token (same session)
    A->>DB: UPDATE staff_session SET last_refreshed_at = now
    A->>A: sign new JWT (role and org re-read from DB)
    A-->>B: 200 {accessToken, user} + Set-Cookie (new token)
    B->>A: retry GET /api/v1/... with the new token
    A-->>B: 200 data
```

**Rules:** the request that hit `401` is retried **once**. If the refresh fails, the SPA clears its state and shows the login page with a return link. The `FOR UPDATE` row lock stops two simultaneous refreshes with the same token from both succeeding.

---

## 3. Refresh Token Reuse Detection

**Example:** malware copied Karthik's refresh cookie. The attacker refreshes first, then Karthik's browser refreshes with the now-used token.

```mermaid
sequenceDiagram
    participant X as Attacker
    participant B as Karthik's browser
    participant A as API
    participant DB as MySQL
    X->>A: POST /refresh  Cookie = token T1 (stolen)
    A->>DB: T1 unused, session 345 active
    A->>DB: T1.used_at = now, then INSERT T2
    A-->>X: 200 + T2 (the attacker now holds the session)
    B->>A: POST /refresh  Cookie = T1
    A->>DB: T1 found, used_at IS NOT NULL  -> reuse
    Note over A,DB: one transaction
    A->>DB: UPDATE staff_session 345 SET revoked_at = now, revoked_reason = 'REUSE_DETECTED'
    A->>DB: INSERT audit_log REFRESH_TOKEN_REUSE_DETECTED (ANONYMOUS, STAFF_SESSION/345)
    A-->>B: 401 AUTH_REFRESH_TOKEN_INVALID + clear cookie
    B->>B: show login page ("Your session has ended")
    X->>A: POST /refresh  Cookie = T2
    A->>DB: session 345 revoked
    A-->>X: 401 AUTH_REFRESH_TOKEN_INVALID
```

**Rules:** whichever side presents the old token second triggers detection. Both lose the session, and the attacker's access token dies within 15 minutes at most. Karthik logs in again; the audit entry lets the owner investigate. The same `401` is returned for every invalid-token case, so an attacker cannot tell reuse detection from expiry.

---

## 4. Logout

```mermaid
sequenceDiagram
    actor U as Priya
    participant B as Browser (SPA)
    participant A as API
    participant DB as MySQL
    U->>B: click "Sign out"
    B->>A: POST /api/v1/auth/staff/logout  Cookie + Origin
    A->>A: Origin on allow-list?
    alt cookie belongs to an active session
        A->>DB: UPDATE staff_session SET revoked_at = now, revoked_reason = 'LOGOUT'
        A->>DB: INSERT audit_log LOGOUT (STAFF:21, BRANCH_STAFF)
    else missing / unknown / already revoked
        Note over A: nothing to revoke
    end
    A-->>B: 204 + Set-Cookie Max-Age=0
    B->>B: drop access token, clear query cache, BroadcastChannel "signed-out" to other tabs
    B->>B: show login page
```

**Rules:** logout always succeeds for the user. This matters for **shared counter terminals**: the next person never inherits a session. Even if the logout request fails (network), the SPA still discards its tokens locally.

---

## 5. Lockout After Failed Logins

**Example:** someone tries passwords for `karthik.tn` (limits: 5 failures in 15 minutes lock the account for 15 minutes).

```mermaid
sequenceDiagram
    participant C as Client
    participant A as API
    participant DB as MySQL
    loop attempts 1 to 4 (each within 15 min of the previous)
        C->>A: POST /login (wrong password)
        A->>DB: failed_login_count = n, last_failed_login_at = now
        A->>DB: audit LOGIN_FAILED {failedLoginCount: n}
        A-->>C: 401 AUTH_LOGIN_FAILED
    end
    C->>A: POST /login (5th wrong password)
    A->>DB: failed_login_count = 5, locked_until = now + 15 min
    A->>DB: audit LOGIN_FAILED + ACCOUNT_LOCKED {lockedUntil}
    A-->>C: 401 AUTH_LOGIN_FAILED (same message)
    C->>A: POST /login (even the correct password, while locked)
    A->>A: locked -> BCrypt still runs, result ignored
    Note over A,DB: no unlock, counter and locked_until unchanged, no session
    A->>DB: audit LOGIN_FAILED (reason ACCOUNT_LOCKED)
    A-->>C: 401 AUTH_LOGIN_FAILED (same message)
    Note over C,A: after locked_until passes
    C->>A: POST /login (correct password)
    A->>DB: counters reset, then new session
    A-->>C: 200
```

**Rules:** the client cannot tell a locked account from a wrong password; only the audit log shows the lock. A failure more than 15 minutes after the previous one restarts the count at 1. A wrong `currentPassword` on `POST /me/password` counts the same way, and a lock reached there also revokes all the user's sessions. Login-path locks leave existing sessions running, so an attacker cannot sign a manager out of the POS. An admin "unlock now" action arrives with staff management (3.2).

---

## 6. First SUPER_ADMIN Bootstrap

```mermaid
sequenceDiagram
    participant O as Operator
    participant A as API (start-up)
    participant DB as MySQL
    O->>A: start with BAKEFLOW_BOOTSTRAP_ADMIN_USERNAME / _PASSWORD / _FULL_NAME
    A->>DB: Flyway migrations (roles, permissions, staff tables)
    A->>DB: SELECT COUNT(*) FROM staff_user
    alt staff exists
        A->>A: skip (variables ignored)
    else table empty and variables set
        A->>A: validate username format and password policy
        Note over A,DB: one transaction
        A->>DB: INSERT staff_user (SUPER_ADMIN, organization_id NULL, is_password_change_required = true)
        A->>DB: INSERT audit_log STAFF_USER_BOOTSTRAPPED (SYSTEM) {username, role}
        A->>A: log INFO "Bootstrap SUPER_ADMIN 'vikram' created (password change required at first login)"
    else table empty and variables missing
        alt dev profile
            A->>A: use dev defaults (admin / dev-only password) and create as above
        else any other profile
            A-->>O: start-up fails: "No staff account exists. Set BAKEFLOW_BOOTSTRAP_ADMIN_* ..."
        end
    end
```

**Rules:** the password never appears in logs or audit entries. If two instances start at the same moment, the unique username makes the second insert fail; that instance logs the failure and continues. After the first login (section 8), the operator removes the variables.

---

## 7. Page Reload in the Browser

The access token lives only in memory, so a reload loses it. The refresh cookie survives.

```mermaid
sequenceDiagram
    actor U as Lakshmi
    participant B as Browser (SPA)
    participant A as API
    U->>B: reload /admin/reports (or open a new tab)
    B->>B: AuthProvider starts: status = "checking", show splash
    B->>A: POST /api/v1/auth/staff/refresh  (cookie sent automatically, path matches)
    alt valid session
        A-->>B: 200 {accessToken, user} + rotated cookie
        B->>B: status = "signed-in", then render the requested page
    else no cookie / session ended
        A-->>B: 401 AUTH_REFRESH_TOKEN_INVALID
        B->>B: status = "signed-out", then redirect to /login?returnTo=/admin/reports
    end
```

**Rules:** the SPA renders protected routes only after this check has finished, so it never flashes the wrong screen. The public status page (`/status`) and the login page render without waiting. In React development mode, the start-up refresh must run **once** even though effects run twice (single-flight guard).

---

## 8. Forced Password Change

```mermaid
sequenceDiagram
    actor V as Vikram (bootstrap admin)
    participant B as Browser (SPA)
    participant A as API
    participant DB as MySQL
    V->>B: first login
    B->>A: POST /login
    A-->>B: 200 user.passwordChangeRequired = true (token has pcr: true)
    B->>B: redirect to /account/password (all other routes blocked)
    V->>B: current + new password
    B->>A: POST /api/v1/auth/staff/me/password (Bearer)
    A->>A: check current password (failure counts towards lockout)
    A->>A: password policy (length, common list, username, not same)
    Note over A,DB: one transaction
    A->>DB: UPDATE password_hash, password_changed_at, is_password_change_required = false
    A->>DB: revoke all sessions (PASSWORD_CHANGED), then INSERT new session + token
    A->>DB: INSERT audit_log PASSWORD_CHANGED (no secrets)
    A-->>B: 200 new tokens (no pcr) + new cookie
    B->>B: continue to the home page
```

The same flow is used for any voluntary password change. 3.2 will reuse the flag for admin password resets (FR-BR-38).

---

## 9. Several Tabs and Concurrent Refresh

Two tabs that notice an expired token at the same moment would both send the same refresh cookie. The second request would look like reuse and end the session (section 3). To prevent this:

```mermaid
sequenceDiagram
    participant T1 as Tab 1
    participant T2 as Tab 2
    participant L as navigator.locks "bakeflow-staff-refresh"
    participant A as API
    T1->>L: request lock
    T2->>L: request lock (waits)
    L-->>T1: granted
    T1->>A: POST /refresh (cookie T1)
    A-->>T1: 200 + cookie T2
    T1->>L: release
    L-->>T2: granted
    T2->>A: POST /refresh (browser now sends cookie T2)
    A-->>T2: 200 + cookie T3
```

Each tab keeps its own access token in memory. Logout in one tab is broadcast to the others (`BroadcastChannel`), which drop their tokens. Accepted residual risk: if a refresh **response** is lost on the network after the server rotated the token, the next refresh looks like reuse and the user must sign in again (OQ-31, strict). The recorded fallback is a ~10-second grace window (ADR-037).
