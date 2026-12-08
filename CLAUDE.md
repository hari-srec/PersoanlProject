# CLAUDE.md – Working Rules for AI Assistants

This file tells AI coding assistants (and humans) how to work on **BakeFlow**, a multi-branch bakery management and online ordering platform. Read it before changing anything.

## 1. Read first

| Need | Document |
|------|----------|
| Overview and navigation | `documentation/README.md` |
| Requirements (BR, FR, NFR) | `documentation/00-project-overview/` |
| Roadmap and MVP stages | `documentation/00-project-overview/feature-roadmap.md` |
| Current progress | `documentation/09-phase-tracking/implementation-status.md` |
| Technology and versions | `documentation/01-technology-stack/technology-stack.md` |
| **Coding conventions (binding)** | `documentation/01-technology-stack/coding-conventions.md` |
| **Architecture decisions (binding)** | `documentation/02-system-design/design-decisions.md` (ADR-001 onward) |
| Error format, audit, tables | `04-api-documentation/error-response-format.md`, `02-system-design/audit-framework.md`, `03-database-design/data-dictionary.md` |
| Known shortcuts | `documentation/09-phase-tracking/technical-debt.md` |

`documentation/master-prompt.md` is the original brief: **read-only**. Its Phase 0–12 numbering is superseded by the roadmap.

## 2. Non-negotiable rules

1. **Follow the accepted ADRs and the coding conventions exactly.** If a request conflicts with them, say so and stop. Do not silently deviate.
2. **Fast mode: work in slices without stopping.** After each slice run `./mvnw -B clean verify` (plus `npm run lint`, `npm run format:check`, `npm test`, `npm run build` when the frontend changed). When everything is green, **commit the slice on the current branch** with a Conventional Commit message (docs updated in the same commit as the code) and continue with the next slice. **Stop only when:**
   1. a build or test still fails after 3 fix attempts;
   2. a business or security decision is genuinely the owner's (not a technical detail): group all such questions and ask them at once, each with a recommendation;
   3. a design would contradict an Accepted ADR or a business rule;
   4. a new dependency is needed (follow ADR-017, list it; continue if it passes the 14-day rule);
   5. the module is complete. Then give **one final report**: what was built, key decisions, debt added and closed, test counts, commits (hash + message), and what the owner must test in the browser (including still-pending manual tests).
3. **Design before code.** Every Phase 3 module starts with a DESIGN step (data dictionary, API docs, workflows). Apply your own recommendations to technical choices, record them as ADRs (Accepted) and continue into implementation. Stop only for open questions that change business behaviour (money, GST, stock rules, permissions, customer-facing rules), each with a recommendation.
4. **Git:** you may stage, commit and create branches. **Never push, never merge into `main`, never rewrite history** (no amend, rebase, reset of shared commits), **never force anything.**
5. **Ask before touching the developer's machine configuration** (`~/.zshrc`, `~/.testcontainers.properties`, Homebrew, Colima settings). Never put machine-specific paths or secrets in the repository.
6. **Version policy (ADR-017):** pin exact versions; only use releases that are at least 14 days old; let the Spring Boot BOM manage what it manages.
7. **Never weaken a safety rule to make a test pass.** Stock never goes negative, expired batches are never sold, money is `BigDecimal`, timestamps are UTC.
8. **Report honestly.** If a test fails or a step was skipped, say so with the output.
9. **Quality rules stay:** TDD where sensible, all negative and security tests, ArchUnit and `BranchScopeContractIT` green, no secrets in logs or audit.

## 3. Key technical rules (summary – details in the conventions)

- Modular monolith, package-by-module: `com.bakeflow.<module>.{api, application, domain, infrastructure}`. The module **root package** is its published interface; sub-packages are internal (Spring Modulith verifies this).
- No entities in API responses; DTOs are Java records; no Lombok; MapStruct for mapping.
- `@Transactional` only in `application` services.
- Every schema change is a Flyway migration named `V<yyyyMMddHHmm>__<module>_<description>.sql`; Hibernate runs with `ddl-auto=validate`.
- Errors use RFC 9457 Problem Details with `code`, `traceId`, `errors`.
- JSON: camelCase, money as strings (`"180.00"`), timestamps ISO-8601 UTC (`...Z`).
- Audit: important changes are recorded through the `audit` module's `AuditRecorder`, inside the same transaction.
- **Audit snapshots must never contain passwords, password hashes, tokens, OTPs, or full card/UPI payment details. Snapshot only the fields needed to explain the change.**

## 4. Local environment

| Service | Host port |
|---------|-----------|
| Backend (Spring Boot) | 8080 |
| Frontend (Vite) | 5173 |
| MySQL 8.4 (Docker) | **3307** |
| Redis 8 (Docker) | **6380** |

Docker runs through **Colima** on the owner's Mac. If image pulls fail with DNS errors, run `colima restart`.

**Long builds and sleep:** if the Mac sleeps during `./mvnw -B clean verify`, time-based integration tests fail (expired 15-minute access tokens, lockout windows) and the build seems to take hours (seen 08-Dec-2026). Run unattended builds as `caffeinate -i ./mvnw -B clean verify` (blocks idle sleep for that command only; no settings change).

**Always build with `./mvnw -B clean verify`, never without `clean`.** VS Code's Java extension (Eclipse compiler) also compiles into `backend/target/classes`. `clean` removes stale output, but the extension can still **overwrite classes during a running build**, notably MapStruct-generated mappers (seen in 3.1 slice 5: the mapper class lost its `implements` clause and the application context failed). Symptoms: `Unresolved compilation problem`, unexpected `ClassNotFoundException`, or a missing generated bean. If that happens, verify in a copy outside the workspace (or with VS Code's Java build paused) before concluding the code is wrong.

## 5. Common commands

```bash
docker compose up -d                 # start MySQL and Redis
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
cd backend && ./mvnw -B clean verify # all backend tests (needs Docker) – ALWAYS with clean (see below)
cd frontend && npm ci && npm run dev # frontend on http://localhost:5173
cd frontend && npm run lint && npm test && npm run build
```
