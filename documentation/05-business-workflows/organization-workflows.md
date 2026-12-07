# BakeFlow – Organization, Branch and Staff Workflows

> **Module:** 3.2 `organization` · **Status:** Accepted 07-Dec-2026 (implementation in progress) · **APIs:** [organization-api.md](../04-api-documentation/organization-api.md), [branch-api.md](../04-api-documentation/branch-api.md), [staff-api.md](../04-api-documentation/staff-api.md) · **Access model:** [branch-access-control.md](../06-security/branch-access-control.md)

Example data: organization **Chennai Delights Bakery**, branches **ANN** (Anna Nagar), **TNG** (T. Nagar), **VEL** (Velachery). Lakshmi is ORG_ADMIN, Karthik is BRANCH_MANAGER of TNG, Priya is BRANCH_STAFF at ANN.

## Table of Contents

1. [Setting Up the Organization (Production First Start)](#1-setting-up-the-organization-production-first-start)
2. [Creating a Branch](#2-creating-a-branch)
3. [Onboarding an Employee](#3-onboarding-an-employee)
4. [Assigning Branches](#4-assigning-branches)
5. [Changing a Role](#5-changing-a-role)
6. [Deactivating an Employee](#6-deactivating-an-employee)
7. [Admin Unlock and Password Reset](#7-admin-unlock-and-password-reset)
8. [A Denied Cross-Branch Request](#8-a-denied-cross-branch-request)
9. [A Denied Privilege Escalation](#9-a-denied-privilege-escalation)

---

## 1. Setting Up the Organization (Production First Start)

```mermaid
sequenceDiagram
    actor V as Vikram (SUPER_ADMIN, bootstrap)
    participant UI as Admin UI
    participant API as API
    participant DB as MySQL
    V->>UI: first login, forced password change (3.1)
    V->>UI: Platform > Organizations > New
    UI->>API: POST /api/v1/platform/organizations {legalName, gstin 33..., address}
    API->>API: validate GSTIN format, check digit, state 33
    Note over API,DB: one transaction
    API->>DB: INSERT organization
    API->>DB: INSERT organization_setting (defaults 5 / 500.00 / 15 / 120 / FULL_REFUND)
    API->>DB: INSERT audit_log ORGANIZATION_CREATED (STAFF:1, SUPER_ADMIN)
    API-->>UI: 201 organization
    V->>UI: create the owner's account
    UI->>API: POST /api/v1/staff {username lakshmi, roleCode ORG_ADMIN, organizationId 1, branchIds []}
    API-->>UI: 201 {staff, temporaryPassword} (shown once)
    V->>V: gives Lakshmi the temporary password in person
```

From here on Lakshmi (ORG_ADMIN) sets up branches, settings and staff. In development the dev seeder does all of this automatically (ADR-052).

---

## 2. Creating a Branch

```mermaid
sequenceDiagram
    actor L as Lakshmi (ORG_ADMIN)
    participant UI as Admin UI
    participant API as API
    participant DB as MySQL
    L->>UI: Branches > New: code VEL, name Velachery, hours
    UI->>API: POST /api/v1/branches {code VEL, name, address, openingHours x7}
    API->>API: @RequiresPermission ORGANIZATION_BRANCH_MANAGE
    API->>API: code matches ^[A-Z]{3}$, 7 days valid
    API->>DB: SELECT ... FROM branch WHERE organization_id = 1 AND (code = 'VEL' OR name = 'Velachery')
    alt code or name already used (also inactive branches)
        API-->>UI: 409 ORGANIZATION_BRANCH_CODE_TAKEN / NAME_TAKEN
    else free
        Note over API,DB: one transaction
        API->>DB: INSERT branch (organization_id from token)
        API->>DB: INSERT branch_opening_hours x7
        API->>DB: INSERT audit_log BRANCH_CREATED
        API-->>UI: 201 branch
    end
```

**Rules:** the organization comes from the token, never from the body. The code can never be changed or reused (ADR-045). A race between two admins creating the same code ends in `409 SHARED_DATA_CONFLICT` from the unique key.

---

## 3. Onboarding an Employee

**Example:** Karthik (BRANCH_MANAGER, TNG) hires Meena as counter staff at TNG.

```mermaid
sequenceDiagram
    actor K as Karthik (BRANCH_MANAGER, TNG)
    participant UI as Admin UI
    participant API as API (organization)
    participant AUTH as auth StaffAccountApi
    participant DB as MySQL
    actor M as Meena (new staff)
    K->>UI: Staff > New: meena.tn, BRANCH_STAFF, branch TNG
    UI->>API: POST /api/v1/staff {username, roleCode BRANCH_STAFF, branchIds [TNG]}
    API->>API: StaffManagementPolicy: role below manager, TNG is Karthik's branch, not self
    Note over API,DB: one transaction
    API->>AUTH: createAccount(org 1, BRANCH_STAFF, meena.tn, temporary password)
    AUTH->>AUTH: generate 4 words + 2 digits, check password policy
    AUTH->>DB: INSERT staff_user (bcrypt hash, password change required, expires in 72 h)
    API->>DB: INSERT staff_branch_assignment (org 1, meena, TNG)
    API->>DB: INSERT audit_log STAFF_CREATED (STAFF:7, BRANCH_MANAGER) - no password
    API-->>UI: 201 {staff, temporaryPassword "jaggery-loaf-shelf-noon-17"} (no-store)
    UI->>K: shows the password ONCE with a copy button and a warning
    K->>M: tells Meena the temporary password
    M->>UI: login meena.tn + temporary password
    UI->>API: POST /api/v1/auth/staff/login
    API-->>UI: 200 user.passwordChangeRequired = true
    UI->>M: change-password page (3.1 forced flow)
    M->>UI: new passphrase
    UI->>API: POST /api/v1/auth/staff/me/password
    API->>DB: clear passwordChangeRequired and temporary_password_expires_at
    API-->>UI: 200 new session, header shows branch TNG
```

**If Meena does not log in within 72 hours,** her temporary password expires: login fails generically (audit reason `TEMPORARY_PASSWORD_EXPIRED`) and Karthik issues a new one with "Reset password".

---

## 4. Assigning Branches

**Example:** Lakshmi lets Priya (ANN) also cover VEL.

```mermaid
sequenceDiagram
    actor L as Lakshmi (ORG_ADMIN)
    participant API as API
    participant DB as MySQL
    L->>API: PUT /api/v1/staff/21/branches {branchIds [ANN, VEL], version 3}
    API->>API: policy: BRANCH_STAFF below ORG_ADMIN, same organization
    API->>DB: SELECT branches WHERE id IN (ANN, VEL) AND organization_id = 1 AND is_active
    Note over API,DB: one transaction
    API->>DB: DELETE / INSERT staff_branch_assignment rows (composite FKs keep org 1)
    API->>DB: INSERT audit_log STAFF_BRANCHES_CHANGED {before [ANN], after [ANN, VEL]}
    API-->>L: 200 staff
    Note over API: no session revocation: Priya's next request is checked against the new assignments
```

A BRANCH_MANAGER may change assignments only within their own branches and only for staff whose branches are all theirs (ADR-047 rule 4).

---

## 5. Changing a Role

```mermaid
sequenceDiagram
    actor L as Lakshmi (ORG_ADMIN)
    participant API as API (organization)
    participant AUTH as auth StaffAccountApi
    participant DB as MySQL
    L->>API: PUT /api/v1/staff/21/role {roleCode BRANCH_MANAGER, branchIds [ANN], version 4}
    API->>API: policy: new role BRANCH_MANAGER below ORG_ADMIN, target not self
    Note over API,DB: one transaction
    API->>AUTH: changeRole(21, BRANCH_MANAGER)
    AUTH->>DB: UPDATE staff_user.role_id
    AUTH->>DB: revoke all active sessions (ROLE_CHANGED)
    API->>DB: INSERT audit_log STAFF_ROLE_CHANGED {before BRANCH_STAFF, after BRANCH_MANAGER, sessionsRevoked 1}
    API-->>L: 200 staff
    Note over AUTH: Priya's next refresh fails, she signs in again and gets a token with the new role
```

---

## 6. Deactivating an Employee

```mermaid
sequenceDiagram
    actor K as Karthik (BRANCH_MANAGER, TNG)
    participant API as API (organization)
    participant AUTH as auth StaffAccountApi
    participant DB as MySQL
    actor M as Meena's open POS tab
    K->>API: POST /api/v1/staff/30/deactivate {version 2, reason "Left the company"}
    API->>API: policy: BRANCH_STAFF, only TNG (Karthik's), not self
    Note over API,DB: one transaction
    API->>AUTH: deactivate(30)
    AUTH->>DB: UPDATE staff_user SET is_active = FALSE
    AUTH->>DB: revoke all active sessions (ACCOUNT_DEACTIVATED)
    API->>DB: INSERT audit_log STAFF_DEACTIVATED (reason in summary, sessionsRevoked 2)
    API-->>K: 200 staff
    M->>API: any API call within the next 15 min still works (access token valid, OQ-36)
    M->>API: POST /auth/staff/refresh after expiry
    API-->>M: 401 AUTH_REFRESH_TOKEN_INVALID, tab shows the login page
```

**Not allowed:** deactivating yourself (`422 ORGANIZATION_SELF_MANAGEMENT_DENIED`) or the last active ORG_ADMIN (`422 ORGANIZATION_LAST_ORG_ADMIN`).

---

## 7. Admin Unlock and Password Reset

```mermaid
sequenceDiagram
    actor K as Karthik (BRANCH_MANAGER, TNG)
    participant API as API (organization)
    participant AUTH as auth StaffAccountApi
    participant DB as MySQL
    Note over K: Meena typed a wrong password 5 times and is locked (sees only the generic message)
    alt she remembers her password
        K->>API: POST /api/v1/staff/30/unlock
        API->>AUTH: unlock(30)
        AUTH->>DB: failed_login_count = 0, locked_until = NULL
        API->>DB: INSERT audit_log STAFF_UNLOCKED {before failedLoginCount 5}
        API-->>K: 200
    else she forgot it
        K->>API: POST /api/v1/staff/30/password-reset
        API->>AUTH: resetPassword(30)
        AUTH->>DB: new bcrypt hash, change required, expires in 72 h, unlocked
        AUTH->>DB: revoke all sessions (ADMIN_REVOKED)
        API->>DB: INSERT audit_log STAFF_PASSWORD_RESET (no password)
        API-->>K: 200 {temporaryPassword} shown once
    end
```

Karthik cannot reset his own password here (`422`); he uses "Change password". He cannot unlock or reset another BRANCH_MANAGER or an ORG_ADMIN (`403`).

---

## 8. A Denied Cross-Branch Request

**Example:** Ravi, BRANCH_STAFF at TNG, edits the URL to look at Anna Nagar.

```mermaid
sequenceDiagram
    actor R as Ravi (BRANCH_STAFF, TNG only)
    participant SEC as Security chain
    participant BA as BranchAccessApi
    participant DB as MySQL
    R->>SEC: GET /api/v1/branches/1/staff (1 = ANN)
    SEC->>SEC: JWT valid, authority ORGANIZATION_STAFF_VIEW? (BRANCH_STAFF lacks it)
    SEC-->>R: 403 SHARED_FORBIDDEN
    R->>SEC: GET /api/v1/branches/1 (has ORGANIZATION_BRANCH_VIEW)
    SEC->>BA: check(branchId 1) for STAFF:40, org 1
    BA->>DB: SELECT organization_id, is_active FROM branch WHERE id = 1
    BA->>DB: SELECT 1 FROM staff_branch_assignment WHERE staff_user_id = 40 AND branch_id = 1
    BA-->>SEC: same organization, not assigned
    SEC-->>R: 403 ORGANIZATION_BRANCH_ACCESS_DENIED
    R->>SEC: GET /api/v1/branches/999 (another organization's branch)
    SEC->>BA: check(999)
    BA->>DB: branch 999 belongs to organization 2
    BA-->>SEC: not visible
    SEC-->>R: 404 SHARED_RESOURCE_NOT_FOUND (existence not revealed)
```

Nothing from branch 1 or 999 is read beyond the access check. The denial is logged at INFO with staff ID, branch ID and correlation ID (no audit row: nothing changed).

---

## 9. A Denied Privilege Escalation

```mermaid
sequenceDiagram
    actor K as Karthik (BRANCH_MANAGER, TNG)
    participant API as API (organization)
    participant P as StaffManagementPolicy
    K->>API: PUT /api/v1/staff/7/role {roleCode ORG_ADMIN} (7 = himself)
    API->>P: check(actor 7, target 7, newRole ORG_ADMIN)
    P-->>API: SELF
    API-->>K: 422 ORGANIZATION_SELF_MANAGEMENT_DENIED
    K->>API: POST /api/v1/staff {roleCode ORG_ADMIN, ...}
    API->>P: check(actor BRANCH_MANAGER, newRole ORG_ADMIN)
    P-->>API: role not below actor
    API-->>K: 403 ORGANIZATION_STAFF_MANAGEMENT_DENIED
    K->>API: POST /api/v1/staff/33/deactivate (Arun works at TNG and ANN)
    API->>P: Arun is visible (TNG), but not all his branches are Karthik's
    API-->>K: 403 ORGANIZATION_STAFF_MANAGEMENT_DENIED
    K->>API: GET /api/v1/staff/21 (Priya, ANN only)
    API->>P: Priya is not assigned to any of Karthik's branches
    API-->>K: 404 SHARED_RESOURCE_NOT_FOUND
```

Each denial is logged at INFO; nothing is changed, so nothing is audited. **403 vs 404 for staff:** a staff member the caller may *see* but not *manage* gives `403`; one the caller may not see at all gives `404`.
