# BakeFlow – Authentication and Authorization

> **Module:** 3.1 `auth` · **Status:** Implemented (module 3.1, 07-Dec-2026) · **Decisions:** ADR-023, ADR-024 (amended), [ADR-035 – ADR-043](../02-system-design/design-decisions.md#adr-035--staff-accounts-are-owned-by-the-auth-module) · **Requirements:** FR-ADM-13, BR-14, BR-15, NFR-13 – NFR-15, NFR-19, NFR-29, NFR-45

This document describes how staff sign in, how the server knows who is calling, and how it decides what they may do. Customers (3.9) will reuse the same building blocks with their own tables, endpoints and cookie (ADR-009). Organization and branch **scope** checks (BR-14) are designed in 3.2; this module provides the foundation they build on.

## Table of Contents

1. [Overview](#1-overview)
2. [Access Token (JWT)](#2-access-token-jwt)
3. [Refresh Token, Sessions and the Cookie](#3-refresh-token-sessions-and-the-cookie)
4. [CSRF Approach](#4-csrf-approach)
5. [Passwords](#5-passwords)
6. [Account Lockout](#6-account-lockout)
7. [First SUPER_ADMIN Bootstrap](#7-first-super_admin-bootstrap)
8. [Permission Model](#8-permission-model)
9. [How Endpoints Are Protected](#9-how-endpoints-are-protected)
10. [Current Actor, Audit and Logging](#10-current-actor-audit-and-logging)
11. [Frontend Responsibilities](#11-frontend-responsibilities)
12. [Configuration Properties](#12-configuration-properties)
13. [Threats Considered](#13-threats-considered)
14. [Technical Debt Resolved and Created](#14-technical-debt-resolved-and-created)

---

## 1. Overview

```mermaid
flowchart LR
    subgraph Browser
        SPA["React SPA<br/>access token in memory"]
        C[("HttpOnly cookie<br/>bakeflow_staff_refresh<br/>Path=/api/v1/auth/staff")]
    end
    subgraph API["Spring Boot"]
        F["Security filter chain<br/>public vs authenticated"]
        J["JWT decoder (HS256)<br/>→ AuthenticatedStaff + authorities"]
        M["Method security<br/>@RequiresPermission"]
        S["auth services<br/>login · refresh · logout · password"]
    end
    DB[("MySQL<br/>staff_user · staff_session ·<br/>staff_refresh_token · role/permission")]
    SPA -- "Authorization: Bearer" --> F --> J --> M
    C -- "only to /auth/staff/*" --> S
    S --> DB
    J -. "role → permissions<br/>(cache loaded at start-up)" .-> DB
```

| Credential | Lives where | Lifetime | Proves | Revocable |
|------------|-------------|----------|--------|-----------|
| **Access token** (JWT) | Browser memory (JavaScript variable) | 15 minutes | "This request comes from staff user 12 with role X in session 345" | No: it expires quickly |
| **Refresh token** (opaque) | HttpOnly cookie; SHA-256 hash in `staff_refresh_token` | Single use; at most until the session ends (12 h) | "This browser holds session 345" | Yes: session revocation |
| **Session** | `staff_session` row | 12 h absolute (OQ-29) | A login on one device | Yes |

---

## 2. Access Token (JWT)

| Aspect | Design |
|--------|--------|
| Format | JWT, signed with **HS256** (ADR-023) using Spring Security's `NimbusJwtEncoder` / `NimbusJwtDecoder`. Dependency: `spring-boot-starter-security-oauth2-resource-server` (Boot-managed) |
| Key | `BAKEFLOW_AUTH_JWT_SECRET`, Base64-encoded, **at least 32 bytes (256 bits)**. Start-up fails if it is missing or shorter in every profile except `dev`, whose development key lives **only** in `application-dev.yml`. Tests provide their own key in `src/test/resources/application-test.yml` |
| Lifetime | **15 minutes** (NFR-14: at most 15) |
| Clock skew | **At most 30 seconds** when validating `exp` |
| Header | `alg: HS256`, `typ: at+jwt` (RFC 9068 access-token type) |
| Validation | Algorithm **pinned to HS256** (any other `alg`, including `none`, is rejected); signature; `typ` = `at+jwt`; `exp` (skew ≤ 30 s); `iss` = `bakeflow`; `aud` contains `bakeflow-api`; `pt` = `STAFF` (a customer token is rejected on staff endpoints, ADR-009) |
| Key rotation | Change the secret and restart. All access tokens become invalid, and the SPA recovers silently through refresh (sessions are stored in the database). Multi-key rotation with `kid` is not needed for one application |

**Claims**

| Claim | Example | Meaning |
|-------|---------|---------|
| `iss` | `"bakeflow"` | Issuer |
| `aud` | `["bakeflow-api"]` | Audience |
| `sub` | `"12"` | `staff_user.id` |
| `pt` | `"STAFF"` | Principal type (ADR-009) |
| `role` | `"BRANCH_MANAGER"` | The single role code (ADR-036). **Permissions are not in the token** |
| `org` | `1` | Organization ID; absent for SUPER_ADMIN |
| `sid` | `345` | `staff_session.id`; used to link logs and audit entries to a session |
| `pcr` | `true` | Present only when a password change is required (ADR-039) |
| `iat`, `exp` | epoch seconds | Issued at, expires |
| `jti` | UUID | Unique token ID (for logs and future deny-lists) |

The name, username and email are **not** in the token (no personal data in a value that ends up in logs and browser memory); the SPA gets them from the `user` object in the response.

**Request authentication:** a custom `Converter<Jwt, AbstractAuthenticationToken>` builds an `AuthenticatedStaff` principal (`staffUserId`, `organizationId`, `roleCode`, `sessionId`, `passwordChangeRequired`) and its authorities:

- `ROLE_<roleCode>` (for readability in logs; not used for checks), plus
- every permission of the role from the `RolePermissionCache`, **or**, when `pcr` is true, only `AUTH_PROFILE_VIEW_OWN` and `AUTH_PASSWORD_CHANGE_OWN`.

There is no database query per request. Accepted consequence: a role change or deactivation (3.2) takes effect for an existing access token within **15 minutes**, and at the next refresh at the latest.

---

## 3. Refresh Token, Sessions and the Cookie

| Aspect | Design (ADR-037) |
|--------|------------------|
| Token | 32 bytes from `SecureRandom`, Base64URL without padding (43 characters) |
| Storage | `staff_refresh_token.token_hash` = lower-case hex SHA-256. The raw token exists only in the cookie and in memory while a request is handled. It is never logged |
| Session | `staff_session` per login: absolute lifetime **12 hours** (configurable, OQ-29), within NFR-14's 7-day maximum |
| Rotation | Every successful refresh marks the presented token `used_at` and issues a new one in the same session. The token row is locked (`SELECT … FOR UPDATE`) during the check |
| Reuse detection | A token with `used_at` set, or belonging to a revoked session, **revokes the session** (`REUSE_DETECTED`) and is audited. The response is the same `401 AUTH_REFRESH_TOKEN_INVALID` as for any invalid token |
| Revocation | Logout: current session. Password change: all sessions of the user (a new one is created). Lock reached on change-password: all sessions. Deactivation, role change and admin revoke: all sessions, immediately (3.2) |
| Re-validation on refresh | The account must be active; role and organization are re-read, so the new access token reflects changes |
| Clean-up | Sessions and tokens are deleted 30 days after they ended (expiry or revocation) by the `auth.session-purge` ShedLock job, daily 03:30 IST (3.6, OQ-65, ADR-069; TD-14 closed) |

**Cookie attributes**

| Attribute | Value | Reason |
|-----------|-------|--------|
| Name | `bakeflow_staff_refresh` | Separate from the customer cookie (3.9) |
| `HttpOnly` | yes | Not readable by JavaScript, so XSS cannot steal it |
| `Secure` | yes (configurable off **only** in `dev`) | Never sent over plain HTTP. Some browsers reject `Secure` cookies on `http://localhost` |
| `SameSite` | `Strict` | Never sent with cross-site requests |
| `Path` | `/api/v1/auth/staff` | Not sent to business endpoints; limits exposure in logs and proxies |
| `Domain` | not set | Host-only cookie: the exact origin only |
| `Max-Age` | seconds until the session ends | Expires with the session |

---

## 4. CSRF Approach

**Decision (ADR-038):** no CSRF tokens; two independent defences on the only cookie-authenticated endpoints.

| Endpoint type | Why CSRF is (not) possible | Defence |
|---------------|----------------------------|---------|
| Business APIs (bearer token) | A forged cross-site request cannot add the `Authorization` header; the access token is not in a cookie | None needed |
| `POST /auth/staff/refresh`, `/logout` (cookie) | A cookie could be attached automatically to a cross-site request | (1) `SameSite=Strict`: the browser does not send the cookie cross-site. (2) **Origin allow-list**: the server rejects requests without an allowed `Origin` header (`403 AUTH_ORIGIN_REJECTED`, standard error format, `Cache-Control: no-store`) |
| `POST /auth/staff/login` | Login CSRF (a cross-site form signing the victim into the attacker's account) and scripted logins from other sites | **Origin allow-list** (requests without `Origin` are rejected); the cookie set by a cross-site response would anyway be `SameSite=Strict` |
| `POST /auth/staff/me/password` | Requires the bearer token | None needed |

Even a successful forged refresh would not help an attacker: CORS is closed, so a foreign page cannot read the response containing the access token.

Spring Security's `csrf()` stays disabled, and this is now a documented decision rather than technical debt (TD-02 resolved).

---

## 5. Passwords

| Aspect | Design (ADR-039) |
|--------|------------------|
| Hashing | `DelegatingPasswordEncoder`, default `BCryptPasswordEncoder` with **strength 12** (NFR-13). Stored as `{bcrypt}$2a$12$…` |
| Length | **12 – 64 characters and at most 72 bytes in UTF-8** (OQ-30). Both are checked: Tamil letters take 3 bytes and most emoji 4, so a 30-character Tamil passphrase (90 bytes) is rejected even though it is under 64 characters. Nothing is ever silently truncated. Violations: `400 AUTH_PASSWORD_POLICY_VIOLATION`, one `errors` entry per broken rule |
| Composition rules | None (NIST SP 800-63B). Passphrases encouraged: "tray of warm buns at six" |
| Rejected | On the bundled common-password list (top 10,000, case-insensitive); contains the username; equal to the current password; **mostly a blocked word** plus digits or symbols (blocked words configured in `bakeflow.auth.password.blocked-words`: bakeflow, bakery, bread, cake, pastry, annanagar, tnagar, velachery, admin, password; branch names added in 3.2; common substitutions such as `@→a` undone first); **one repeated character**; **a simple sequence** (digits, alphabet, keyboard rows, either direction). Long passphrases that merely contain a blocked word pass |
| Change required | `is_password_change_required` after bootstrap and (3.2) admin reset. While set, the token has `pcr: true` and only own-profile and own-password actions are allowed |
| Where checked | `PasswordPolicy` in `auth.domain` (pure logic, unit-tested). Messages are returned as field errors on `newPassword` |
| Never | Logged, audited, returned, put into exception messages, or stored reversibly. Request DTOs override `toString()` to hide password fields |

---

## 6. Account Lockout

| Rule | Value (configurable) | Source |
|------|----------------------|--------|
| Failures that lock | **5** | NFR-19 |
| Counting window | **15 minutes** since the previous failure | NFR-19 |
| Lock duration | **15 minutes**, automatic unlock | ADR-040 |
| What counts | Wrong password at login; wrong current password at `POST /me/password` | ADR-040 |
| What does not count | Unknown usernames (no account to lock) | – |
| Locked response | The same `401 AUTH_LOGIN_FAILED` as every other failure, **even with the correct password**. The password is still checked (for equal timing) but the result is ignored: the account stays locked, the failure counter and `locked_until` are **not** reset, and the audit reason is `ACCOUNT_LOCKED` | OQ-33 = No |
| Lock caused by change-password failures | Also revokes all the user's sessions (only a token holder can reach that endpoint) | ADR-040 |
| Reset | Successful login, or the window expiring | – |
| Audit | `LOGIN_FAILED` for every failure; `ACCOUNT_LOCKED` when the lock starts | NFR-29 |

User-enumeration resistance: unknown user, wrong password, **locked** and inactive account all give the **same** `401 AUTH_LOGIN_FAILED` with *"Invalid username or password, or the account is temporarily locked. Try again later or contact your manager."*. A BCrypt comparison runs on every attempt (dummy hash for unknown users). The real reason is written only to the audit log.

---

## 7. First SUPER_ADMIN Bootstrap

See ADR-041 and [workflow 6](../05-business-workflows/authentication-workflows.md#6-first-super_admin-bootstrap).

| Variable | Required when the table is empty | `dev` default |
|----------|----------------------------------|---------------|
| `BAKEFLOW_BOOTSTRAP_ADMIN_USERNAME` | yes | `admin` |
| `BAKEFLOW_BOOTSTRAP_ADMIN_PASSWORD` | yes (must pass the policy) | A dev-only passphrase in `application-dev.yml` |
| `BAKEFLOW_BOOTSTRAP_ADMIN_FULL_NAME` | no (defaults to `Platform administrator`) | `Platform administrator` |

The account is created with role SUPER_ADMIN, `organization_id = NULL`, `is_password_change_required = true`, and audited as `STAFF_USER_BOOTSTRAPPED`. Outside `dev`, an empty table with missing variables **stops start-up** (OQ-34). Tests disable the runner.

---

## 8. Permission Model

| Concept | Design (ADR-036) |
|---------|------------------|
| Role | Fixed: SUPER_ADMIN, ORG_ADMIN, BRANCH_MANAGER, BRANCH_STAFF (AS-22). One role per staff user (OQ-28) |
| Permission | `UPPER_SNAKE_CASE` code `<MODULE>_<RESOURCE>_<ACTION>`, for example `INVENTORY_ADJUSTMENT_APPROVE`. The suffix `_OWN` means "own data only" |
| Grant | `role_permission` rows, seeded by the owning module's migration |
| Ownership | Each module declares its codes as constants in `com.bakeflow.<module>.<Module>Permissions` (root package, published) and seeds them in `V…__<module>_seed_permissions.sql` |
| Runtime | `RolePermissionCache` loads `role → permissions` once at start-up; authorities are computed from the token's `role` claim |
| Scope | Not part of the permission. A permission says *what*; the scope (organization, branch assignment, 3.2) says *where*. Application services check both |
| Consistency | An integration test fails if a permission used in code is missing from the database, or a seeded permission is not used anywhere |
| Matrix | [permission-matrix.md](permission-matrix.md) is the reviewed source; migrations implement it |

---

## 9. How Endpoints Are Protected

**Layer 1: URL rules** (`SecurityFilterChain`, `auth.infrastructure.security.SecurityConfig`, replacing the Phase 2 temporary configuration, TD-01):

| Pattern | Rule |
|---------|------|
| `POST /api/v1/auth/staff/login`, `/refresh`, `/logout` | `permitAll` (cookie and Origin checks inside) |
| `GET /api/v1/system/**`, `GET /actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`, `/error` | `permitAll` (Swagger stays public until Phase 5, TD-05) |
| everything else | `authenticated()` with a staff JWT |

Session management `STATELESS`; HTTP Basic, form login and Spring's logout filter disabled; CSRF disabled (section 4); default security headers kept (`X-Content-Type-Options`, `X-Frame-Options: DENY`, `Cache-Control: no-store`). 401 and 403 responses use the shared Problem Details handlers. A custom access-denied handler returns `AUTH_PASSWORD_CHANGE_REQUIRED` instead of `SHARED_FORBIDDEN` when the token has `pcr: true`.

**Layer 2: method security** (`@EnableMethodSecurity`) on **controller methods**:

```java
// shared.security – meta-annotation using Spring Security annotation templates
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('{value}')")
public @interface RequiresPermission {
    String value();
}

// usage in a module controller (3.4 example)
@PostMapping("/{adjustmentId}/approve")
@RequiresPermission(InventoryPermissions.INVENTORY_ADJUSTMENT_APPROVE)
public StockAdjustmentResponse approve(@PathVariable long branchId, @PathVariable long adjustmentId) {
    return service.approve(branchId, adjustmentId);   // the service checks branch scope (3.2)
}
```

- `@AuthenticatedOnly` (`@PreAuthorize("isAuthenticated()")`) is for actions any signed-in staff may take.
- `@PublicEndpoint` marks anonymous endpoints (documentation; the URL rules do the work).
- **ArchUnit rule:** every public method of a `@RestController` has exactly one access annotation (since 3.2 five kinds: the three above plus `@RequiresBranchPermission` and `@RequiresBranchWritePermission`, [branch-access-control.md §4](branch-access-control.md#4-enforcement-in-code)). A forgotten annotation fails the build instead of silently allowing access.
- **Enforced before the body is read (since 3.2, TD-21):** `AccessRuleInterceptor` checks authentication and the permission (and branch scope) before Spring MVC binds and validates the request body, so a caller without the permission gets `403`, never field errors. `@PreAuthorize` stays as a second layer.
- An `AnnotationTemplateExpressionDefaults` bean enables the `{value}` placeholder in meta-annotations.

**Layer 3: scope checks** (3.2): application services verify the target organization and branch against the caller's assignments (BR-14, NFR-15). Wrong organization returns `404`; an unassigned branch returns `403`.

---

## 10. Current Actor, Audit and Logging

| Item | Design (ADR-043) |
|------|------------------|
| `CurrentActorProvider` | Returns `CurrentActor(key, role)`. The new implementation `SecurityContextActorProvider` (auth module) replaces `SystemActorProvider` (TD-03): `STAFF:<id>` + role code from `AuthenticatedStaff`; `SYSTEM` + `NULL` when nobody is authenticated |
| JPA auditing | `created_by`/`updated_by` use the same provider |
| `audit_log.actor_role` | New column filled from `CurrentActor.role` (TD-12) |
| Explicit actor | `AuditEntryRequest.withActor(...)` for login events: `STAFF:<id>` on success, `ANONYMOUS` on failure |
| Audited actions (3.1) | `LOGIN_SUCCEEDED`, `LOGIN_FAILED` (reason `UNKNOWN_USERNAME` / `WRONG_PASSWORD` / `ACCOUNT_LOCKED` / `ACCOUNT_INACTIVE`), `ACCOUNT_LOCKED`, `LOGOUT`, `PASSWORD_CHANGED`, `PASSWORD_CHANGE_FAILED`, `REFRESH_TOKEN_REUSE_DETECTED`, `STAFF_USER_BOOTSTRAPPED` |
| Snapshots | Only counters, flags, IDs and times, for example `{ "failedLoginCount": 3 }`. **Never** passwords, hashes, tokens, token hashes, cookies or typed usernames of unknown accounts |
| MDC | `staffId` and `sessionId` added after authentication (NFR-45), next to `correlationId` |
| Logs | Never log `Authorization` or `Cookie` headers, tokens, passwords or request bodies of auth endpoints |

---

## 11. Frontend Responsibilities

| Concern | Design |
|---------|--------|
| Token storage | `shared/auth/authStore` – a module-level store read by React through `useSyncExternalStore` and by the HTTP client. Nothing in `localStorage` or `sessionStorage` (ADR-024; tested) |
| Start-up | `SessionStartup` calls `checkSessionOnStartup()` once per page: one `POST /auth/staff/refresh` even under React StrictMode (tested). Protected routes show "Checking your session…" until it finishes |
| Requests | The Axios request interceptor adds `Authorization: Bearer` except for login, refresh and logout (`bakeflowAuth: 'none'`). On `401` from any other endpoint the response interceptor asks the refresh coordinator for a token and retries the request **once**; a second `401` is final. If the refresh fails, the request fails and the user is signed out |
| Refresh coordination | `shared/auth/refreshCoordinator`: one in-flight refresh per page; across tabs, refreshes run one at a time under the Web Lock `bakeflow-staff-refresh`; the lock holder broadcasts the new session, so a waiting tab reuses it instead of refreshing again (see section 11.1). Without the Web Locks API, the per-page single-flight still applies |
| Routes | `RequireAuth` wraps protected routes; `RequirePermission` hides UI the user cannot use (cosmetic; the server enforces). `passwordChangeRequired` keeps the user on `/account/password` |
| Login page | React Hook Form + Zod; shows the server's generic message for `AUTH_LOGIN_FAILED`; never says "user not found" or "locked"; the return link accepts only app paths (no `//host`) |
| Header | Signed-in user's full name and role name, plus a "Sign out" button |
| Logout | Calls `/logout`, then clears the session and the TanStack Query cache and broadcasts `signed-out` to other tabs. It clears local state even if the request fails (tested) |
| Change password | `/account/password` form; shows each policy message from `errors` and checks that both new passwords match |

### 11.1 Sharing a refreshed access token between tabs (BroadcastChannel) – accepted 07-Dec-2026

**What happens:** after a successful refresh, the tab that held the Web Lock posts the new session (access token, expiry times, user profile) on the same-origin `BroadcastChannel` `bakeflow-staff-auth`. Other tabs store it in memory. A tab that was waiting for the lock then finds a token newer than the one that failed and uses it **without calling `/refresh`**. Sign-out and "session ended" are broadcast the same way, so all tabs sign out together.

**Why:** the server treats a second use of the same refresh token as theft and revokes the session (ADR-037). Two tabs that refresh at once would therefore sign each other out. The Web Lock makes refreshes take turns; broadcasting the result means the second tab does not need its own refresh at all (fewer requests, no rotation race).

**Why the exposure is acceptable:**

- `BroadcastChannel` delivers messages only to browsing contexts of the **same origin**; other sites, extensions' content scripts on other origins and the network never see them.
- The access token already lives in the memory of every open tab; broadcasting does not create a copy anywhere new. Nothing is persisted (no storage, no cookie readable by JavaScript).
- Anyone able to read the channel must already run script in our origin (XSS). Such a script can call the API as the user directly, with or without the channel. The real defence is preventing XSS: React's escaping, no `dangerouslySetInnerHTML`, and a **Content Security Policy (Phase 5, TD-18)**.
- The refresh token is **never** broadcast; it stays in the HttpOnly cookie.

---

## 12. Configuration Properties

Typed `@ConfigurationProperties` record `AuthProperties` (prefix `bakeflow.auth`), validated at start-up.

| Property | Default | `dev` | Environment variable |
|----------|---------|-------|----------------------|
| `jwt.secret` | – (required) | fixed dev key | `BAKEFLOW_AUTH_JWT_SECRET` |
| `jwt.issuer` / `jwt.audience` | `bakeflow` / `bakeflow-api` | – | – |
| `access-token-ttl` | `PT15M` | – | – |
| `session-ttl` | `PT12H` | – | – |
| `refresh-cookie.secure` | `true` (start-up fails if set to `false` in any profile other than `dev`) | `false` | – |
| `allowed-origins` | – (required) | `http://localhost:5173, http://localhost:4173, http://127.0.0.1:5173` | `BAKEFLOW_AUTH_ALLOWED_ORIGINS` |
| `lockout.max-failures` / `lockout.window` / `lockout.duration` | `5` / `PT15M` / `PT15M` | – | – |
| `password.min-length` | `12` | – | – |
| `bootstrap.enabled` | `true` (`false` in `test`) | – | – |
| `bootstrap.username` / `password` / `full-name` | – | dev values | `BAKEFLOW_BOOTSTRAP_ADMIN_*` |

`.env.example` gains commented entries for the production-style variables. Secrets never get defaults in `application.yml`.

---

## 13. Threats Considered

| Threat | Example | Mitigation | Residual risk |
|--------|---------|------------|---------------|
| **Stolen refresh token** | Malware or a shared computer copies the cookie | HttpOnly (no JS access); rotation + **reuse detection** revokes the session; 12 h absolute session; logout revokes; password change revokes all sessions; hashed at rest, so a database leak gives no usable tokens | A thief who refreshes while the real user is idle keeps access until the user's next refresh or until the session ends (12 h) |
| **Stolen access token** | Read by injected script from memory | 15-minute lifetime; not stored persistently; `sid` and `jti` in logs for investigation | Usable until it expires; logout cannot revoke it (no per-request check, by design) |
| **XSS** | Injected script in a product name | React escapes output; no `dangerouslySetInnerHTML`; refresh token unreachable from JS; access token only in memory (shared between tabs over the same-origin BroadcastChannel, section 11.1); **Content Security Policy headers in Phase 5 as the main XSS defence (TD-18)** | While a script runs it can call APIs as the user; this is limited by token lifetime and is why XSS prevention stays essential |
| **CSRF** | A malicious site posts to `/refresh` | SameSite=Strict + Origin allow-list; bearer tokens for everything else; CORS closed (ADR-038) | Very low |
| **Brute force / password guessing** | Script tries common passwords | Lockout 5/15 min; BCrypt cost 12; common-password list; 12-character minimum | Slow distributed guessing across many usernames (password spraying) is limited only by the common-list rule until Phase 4 rate limiting (TD-16) |
| **Lockout abuse (denial of service)** | Attacker repeatedly locks the manager's account | Auto-unlock after 15 min; login-path locks do not end existing sessions; audit trail; admin unlock in 3.2 | The locked person sees only the generic message |
| **False reuse detection** | Two tabs refresh at once, or a refresh response is lost on shop Wi-Fi | Web Locks serialise refreshes per browser; the server locks the token row | A lost response still ends the session (re-login, audited). **Fallback if this happens too often:** a ~10-second grace window in which the just-rotated token gets `401` without revoking the session (ADR-037) |
| **Stale role after a change** (3.2) | A demoted manager keeps manager rights | Role change and deactivation revoke all sessions immediately (rule for 3.2) | The current access token lasts at most 15 minutes (OQ-36) |
| **User enumeration** | Probe which usernames exist | Identical response and similar timing for unknown, wrong password, locked and inactive | Small timing differences under load; acceptable for staff accounts |
| **Shared counter terminals** | The next cashier inherits a session | Visible "Sign out" in the header; logout always clears local state; 12 h absolute session (OQ-29) | Staff who do not sign out leave the session open until it expires; a shorter idle timeout is a possible later addition |
| **Password leak via logs or audit** | Password typed into the username field | Unknown usernames are not stored; request bodies of auth endpoints are never logged; DTO `toString()` masks passwords | – |
| **Database leak** | Backup copied | BCrypt hashes; SHA-256 token hashes; no tokens or secrets in the database | Offline cracking of weak passwords (mitigated by the policy) |
| **JWT secret leak** | Secret committed or exposed | Secret only in the environment; length checked; rotation invalidates all access tokens instantly | Until rotation, an attacker could mint tokens. RS256 or a key vault can be considered in Phase 5 |
| **Algorithm confusion / `alg: none`** | Forged token header | Decoder fixed to HS256 with the server key | – |
| **Privilege escalation via token** | Edit the `role` claim | Signature check; permissions resolved server-side | – |
| **Customer token on staff endpoints** (3.9) | Customer calls a staff API | `pt` claim validated; separate endpoints and cookie (ADR-009) | – |
| **Session fixation** | Attacker plants a refresh cookie | Login always creates a new session and token; the server never accepts client-chosen tokens | – |
| **Audit flooding** | Mass failed logins fill `audit_log` | Accepted for now | Phase 4 rate limiting (TD-16) |

---

## 14. Technical Debt Resolved and Created

| Item | Outcome in 3.1 |
|------|----------------|
| TD-01 temporary security | **Resolved**: real `SecurityConfig` (section 9) |
| TD-13 MapStruct not verified | **Resolved**: first real mapper (`StaffProfileMapper`) with the shared `BakeFlowMapperConfig` |
| TD-02 CSRF disabled | **Resolved as a decision** (ADR-038) |
| TD-03 actor always `SYSTEM` | **Resolved**: `SecurityContextActorProvider` |
| TD-10 `@NullMarked` | **Resolved**: `@NullMarked` on every package and `@Nullable` where null occurs (slice 1); not enforced by a checker yet (TD-15) |
| TD-12 actor role in audit | **Resolved**: `audit_log.actor_role` |
| TD-14 (new) | Expired sessions and refresh tokens are not yet cleaned up; job in 3.6 with ShedLock |
| TD-15 (recorded 07-Dec-2026) | No nullness checker (NullAway): `@NullMarked`/`@Nullable` are documentation and IDE hints only; revisit in Phase 4 |
| TD-16 (new) | No IP or global rate limiting: password spraying and audit flooding are possible; Phase 4 (Redis) |
| TD-17 (new) | No admin unlock or session list until staff management in 3.2 |
| TD-18 (new) | No Content Security Policy headers yet; CSP is the main XSS defence and is added in Phase 5 |
| TD-19 (new) | Frontend bundle 539 kB (170 kB gzip), above Vite's 500 kB advisory; split with lazy-loaded route areas (ADR-026) when real screens exist |

**Rule recorded for 3.2:** deactivating a staff user or changing their role revokes all their sessions immediately (`ACCOUNT_DEACTIVATED` / `ROLE_CHANGED`).
