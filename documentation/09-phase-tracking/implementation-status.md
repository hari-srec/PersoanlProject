# BakeFlow – Implementation Status

> **Last updated:** 07-Dec-2026 (module 3.1 Done) · **Owner:** project owner marks steps **Done** after review

## Table of Contents

1. [How to Use This File](#1-how-to-use-this-file)
2. [Summary](#2-summary)
3. [Phase 1 – Documentation](#3-phase-1--documentation)
4. [Phase 2 – Tech Stack & Project Setup](#4-phase-2--tech-stack--project-setup)
5. [Phase 3 – Module Implementation](#5-phase-3--module-implementation)
6. [Phase 4 and Phase 5](#6-phase-4-and-phase-5)
7. [Change Log](#7-change-log)

---

## 1. How to Use This File

- **Status values:** `Not started` · `In progress` · `Done` (Done only after owner review).
- **MVP stage:** `MVP-A` (branch operations), `MVP-B` (online ordering), `No` (post-MVP). See [feature-roadmap.md §4](../00-project-overview/feature-roadmap.md#4-mvp-definition).
- **Dependencies** refer to roadmap IDs ([feature-roadmap.md](../00-project-overview/feature-roadmap.md)).
- **Pending decisions** refer to open questions (OQ-xx) in [scope-and-assumptions.md](../00-project-overview/scope-and-assumptions.md#5-open-questions-oq-xx). OQ-01 to OQ-22 are resolved.
- Phase 1 is marked **Done** only after all documentation steps (1.1–1.8) are created and reviewed (master-prompt §6).
- Technical debt is tracked separately in [technical-debt.md](technical-debt.md).

---

## 2. Summary

| Phase | Status | Progress |
|-------|--------|----------|
| Phase 1 – Documentation | **Done** | 1.1 and 1.2 done; 1.3–1.8 merged into module design steps |
| Phase 2 – Tech stack & project setup | **Done** | Slices 0–8 done (07-Dec-2026); CI green |
| Phase 3 – Module implementation | **In progress** | 3 / 18 modules done (3.1, 3.2, 3.3) |
| Phase 4 – Advanced engineering | Not started | – |
| Phase 5 – Hardening & deployment | Not started | – |

---

## 3. Phase 1 – Documentation

**Change of plan (06-Dec-2026):** the separate documentation steps 1.3–1.8 are replaced by **just-in-time design**. Every Phase 3 module begins with a **DESIGN step** that adds the module's tables to `03-database-design/data-dictionary.md`, its endpoints to `04-api-documentation/` and its workflows to `05-business-workflows/`. The owner reviews the design before any code is written. Cross-cutting documents (system design, security, testing, deployment) grow with each module. A full consistency review happens when MVP-A is complete.

| ID | Name | Status | Dependencies | Deliverables | Pending decisions |
|----|------|--------|--------------|--------------|-------------------|
| 1.1 | Project overview, requirements & key decisions | **Done** (owner-reviewed 24-Nov-2026) | master-prompt.md | `00-project-overview/*` (7 docs), `02-system-design/design-decisions.md` (ADR-001 – 015), `09-phase-tracking/*`, `documentation/README.md` | None (OQ-01 – 22 resolved) |
| 1.2 | Technology stack documentation | **Done** (06-Dec-2026) | 1.1 | `01-technology-stack/`: `technology-stack.md`, `technology-justification.md`, `development-environment.md`, `coding-conventions.md`; ADR-016 – 034 (Proposed) | OQ-23, OQ-24, OQ-25, OQ-26 |
| 1.3 | Database design & data dictionary | Merged into module design steps | 1.1, 1.2 | `03-database-design/*`: ER diagram, schema, keys, indexes, normalisation, `data-dictionary.md`, sample data, SQL queries | – |
| 1.4 | Business workflows | Merged into module design steps | 1.3 | `05-business-workflows/*`: 16 workflows with sequence diagrams and examples | – |
| 1.5 | API documentation | Merged into module design steps | 1.3, 1.4 | `04-api-documentation/*`: endpoints per module with JSON examples, errors, roles | – |
| 1.6 | System design (HLD/LLD) & diagrams | Merged into module design steps | 1.3–1.5 | `02-system-design/*`: HLD, LLD, 9 required Mermaid diagrams | – |
| 1.7 | Security, testing & deployment documentation | Merged into module design steps | 1.5, 1.6 | `06-security/*` (incl. permission matrix), `07-testing/*`, `08-deployment/*` | Hosting platform, production SMTP provider |
| 1.8 | Consistency review & completion report | Merged into module design steps | 1.1–1.7 | Cross-document review, Phase 1 completion report | All remaining OQs |

---

## 4. Phase 2 – Tech Stack & Project Setup

| ID | Name | MVP | Status | Dependencies | Deliverables | Pending decisions |
|----|------|-----|--------|--------------|--------------|-------------------|
| 2 | Skeleton, Docker, Flyway, CI | MVP-A | **Done** (07-Dec-2026) | Phase 1 Done | See the slice table below. Planned items moved out of Phase 2: **Mailpit → 3.9** (C4), **idempotency store → 3.8** (C5); ShedLock pinned in 3.6; MapStruct's first mapper in 3.2 | None (OQ-23 – OQ-26 resolved) |

### Phase 2 slices

| Slice | Content | Result |
|-------|---------|--------|
| 0 | Plan, `git status` check, version-date checks, OQ-23 decision | Approved |
| 1 | Root files: `.gitignore`, `.editorconfig`, `.env.example`, `.nvmrc`, `.vscode/`, `docker-compose.yml` (MySQL 8.4.11 on 3307, Redis 8.10.2 on 6380) | Both containers healthy |
| 2 | Backend skeleton: Spring Boot 4.1.3, Maven Wrapper (Maven 3.10.2), profiles (`dev`, `test`), UTC settings, `audit_log` migration | App starts against Docker MySQL; Flyway applies the migration |
| 3 | Problem Details error handling, correlation ID, temporary security, OpenAPI, `GET /api/v1/system/info`, JSON settings | Accepted deviations: single `CurrentActorProvider`; `urn:bakeflow:problem:<code>` type |
| 4 | Audit framework: `AuditRecorder`, `AuditEntryRequest`, same-transaction write, `BaseEntity` with JPA auditing | Audit snapshot rule added to `CLAUDE.md` |
| 5 | Tests: unit, Spring Modulith, ArchUnit (5 rules), Testcontainers integration tests; Colima settings for Testcontainers | 38 unit + 7 integration tests green |
| 6 | Frontend skeleton: Vite 8, React 19.3, TypeScript 6.0, Tailwind 4, React Router 8, TanStack Query 5, Axios, Vitest; status page calling the backend | 13 tests; lint and build clean; npm security overrides (TD-11) |
| 7 | GitHub Actions CI (backend and frontend jobs, reports on failure) and Dependabot (14-day cooldown) | First run green (commit `b67aa7e`) |
| 8 | Root README (run from a fresh clone) and documentation updates; ArchUnit version aligned with Spring Modulith (1.5.1 → 1.4.2) | This update |

**Phase 2 documents:** [error-response-format.md](../04-api-documentation/error-response-format.md), [audit-framework.md](../02-system-design/audit-framework.md), [data-dictionary.md](../03-database-design/data-dictionary.md), [docker-architecture.md](../08-deployment/docker-architecture.md), [ci-pipeline.md](../08-deployment/ci-pipeline.md); updated: technology stack (exact versions), development environment, coding conventions, ADR amendments (ADR-011, 016, 017, 020, 022, 025, 028, 033), technical debt TD-01 – TD-13.

---

## 5. Phase 3 – Module Implementation

Rows are in **build order**: MVP-A first, then MVP-B, then post-MVP modules.

| ID | Name | MVP | Status | Dependencies | Deliverables (FRs) | Pending decisions |
|----|------|-----|--------|--------------|--------------------|-------------------|
| 3.1 | Authentication & authorization | MVP-A | **Done** (07-Dec-2026; manual two-tab browser check **not run yet** as of 07-Dec-2026, owner to report) | 2 | FR-ADM-13; auth foundation for FR-CUS-01/02. **Wires the real authenticated user as the audit actor** (replacing `system` for user actions). DESIGN delivered 07-Dec-2026: data dictionary §4, [auth-api.md](../04-api-documentation/auth-api.md), [authentication-workflows.md](../05-business-workflows/authentication-workflows.md), [authentication-and-authorization.md](../06-security/authentication-and-authorization.md), [permission-matrix.md](../06-security/permission-matrix.md), ADR-035 – 043 (Accepted), [implementation plan](plans/3.1-auth-implementation-plan.md) | None (OQ-27 – OQ-36 resolved) |
| 3.2 | Organization, branches & employees | MVP-A | **Done** (08-Dec-2026, fast mode; owner browser walk-through pending, [checklist](manual-tests/3.2-browser-walkthrough.md)) | 3.1 | FR-ADM-01, 02, 03, 16; FR-BR-38. DESIGN delivered 07-Dec-2026: data dictionary §5, [organization-api.md](../04-api-documentation/organization-api.md), [branch-api.md](../04-api-documentation/branch-api.md), [staff-api.md](../04-api-documentation/staff-api.md), [organization-workflows.md](../05-business-workflows/organization-workflows.md), [branch-access-control.md](../06-security/branch-access-control.md), permission-matrix §5, ADR-044 – 054 (Accepted), [implementation plan](plans/3.2-organization-implementation-plan.md) | None (OQ-37 – OQ-51 resolved) |
| 3.3 | Product catalog & pricing | MVP-A (partial) | **Done** (08-Dec-2026, fast mode; owner browser walk-through pending, [checklist](manual-tests/3.3-catalog-walkthrough.md)) | 3.2 | FR-ADM-04–06, 08; FR-BR-01, 02 (FR-ADM-07, FR-BR-03, FR-BR-04 post-MVP) | None (OQ-52 – 55 resolved) |
| 3.4 | Inventory: batches & stock movement ledger | MVP-A | **Done** (08-Dec-2026, with 3.5, fast mode; owner browser walk-through pending, [checklist](manual-tests/3.4-3.5-inventory-walkthrough.md)) | 3.3 | FR-BR-05, 06, 07. DESIGN delivered 08-Dec-2026: data dictionary §7, [inventory-api.md](../04-api-documentation/inventory-api.md), [inventory-workflows.md](../05-business-workflows/inventory-workflows.md), permission-matrix §7, ADR-062 – 065 (Accepted), [implementation plan](plans/3.4-3.5-inventory-implementation-plan.md) | None (OQ-56 – 60 resolved) |
| 3.5 | Inventory: FEFO allocation & concurrency | MVP-A | **Done** (08-Dec-2026, with 3.4; used by 3.8/3.10, no own screens) | 3.4 | FR-BR-08, 09, 10 | None (OQ-58 resolved) |
| 3.6 | Inventory: adjustments, expiry job & alerts | MVP-A | **Done** (09-Dec-2026, fast mode; owner browser walk-through pending, [checklist](manual-tests/3.6-inventory-operations-walkthrough.md)) | 3.5 | FR-BR-11, 12, 13, 14, 34. DESIGN: data dictionary §7, inventory-api §9 – §12, inventory-workflows §6 – §8, permission-matrix §7, ADR-066 – 069, [implementation plan](plans/3.6-inventory-operations-implementation-plan.md) | None (OQ-61 – 68 resolved) |
| 3.7 | Production management | MVP-A (partial) | Not started | 3.4 | FR-BR-15 (MVP-A), FR-BR-16 | – |
| 3.8 | POS & billing (invoices, GST, credit notes) | MVP-A | Not started | 3.3, 3.5 | FR-BR-20, 21, 23, 24, 25 | – |
| 3.12 | Discounts & near-expiry offers | MVP-A (POS) + MVP-B (online) | Not started | 3.6, 3.8 (MVP-A part); 3.9, 3.10 (MVP-B part) | FR-ADM-14; FR-BR-22, 27, 28 (MVP-A); FR-CUS-09 (MVP-B); FR-BR-26 (post-MVP) | – |
| 3.13 | Wastage management | MVP-A | Not started | 3.6 | FR-BR-29, 30; FR-ADM-15 | – |
| 3.16 | Analytics & reports | MVP-A (basic) | Not started | 3.8, 3.13 | FR-BR-17, 31; FR-ADM-10, 12 (MVP-A); FR-BR-18, 32; FR-ADM-09, 11, 17 (post-MVP) | – |
| 3.9 | Customer accounts & catalog browsing | MVP-B (partial) | Not started | 3.1, 3.3, 3.4 | FR-CUS-01–08, 20 (MVP-B); FR-CUS-21; FR-ADM-22 (post-MVP) | – |
| 3.10 | Cart, checkout, reservation & payment | MVP-B (partial) | Not started | 3.5, 3.9 | FR-CUS-10, 11, 12, 14 (MVP-B); FR-CUS-13 (post-MVP) | – |
| 3.11 | Order management & tracking | MVP-B (partial) | Not started | 3.8, 3.10 | FR-CUS-15, 16, 17; FR-BR-35 (MVP-B); FR-CUS-25, FR-BR-36 (post-MVP) | – |
| 3.14 | Inter-branch stock transfer | No | Not started | 3.5, 3.13 | FR-BR-37 | – |
| 3.15 | Notifications & audit trail (viewing) | No | Not started | 3.2 | FR-CUS-18; FR-BR-33, 39; FR-ADM-20 (audit capture already exists from Phase 2 / 3.1) | – |
| 3.17 | Demand forecasting & production recommendation | No | Not started | 3.7, 3.16 | FR-BR-19; FR-ADM-18 | – |
| 3.18 | Loyalty & reviews | No | Not started | 3.11 | FR-CUS-19, 22, 23, 24; FR-ADM-19, 21 | – |

---

## 6. Phase 4 and Phase 5

| ID | Name | Status | Dependencies | Deliverables | Pending decisions |
|----|------|--------|--------------|--------------|-------------------|
| 4 | Advanced engineering (Redis caching, async events, performance) | Not started | MVP modules | Redis 8 caching (ADR-030), domain events, query tuning, ledger reconciliation job | Cache invalidation rules |
| 5 | Hardening & deployment | Not started | MVP modules (Phase 4 recommended) | OWASP review, load and concurrency tests, backups and restore drill, monitoring, production deployment, Razorpay live mode; Spring Boot 4.2.x upgrade (OQ-25) | Hosting choice (step 1.7) |

---

## 7. Change Log

| Date | Step | Change |
|------|------|--------|
| 24-Nov-2026 | 1.1 | File created. 1.1 marked In progress, pending owner review. |
| 24-Nov-2026 | 1.1 | **Owner review applied; 1.1 marked Done.** Changes: (1) OQ-01 – OQ-22 marked Resolved with final answers and moved into documents as assumptions AS-48 – AS-58 or updates to existing AS items, FRs and ADRs. (2) OQ-01: GST rates stored per HSN code with effective dates (ADR-006, AS-05, FR-ADM-06). (3) OQ-02: ADR-010 format changed to `ANN/2627/000123`, credit-note series `ANNC/2627/00012`, with the 16-character GST reason. (4) OQ-04: no-show refund policy made a configurable organization setting (AS-32, FR-ADM-16). (5) OQ-13 changed: decreases need approval only above 5 units / ₹500, no self-approval, all adjustments audited (AS-54, FR-BR-11); OQ-23 raised for increases. (6) SG-08 accepted; other SGs Proposed – pending owner review. (7) Every MVP requirement labelled MVP-A or MVP-B; build order for both stages added to the roadmap; 3.12 split into POS (MVP-A) and online (MVP-B) parts; 3.16 basic reports depend only on 3.8 and 3.13. (8) Audit framework moved to Phase 2 (actor `system`), with 3.1 wiring the real user; 3.15 is viewing only. |
| 06-Dec-2026 | 1.2 | **1.2 marked Done.** ADR-016 – 034 accepted with the Phase 2 plan. OQ-24, OQ-25, OQ-26 resolved. Plan change: steps 1.3–1.8 merged into per-module design steps; consistency review at MVP-A completion. |
| 24-Nov-2026 | 1.2 | Step 1.2 started: technology stack, justification, development environment and coding conventions documents; ADR-016 – 034 added as Proposed; OQ-24 – OQ-26 raised. |
| 06-Dec-2026 | 2 | Phase 2 started. Slices 0–7 implemented and committed by the owner one by one. |
| 07-Dec-2026 | 2 | **Phase 2 marked Done** (owner instruction). Slices 0–8 complete; CI green. Documentation updated (see Phase 2 slices). ArchUnit `archunit-junit5` aligned to 1.4.2 to match Spring Modulith's ArchUnit core. Technical debt TD-01 – TD-13 recorded. Next: module 3.1 DESIGN step (not started). |
| 07-Dec-2026 | 3.1 | **3.1 marked In progress** (DESIGN step). Phase 2 follow-ups: Dependabot ignore rules added; version-policy rule 8 accepted. |
| 07-Dec-2026 | 3.1 | **Design approved** with review changes: 72-byte password rule, one generic login failure (OQ-33 = No), Origin check on login, JWT `typ` and HS256 pinning, Secure cookie outside dev, session revocation rule for 3.2, TD-14. OQ-27 – OQ-36 resolved; ADR-035 – 043 accepted. Implementation started (slice 1). |
| 07-Dec-2026 | 3.1 | **3.1 marked Done** (owner instruction). Slices 1–7 implemented: staff accounts, roles and permissions, JWT access tokens, rotating refresh sessions with reuse detection, lockout, bootstrap admin, real security configuration, frontend sign-in with cross-tab refresh coordination. Backend 171 unit + 57 integration tests, frontend 44 tests. Resolved TD-01, 02, 03, 10, 12, 13; added TD-16 – 19. Open item: the owner's manual two-tab browser check result was not yet reported. Next: 3.2 DESIGN step (not started). |
| 07-Dec-2026 | 3.1 / 3.2 | 3.1 close-out: the owner's manual two-tab browser test has **not been run yet** (owner answer); it stays open. **3.2 marked In progress (DESIGN).** |
| 07-Dec-2026 | 3.2 | **Design approved.** OQ-37 – OQ-51 resolved (recommendations accepted); ADR-044 – 054 accepted; coding-conventions §4.6 amended (dev seeder). Owner's design changes applied: branch access from current database data only (request-scoped cache; unassign/reassign/organization deactivation effective on the next request); temporary passwords from `SecureRandom` and the EFF Large Wordlist (7,776 words, ≈ 58.3 bits), always passing the full policy; race-safe last-ORG_ADMIN rule (organization row lock); deactivated branches: reads allowed for ORG_ADMIN, writes `409 ORGANIZATION_BRANCH_INACTIVE`, staff flagged `hasActiveBranch: false`, hidden from the switcher; branch switcher remembers the branch in `localStorage` with fallback. `ORGANIZATION_INACTIVE` is 403. 3.1 manual browser test still not reported. Implementation started (slice 1). |
| 07-Dec-2026 | 3.2 | **Slice 1 (schema and domain) done**, awaiting review: migrations V202612071200 – V202612071300 (+ test-only seed of organization 1), entities, scoped repositories, ArchUnit rule ADR-049 with self-test, `Gstin` with check digit, 10 permissions seeded. Backend 223 unit + 67 integration tests green. `no_show_refund_policy` check made case-sensitive before release; same issue in two committed 3.1 checks logged as TD-20. `OrganizationOwned` placed in `shared.domain`. |
| 07-Dec-2026 | 3.2 | Slice 1 approved and committed by the owner (TD-20 fix and `OrganizationOwned` in `shared.domain` accepted). **Slice 2 (organization and settings) done**, awaiting review: platform organization endpoints, own organization and settings endpoints, `OrganizationSettingsApi`, optimistic locking (`409 SHARED_CONFLICT`), audit of changed fields only; organization deactivation revokes staff sessions and blocks login/refresh (`StaffLoginEligibility`), remaining tokens get `403 ORGANIZATION_INACTIVE`. TD-20 resolved (migrations V202612071400/1410, `CheckConstraintCaseSensitivityIT`, conventions §4.5); TD-21 opened. Backend 266 unit + 86 integration tests green. |
| 07-Dec-2026 | 3.2 | Slice 2 approved and committed (plan changes and the 403 doc correction accepted; TD-21 to be fixed in slice 3). **Slice 3 (branches and branch access) done**, awaiting review: branch endpoints and opening hours, platform branch list, `BranchAccessApi`/`BranchAccessService` (current data, per-request cache), `@RequiresBranchPermission` / `@RequiresBranchWritePermission` / `@InactiveBranchAllowed`, four ArchUnit branch rules with self-tests, `PasswordBlockedWordsProvider` (branch names/codes, organization name). TD-21 resolved: `AccessRuleInterceptor` enforces authentication → permission → branch scope before the body is read; method security kept as second layer (ADR-048 amended). `BranchScopeContractIT` with invalid and malformed bodies. Backend 295 unit + 106 integration tests green. |
| 08-Dec-2026 | 3.2 | Owner switched to **fast mode** (CLAUDE.md): slices are committed after a green build and work continues. **Slice 4 (staff management) done:** staff endpoints incl. unlock, password reset, sessions; `StaffManagementPolicy` (ADR-047, 60-case table); temporary passwords from `SecureRandom` + EFF list (1,000-password policy test); expiry after 72 h (`TEMPORARY_PASSWORD_EXPIRED`); race-safe last ORG_ADMIN (`LastOrgAdminConcurrencyIT`); sessions revoked on role change and deactivation; `GET /branches/{id}/staff`. TD-17 and TD-04 resolved. Backend 378 unit + 127 integration tests green. |
| 08-Dec-2026 | 3.2 | **Slice 5 (cross-cutting tests, coverage, dev data) done:** `CrossOrganizationIT` (every ID endpoint, both directions, 404 and no data); JaCoCo merge + check (ADR-054, TD-07 resolved; 94.9 % lines / 82.1 % branches); `DevDataSeeder` (dev profile only) with documented users in the README; `DevDataSeederIT` (real dev profile) and `DevDataSeederProfileIT`. Backend 378 unit + 132 integration tests green. |
| 08-Dec-2026 | 3.2 | **Slice 6 (frontend) done:** lazy admin area (organization, settings, branches with opening hours, staff with role/branches/unlock/reset/sessions, platform organizations for SUPER_ADMIN), header branch switcher with `localStorage` memory and fallback, one-time temporary password dialog. Frontend 68 tests (24 new), lint/format/build green; admin chunk 36 kB, start-up bundle 553 kB (TD-19 partly addressed, stays open). |
| 08-Dec-2026 | 3.2 | **Slice 7 (close-out) done; module 3.2 Done.** Design documents switched to Implemented; README lists the dev users; [browser walk-through checklist](manual-tests/3.2-browser-walkthrough.md) written (section A is the still-pending 3.1 two-tab test). Debt: TD-04, TD-07, TD-17, TD-20, TD-21 resolved; TD-19 partly addressed; TD-22 added. Final: backend 378 unit + 132 integration tests, coverage 94.9 % lines / 82.1 % branches; frontend 68 tests. **Open owner items:** 3.1 two-tab test and the 3.2 walk-through (not run yet). |
| 08-Dec-2026 | 3.3 | **Design accepted (fast mode):** data dictionary §6 (10 tables), catalog-api.md, catalog-workflows.md, permission-matrix §6 (8 permissions), ADR-055 – 061. Owner answered OQ-52 – 55 (recommendations): no back-dating (prices/costs from an instant, GST from an IST date), ORG_ADMIN-only price/cost/tax changes and cost visibility, paise allowed, availability only when sellable. Implementation started. |
| 08-Dec-2026 | 3.3 | **Slice 1 (schema and domain) done:** migrations `V202612081000` – `V202612081050` (10 tables + 8 permissions; first numbering used minutes 60–90 and was caught by `MigrationNamingTest`), entities, ADR-056 period rules, scoped repositories with parent-row locks, `OrganizationAccessApi`/`OrganizationDirectoryApi`. Backend 393 unit + 137 integration tests green. |
| 08-Dec-2026 | 3.3 | **Slice 2 (categories and tax) done:** category endpoints incl. reorder; HSN codes and GST rate scheduling/cancellation; IST midnight boundary test; `PeriodConcurrencyIT` found a REPEATABLE READ snapshot issue (history read before the lock wait) → history is now read with a locking read after the parent lock (ADR-056 amended). `AuditChange` moved to the audit module's published root. Backend 393 unit + 145 integration tests green. |
| 08-Dec-2026 | 3.3 | **Slice 3 (products, variants, prices, costs) done:** product and variant endpoints; price/cost timelines (now or scheduled, no back-dating, cancel latest before start); published `CatalogApi` (`pricingAt`, `isSoldAt`, `variantInfo`, `standardCostAt`); point-in-time tests before/at/after and at the IST GST boundary; `CostVisibilityIT` discovers every catalog GET endpoint and checks all roles; price/cost concurrency. Backend 393 unit + 157 integration tests green. |
| 08-Dec-2026 | 3.3 | **Slice 4 (branch catalog) done:** `GET /branches/{id}/catalog` and `PUT …/catalog/variants/{variantId}` (POS/online availability, low-stock threshold); switching on requires a sellable, active variant (ADR-058); `isSoldAt` verified; `BranchScopeContractIT` covers both endpoints automatically (explicit discovery assertion added). Backend 393 unit + 161 integration tests green. |
| 08-Dec-2026 | 3.3 | **Slice 5 (images) done:** `shared.storage.FileStorage` + `LocalDiskFileStorage` (strict key pattern, root containment, atomic writes); `ImageInspector` (magic bytes, ≤ 2 MB, ≤ 4,000 px from the header, re-encode strips metadata and appended bytes); upload/delete with rollback-safe file handling; public `GET /api/v1/product-images/{key}` (nosniff, inline, immutable cache); 413 `SHARED_PAYLOAD_TOO_LARGE`. Negative tests: disguised content, oversized, path traversal in key and file name. Backend 406 unit + 165 integration tests green. |
| 08-Dec-2026 | 3.3 | **Slice 6 (dev data and cross-cutting) done:** `CatalogDevDataSeeder` (dev only; 6 categories, 19 products, 23 variants with prices, costs and availability; HSN codes and GST rates clearly marked PLACEHOLDER); `CrossOrganizationIT` rewritten to cover **every** ID path variable (staff, branch and catalog; a new variable without a registered test ID fails the test), including the multipart upload. Backend 406 unit + 165 integration tests green. |
| 08-Dec-2026 | 3.3 | **Slice 7 (frontend) done:** catalog admin pages in the lazy admin area (products with sizes, price history and scheduling in IST, standard costs only with the cost permission and never requested otherwise, images; categories with reordering; tax with rate scheduling/cancellation); new lazy `/branch` area with the branch catalog (POS/online switches, low-stock threshold; read-only for branch staff). Frontend 78 tests (10 new), lint/format/build green; chunks: admin 51.7 kB, branch 2.9 kB, start-up 553.7 kB (TD-19 unchanged). |
| 08-Dec-2026 | 3.3 | **Slice 8 (close-out) done; module 3.3 Done.** Catalog documents switched to Implemented; Flyway history in the data dictionary completed for 3.2 and 3.3 (3.2 rows had been missed); [browser checklist](manual-tests/3.3-catalog-walkthrough.md); debt TD-23 – TD-25 added. Final: backend 406 unit + 165 integration tests; frontend 78 tests. **Open owner items:** confirm real HSN codes and GST rates with the accountant (seed values are placeholders); 3.1 two-tab test, 3.2 and 3.3 browser walk-throughs not run yet. |
| 08-Dec-2026 | 3.4 + 3.5 | **Modules 3.4 + 3.5 Done (fast mode).** Batches with quantity identity, append-only ledger, stock receipt, stock views, FEFO allocation (`InventoryApi`) with reservations, expiry job and deadlock retry (ADR-062 – 065; ADR-064 revised by the owner: primary-key lock order + retry). OQ-56 – 60 resolved. Debt added: TD-26 – TD-29. Owner browser walk-through pending ([checklist](manual-tests/3.4-3.5-inventory-walkthrough.md)). |
| 09-Dec-2026 | 3.6 | **Module 3.6 Done (fast mode).** ShedLock 7.11.0 for all jobs (TD-29 closed), stock adjustments with thresholds and approval, batch expiry job, expiry write-off records, batch block/unblock, alerts with header badge, session purge (TD-14 closed); Spring Modulith moments auto-configuration excluded (it enabled scheduling in tests). ADR-066 – 069, OQ-61 – 68. Debt added: TD-30. Owner browser walk-through pending ([checklist](manual-tests/3.6-inventory-operations-walkthrough.md)). |
