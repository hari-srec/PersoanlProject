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
2. **Work in small, reviewable slices.** After each slice: run the relevant build or tests, show the result, summarise, and wait for the owner's "continue".
3. **Design before code.** Every Phase 3 module starts with a DESIGN step (data dictionary, API docs, workflows) that the owner reviews before any code is written.
4. **No git commits, pushes, resets or staging changes.** The owner commits. Read-only git commands (`git status`, `git log`, `git diff`) are fine.
5. **Ask before touching the developer's machine configuration** (`~/.zshrc`, `~/.testcontainers.properties`, Homebrew, Colima settings). Never put machine-specific paths or secrets in the repository.
6. **Version policy (ADR-017):** pin exact versions; only use releases that are at least 14 days old; let the Spring Boot BOM manage what it manages.
7. **Never weaken a safety rule to make a test pass.** Stock never goes negative, expired batches are never sold, money is `BigDecimal`, timestamps are UTC.
8. **Report honestly.** If a test fails or a step was skipped, say so with the output.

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

**Always build with `./mvnw -B clean verify`, never without `clean`.** VS Code's Java extension (Eclipse compiler) also compiles into `backend/target/classes`. `clean` removes stale output, but the extension can still **overwrite classes during a running build**, notably MapStruct-generated mappers (seen in 3.1 slice 5: the mapper class lost its `implements` clause and the application context failed). Symptoms: `Unresolved compilation problem`, unexpected `ClassNotFoundException`, or a missing generated bean. If that happens, verify in a copy outside the workspace (or with VS Code's Java build paused) before concluding the code is wrong.

## 5. Common commands

```bash
docker compose up -d                 # start MySQL and Redis
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
cd backend && ./mvnw -B clean verify # all backend tests (needs Docker) – ALWAYS with clean (see below)
cd frontend && npm ci && npm run dev # frontend on http://localhost:5173
cd frontend && npm run lint && npm test && npm run build
```
