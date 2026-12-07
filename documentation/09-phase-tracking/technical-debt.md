# BakeFlow – Technical Debt Register

> **Step:** 1.1 (file), entries from Phase 2 · **Last updated:** 07-Dec-2026 (end of Phase 2) · **Open entries:** 13 (6 resolved in 3.1)

## What this file is for

**Technical debt** is any shortcut we knowingly take to deliver faster, and which we will have to "pay back" later with extra work. Examples: a missing test, a hard-coded setting, a temporary workaround, or a query that is fine now but will be slow at higher volumes.

Debt is not always bad. It is often the right trade-off for a single developer. It becomes dangerous only when it is **invisible**. This register keeps it visible so it can be planned into Phase 4 (advanced engineering) or Phase 5 (hardening), or fixed in a later module.

## When to add an entry

Add an entry whenever:

- a module is marked Done with a known shortcut,
- an NFR target is temporarily not met,
- a decision in [design-decisions.md](../02-system-design/design-decisions.md) is implemented only partly, or
- a code review finds something worth fixing but not urgent.

## Entry format

| ID | Date | Module | Description | Why it was accepted | Impact / risk | Plan to resolve (target phase) | Status |
|----|------|--------|-------------|---------------------|---------------|-------------------------------|--------|

IDs use the pattern `TD-01`, `TD-02`, … and are never reused. Status values: `Open`, `Planned`, `Resolved`.

## Current entries

| ID | Date | Module | Description | Why it was accepted | Impact / risk | Plan to resolve (target phase) | Status |
|----|------|--------|-------------|---------------------|---------------|-------------------------------|--------|
| TD-01 | 06-Dec-2026 | shared (security) | **Temporary `SecurityConfig`**: no authentication exists. Only `GET` health, OpenAPI/Swagger, `/api/v1/system/**` and `/error` are public; **every other request is denied** (401). HTTP Basic, form login and logout are disabled; an empty `InMemoryUserDetailsManager` bean stops Spring Boot from generating a default user and password | Authentication is module 3.1; Phase 2 must not invent a throw-away login | None while no business endpoints exist; the class is clearly marked TEMPORARY | Replace with JWT resource-server configuration and role rules (3.1) → **Done in 3.1: real `SecurityConfig` (JWT resource server, method security, deny by default; ADR-042)** | Resolved |
| TD-02 | 06-Dec-2026 | shared (security) | **CSRF protection disabled** | The API is stateless and uses no cookies yet, so CSRF does not apply | Becomes relevant when the refresh-token cookie arrives (ADR-024) | 3.1: keep CSRF off for bearer-token endpoints, protect the refresh endpoint with SameSite=Strict plus an `Origin` check (ADR-024), and document the decision → **Done in 3.1: decided in ADR-038 (SameSite=Strict cookie + Origin allow-list on login/refresh/logout)** | Resolved |
| TD-03 | 06-Dec-2026 | audit, shared | **Actor is always `SYSTEM`**: `SystemActorProvider` fills `audit_log.created_by` and `created_by`/`updated_by` on all `BaseEntity` tables | No users exist before 3.1 (planned in the 1.1 review) | Audit entries written before 3.1 cannot name a person (only test data exists before then) | `CurrentActorProvider` implementation based on the authenticated principal, returning `STAFF:<id>` / `CUSTOMER:<id>`, and `SYSTEM` for jobs (3.1) → **Done in 3.1: `SecurityContextActorProvider` (`STAFF:<id>` + role, `SYSTEM` otherwise)** | Resolved |
| TD-04 | 06-Dec-2026 | audit | **`audit_log.organization_id` and `branch_id` have no foreign keys** | The `organization` and `branch` tables do not exist yet | Invalid IDs could be stored (only test data until 3.2) | Migration adding `fk_audit_log_organization_id` and `fk_audit_log_branch_id` (3.2) | Planned (3.2 design: close as decision, ADR-053) |
| TD-05 | 06-Dec-2026 | shared (config) | **Swagger UI and `/v3/api-docs` are public** in every profile | Needed for development and learning; no sensitive endpoints exist | In production, the API description helps attackers map the API | Disable or protect them in the production profile (Phase 5; review in 3.1 when real endpoints exist) | Open |
| TD-06 | 06-Dec-2026 | build | **MySQL image tag defined twice** (`docker-compose.yml` and `TestcontainersConfiguration.java`); Dependabot sees only the compose file | Testcontainers needs the tag in code; a shared constant across YAML and Java is not worth the complexity | Development and test databases could drift to different versions | Change both together (noted in both files' documentation); revisit if a drift happens | Open |
| TD-07 | 06-Dec-2026 | build | **JaCoCo coverage thresholds not enforced** (NFR-41). The `report` goal covers unit tests only; integration-test coverage (`jacoco-it.exec`) is collected but not merged into the main report | There is almost no business code to measure in Phase 2 | Coverage could fall unnoticed once modules arrive | Add `jacoco:merge` + `jacoco:check` with the NFR-41 targets when module 3.2 has meaningful code | Planned (3.2 design: ADR-054) |
| TD-08 | 06-Dec-2026 | build | **Maven logs `401` warnings** for Flyway's private Redgate repository metadata during dependency resolution | Caused by a repository declared in Flyway's own POM; the build is not affected | Noise in build logs | Recheck after Flyway upgrades; add a mirror exclusion only if it starts failing builds | Open |
| TD-09 | 06-Dec-2026 | frontend | **`fsevents` install script blocked** by npm 11's default script policy | Safer default; Vite file watching and hot reload work without it | Slightly less efficient file watching on macOS | Leave blocked unless watching becomes slow; then approve it explicitly (`npm install-scripts approve fsevents`) | Open |
| TD-10 | 07-Dec-2026 | all (backend) | **`@NullMarked` (JSpecify) not applied** to packages, although coding-conventions §3 requires it | Little code in Phase 2; better to introduce with the first business module and fix warnings once | Nullness mistakes are not flagged by tools | Add `@NullMarked` to every `package-info.java` and fix the resulting warnings (3.1) → **Done in 3.1 slice 1: `@NullMarked` on all packages, `@Nullable` where null occurs (enforcement: TD-15)** | Resolved |
| TD-11 | 06-Dec-2026 | frontend | **npm `overrides` for `cross-spawn` 7.1.2 and `minimatch` 11.0.10**, released after the ADR-017 cut-off (security exception) | Fix a critical (`cross-spawn`) and a low (`minimatch`) advisory in ESLint's transitive dependencies; `npm audit` reports 0 vulnerabilities | Overrides can mask a later incompatible requirement, and Dependabot does not update them | Remove the overrides once ESLint and its dependencies require fixed versions; check at every ESLint upgrade | Open |
| TD-12 | 07-Dec-2026 | audit | **NFR-29 asks for the actor's role** (who = user ID and role); the actor key `STAFF:<id>` holds no role | Roles do not exist before 3.1 | Audit entries would not show the role a user had at the time | Decide in the 3.1 design step (for example an `actor_role` column added by migration) → **Done in 3.1: `audit_log.actor_role` (ADR-043)** | Resolved |
| TD-13 | 07-Dec-2026 | build | **MapStruct compatibility only partly verified**: the processor is configured and builds on Spring Boot 4.1.3, but no mapper exists yet (the compiler warns that the MapStruct options are unused) | Writing a mapper without a real use case would be dead code | A Boot 4 incompatibility could appear in the first module | First mapper in 3.2 completes the check; fallback is hand-written mappers (ADR-022) → **Done in 3.1 slice 5: `StaffProfileMapper` with `BakeFlowMapperConfig`; generated bean verified in integration tests** | Resolved |
| TD-14 | 07-Dec-2026 | auth | **Expired staff sessions and refresh tokens are never purged** (about 2,400 token rows per day at MVP volume) | A safe scheduled job needs ShedLock (ADR-025), which arrives in 3.6 | The tables grow; look-ups stay fast through the unique hash index, but storage and backups grow | Scheduled purge job with ShedLock in **3.6**: delete sessions (and their tokens) 30 days after expiry or revocation | Open |
| TD-15 | 07-Dec-2026 | all (backend) | **No nullness checker**: `@NullMarked` and `@Nullable` (TD-10) are not enforced at compile time (no NullAway / Error Prone), so they act as documentation and IDE hints only | Adding Error Prone and NullAway changes the compiler set-up and needs a clean-up pass; not needed for 3.1 | A null-related bug can still compile | Evaluate NullAway (with Error Prone) in **Phase 4** | Open |
| TD-16 | 07-Dec-2026 | auth | **No IP-based or global rate limiting.** Lockout is per account only, so slow password spraying across many usernames, and flooding `audit_log` with failed logins, are possible | Needs a shared counter store; Redis arrives in Phase 4 | Brute-force across accounts is limited only by the password policy | Redis-backed rate limiting on login (per IP and global) in **Phase 4** | Open |
| TD-17 | 07-Dec-2026 | auth | **No admin unlock and no session list.** A locked account unlocks itself after 15 minutes; staff cannot see or end their other sessions individually | Staff management (who may unlock whom) is module 3.2 | A locked manager waits 15 minutes; a lost device is signed out only by a password change | `StaffAccountApi` unlock + revoke-sessions actions in **3.2** | Planned (3.2 design: staff security endpoints) |
| TD-18 | 07-Dec-2026 | frontend, deployment | **No Content Security Policy headers.** CSP is the main XSS defence; the access token lives in memory and is shared between tabs over BroadcastChannel (accepted, security doc §11.1) | Header policy depends on the production hosting set-up (reverse proxy, asset origins) | An XSS bug could run script that calls the API as the user | Strict CSP (`script-src 'self'`, no inline scripts, `frame-ancestors 'none'`) at the reverse proxy in **Phase 5** | Open |
| TD-19 | 07-Dec-2026 | frontend | **Bundle size 539 kB (170 kB gzip)**, above Vite's 500 kB advisory, after adding React Hook Form and Zod | Only one area exists; splitting now would be premature | Slower first load on weak mobile connections | Lazy-loaded route areas `/shop`, `/branch`, `/admin` (ADR-026) when the first real screens arrive | Planned (3.2 design: lazy admin area) |

## Related documents

- [implementation-status.md](implementation-status.md)
- [design-decisions.md](../02-system-design/design-decisions.md) – Phase 2 amendments
