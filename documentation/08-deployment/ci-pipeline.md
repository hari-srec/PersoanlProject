# BakeFlow – CI Pipeline

> **Created:** Phase 2 (07-Dec-2026) · **Status:** Implemented; first run green on 06-Dec-2026 (commit `b67aa7e`) · **Files:** `.github/workflows/ci.yml`, `.github/dependabot.yml`

## Table of Contents

1. [What Runs and When](#1-what-runs-and-when)
2. [Backend Job](#2-backend-job)
3. [Frontend Job](#3-frontend-job)
4. [Reports on Failure](#4-reports-on-failure)
5. [Version Pinning](#5-version-pinning)
6. [Dependabot](#6-dependabot)
7. [Running the Same Checks Locally](#7-running-the-same-checks-locally)
8. [Planned Additions](#8-planned-additions)

---

## 1. What Runs and When

| Trigger | Runs |
|---------|------|
| Push to `main` | Both jobs |
| Any pull request | Both jobs |
| Manual (`workflow_dispatch`) | Both jobs |

- The **backend** and **frontend** jobs run in parallel on `ubuntu-24.04`.
- A newer push to the same branch or pull request cancels the run still in progress (`concurrency`).
- The workflow token is read-only (`permissions: contents: read`).
- Timeouts: backend 30 minutes, frontend 15 minutes. First run: backend 1 min 13 s, frontend 19 s.

## 2. Backend Job

| Step | Detail |
|------|--------|
| Check out | `actions/checkout@v7.0.1` |
| JDK | `actions/setup-java@v6.3.0`, Temurin **21**, Maven cache keyed on `backend/pom.xml` |
| Build and test | `./mvnw -B -ntp verify` in `backend/` |

`verify` runs, in order: compile (with the MapStruct processor) → **unit tests** (`*Test`, surefire, includes `ModularityTest` and `ArchitectureTest`) → package → **integration tests** (`*IT`, failsafe, real MySQL through Testcontainers on the runner's Docker) → **Spotless** format check → **JaCoCo** report. Any failure fails the job.

## 3. Frontend Job

| Step | Detail |
|------|--------|
| Check out | `actions/checkout@v7.0.1` |
| Node | `actions/setup-node@v7.1.0` with `node-version-file: .nvmrc` (Node 26, required by `engine-strict=true`), npm cache keyed on `frontend/package-lock.json` |
| Install | `npm ci` (exact lock-file install) |
| Lint | `npm run lint` (ESLint, zero warnings allowed) |
| Format | `npm run format:check` (Prettier) |
| Test | `npm test -- --reporter=default --reporter=junit --outputFile.junit=reports/junit.xml` (Vitest; also writes a JUnit report) |
| Build | `npm run build` (`tsc -b` type check, then `vite build`) |

## 4. Reports on Failure

Reports are uploaded **only when a job fails** (accepted decision), kept for 14 days, with `actions/upload-artifact@v7.0.2`:

| Artifact | Contents |
|----------|----------|
| `backend-reports` | `target/surefire-reports/`, `target/failsafe-reports/`, `target/site/jacoco/`, `target/site/jacoco-it/` |
| `frontend-reports` | `frontend/reports/junit.xml` |

A failing Maven build stops before the JaCoCo `report` goal, so an extra failure-only step runs `./mvnw jacoco:report jacoco:report-integration` to build the coverage reports from the data already collected. It is skipped harmlessly when no coverage data exists, for example after a compile error.

Download artifacts from the run's summary page on GitHub (Actions → the run → *Artifacts*).

## 5. Version Pinning

Every action is pinned to a **full version tag** that was at least 14 days old when chosen (ADR-017; cut-off 23-Nov-2026 on 07-Dec-2026):

| Action | Tag | Released |
|--------|-----|----------|
| `actions/checkout` | v7.0.1 | 20-Jul-2026 |
| `actions/setup-java` | v6.3.0 | 14-Nov-2026 |
| `actions/setup-node` | v7.1.0 | 08-Oct-2026 (v7.2.0 of 02-Dec-2026 was too new) |
| `actions/upload-artifact` | v7.0.2 | 07-Oct-2026 |

Tags, rather than commit SHAs, are used for readability. All four are first-party GitHub actions. Pinning third-party actions to commit SHAs should be reconsidered in Phase 5.

## 6. Dependabot

`.github/dependabot.yml` opens update pull requests every **Monday** for:

| Ecosystem | Directory | Grouping |
|-----------|-----------|----------|
| Maven | `/backend` | Minor and patch updates grouped |
| npm | `/frontend` | Minor and patch updates grouped |
| GitHub Actions | `/` | – |
| Docker Compose images | `/` | – |

- **`cooldown: default-days: 14`** makes Dependabot follow the ADR-017 waiting period; **security updates ignore the cooldown**, which matches the ADR-017 security exception.
- **Ignore rules** (added 07-Dec-2026 after the first three Dependabot PRs conflicted with accepted ADRs and were closed):

  | Dependency | Ignored | Reason | Remove when |
  |------------|---------|--------|-------------|
  | `spring-boot-starter-parent`, `spring-modulith-bom` | Minor and major updates (patches still arrive) | Planned 4.2 upgrade before Phase 5 (ADR-016) | Starting the 4.2 upgrade |
  | `typescript` | Major updates | typescript-eslint does not support TypeScript 7 yet | typescript-eslint supports 7.x |
  | `mysql` (Docker image) | Versions `>= 9` | Stay on the 8.4 LTS line (ADR-019) | Next LTS line is adopted |

  The Maven and npm rules use `update-types`, which applies to version updates only, so **security updates are still proposed**. Docker images receive no Dependabot security updates, so the MySQL version range loses nothing.
- Nothing merges automatically; the owner reviews each pull request after CI is green.
- Not covered: the MySQL tag in `TestcontainersConfiguration.java` (update it together with `docker-compose.yml`), and the npm `overrides` (review them when ESLint updates; TD-11).

## 7. Running the Same Checks Locally

```bash
cd backend  && ./mvnw -B verify
cd frontend && npm ci && npm run lint && npm run format:check && npm test && npm run build
```

## 8. Planned Additions

| Addition | When |
|----------|------|
| JaCoCo coverage thresholds (NFR-41) enforced with `jacoco:check` | When the first business module (3.2) has meaningful code (TD-07) |
| Branch protection on `main` requiring both jobs | Owner action in GitHub settings, whenever pull requests are used |
| OpenAPI-to-TypeScript generation check | 3.1 |
| Container image build and push; deployment (CD) | Phase 5 |
| End-to-end tests (Playwright) | Phase 5 |
