# BakeFlow – Docker Architecture

> **Created:** Phase 2 (07-Dec-2026) · **Status:** Local development implemented; production images and deployment stack are designed in Phase 5 · **Decisions:** [ADR-019](../02-system-design/design-decisions.md#adr-019--mysql-84-lts), [ADR-030](../02-system-design/design-decisions.md#adr-030--redis-for-caching-only-introduced-in-phase-4)

## Table of Contents

1. [Local Development Topology](#1-local-development-topology)
2. [Services](#2-services)
3. [Configuration and Secrets](#3-configuration-and-secrets)
4. [Everyday Commands](#4-everyday-commands)
5. [Testcontainers](#5-testcontainers)
6. [Planned Additions](#6-planned-additions)

---

## 1. Local Development Topology

In development, only the **data services** run in Docker. The backend and frontend run directly on the Mac, for fast restarts, debugging and hot reload.

```mermaid
flowchart LR
    subgraph Mac["Developer Mac"]
        B["Browser<br/>localhost:5173"]
        V["Vite dev server :5173<br/>(npm run dev)"]
        S["Spring Boot :8080<br/>(./mvnw spring-boot:run, profile dev)"]
        subgraph Docker["Docker (Colima VM) – compose project 'bakeflow'"]
            M[("bakeflow-mysql<br/>mysql:8.4.11<br/>host 3307 → 3306")]
            R[("bakeflow-redis<br/>redis:8.10.2<br/>host 6380 → 6379")]
        end
    end
    B -- "page, JS" --> V
    B -- "/api/* (same origin)" --> V
    V -- "proxy /api → 127.0.0.1:8080" --> S
    S -- "JDBC localhost:3307" --> M
    S -. "Phase 4 only" .-> R
```

- The browser talks only to `localhost:5173`. Vite forwards `/api` to the backend, so the SPA and API share one origin and **no CORS** is needed (ADR-024).
- Host ports **3307** and **6380** avoid clashes with a locally installed MySQL (3306) or Redis (6379).
- The backend has **no Redis dependency** until Phase 4 (ADR-030 amendment); the container exists so the local environment is complete.

## 2. Services

Defined in the root `docker-compose.yml` (compose project name `bakeflow`).

| Setting | `mysql` | `redis` |
|---------|---------|---------|
| Image | `mysql:8.4.11` (pinned, ADR-017) | `redis:8.10.2` (pinned) |
| Container name | `bakeflow-mysql` | `bakeflow-redis` |
| Host port | `${MYSQL_HOST_PORT:-3307}` → 3306 | `${REDIS_HOST_PORT:-6380}` → 6379 |
| Server options | `--character-set-server=utf8mb4`, `--collation-server=utf8mb4_0900_ai_ci`, `--default-time-zone=+00:00`; `TZ=UTC` | `--appendonly no` (cache only; data may be lost on restart) |
| Data | Named volume `mysql-data` | Named volume `redis-data` |
| Health check | `mysqladmin ping` every 5 s (30 s start period, 20 retries) | `redis-cli ping` every 5 s |
| Restart policy | `unless-stopped` | `unless-stopped` |
| Credentials | `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` from `.env` (compose fails with a clear message if missing) | None (bound to localhost through the published port; development only) |

The database schema is **not** created by Docker. Flyway creates and migrates it when the backend starts.

## 3. Configuration and Secrets

| File | In Git | Purpose |
|------|--------|---------|
| `.env.example` | Yes | Template with **development-only** values and comments |
| `.env` | **No** (git-ignored) | Your copy: `cp .env.example .env`. Read automatically by `docker compose` |
| `backend/src/main/resources/application.yml` | Yes | Datasource from `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` with **no defaults**, so a missing setting fails fast outside development |
| `backend/src/main/resources/application-dev.yml` | Yes | Defaults matching `.env.example` (`localhost:3307`, user `bakeflow`), so `-Dspring-boot.run.profiles=dev` works without exporting anything |

Production passwords never appear in any of these files (Phase 5: environment variables or the hosting platform's secret store).

## 4. Everyday Commands

```bash
docker compose up -d                 # start (creates volumes on first run)
docker compose ps                    # status; wait for "healthy"
docker compose logs -f mysql         # follow MySQL logs
docker compose exec mysql mysql -ubakeflow -p bakeflow     # SQL shell (password from .env)
docker compose exec redis redis-cli  # Redis shell
docker compose stop                  # stop, keep data
docker compose down                  # remove containers, keep volumes (data)
docker compose down -v               # remove containers AND volumes – next start is an empty database
```

If image pulls fail on Colima with a DNS error (`lookup … [::1]:53: connection refused`), run `colima restart`.

## 5. Testcontainers

Integration tests (`*IT`) do **not** use the compose services. Each test run starts its own throw-away MySQL container:

- Image `mysql:8.4.11` with the same character set, collation and UTC options (`TestcontainersConfiguration`).
- Connected with `@ServiceConnection`, so Spring Boot sets the datasource automatically on a random port.
- One container is shared by all integration tests in a run (one Spring context); Testcontainers' Ryuk container removes it afterwards.
- Flyway runs the real migrations plus test-only ones (`db/testmigration`).

On Colima, Testcontainers needs two machine-level settings (`~/.testcontainers.properties` and `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE`), described in [development-environment.md §2.7](../01-technology-stack/development-environment.md#27-docker-colima). GitHub Actions runners need nothing extra.

**Keep the image tags in sync:** when the MySQL version changes, update both `docker-compose.yml` and `TestcontainersConfiguration.java` (Dependabot only sees the compose file).

## 6. Planned Additions

| Addition | When | Notes |
|----------|------|-------|
| **Mailpit** (`axllent/mailpit`, SMTP 1025, web inbox 8025) | Module 3.9 (first email: password reset) | Deferred from Phase 2 (plan item C4) so no unused container runs before it is needed |
| Redis connection from the backend (Spring Data Redis) | Phase 4 | Cache only; the app must work without Redis (NFR-12) |
| Testcontainers Redis | Phase 4 | For cache integration tests |
| Backend image (multi-stage build, JRE 21, non-root user) | Phase 5 | Spring Boot layered jar |
| Frontend static files behind Nginx or Caddy, proxying `/api` on the same origin | Phase 5 | ADR-024 |
| Production compose / hosting stack, backups, monitoring | Phase 5 | Hosting choice pending |
