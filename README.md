# BakeFlow

Multi-branch bakery management and online ordering platform: batch-level inventory with FEFO, production, POS billing with GST, expiry and wastage management, and a customer ordering website.

[![CI](https://github.com/hari-srec/PersoanlProject/actions/workflows/ci.yml/badge.svg)](https://github.com/hari-srec/PersoanlProject/actions/workflows/ci.yml)

> **Status:** Phase 2 (project setup) and module 3.1 (staff authentication and authorization) are complete. Business modules start with 3.2. Progress: [implementation-status.md](documentation/09-phase-tracking/implementation-status.md).

## Repository layout

| Path | Contents |
|------|----------|
| `documentation/` | Requirements, decisions, conventions – start at [documentation/README.md](documentation/README.md) |
| `backend/` | Spring Boot 4.1 application (Java 21, Maven Wrapper) |
| `frontend/` | React 19 + TypeScript single-page application (Vite) |
| `docker-compose.yml` | Local MySQL 8.4 (host port 3307) and Redis 8 (host port 6380) |
| `.github/` | CI workflow and Dependabot configuration |
| `CLAUDE.md` | Working rules for AI assistants and contributors |

## Prerequisites

| Tool | Version | Check |
|------|---------|-------|
| JDK (Eclipse Temurin) | 21 | `java -version` |
| Node.js | 26 (from `.nvmrc`) | `node -v` |
| Docker with Compose v2 (Docker Desktop, Colima or OrbStack) | recent | `docker compose version` |

Maven is **not** needed; the repository includes the Maven Wrapper (`./mvnw`). Full macOS setup, including Colima and Testcontainers settings: [development-environment.md](documentation/01-technology-stack/development-environment.md).

## Run from a fresh clone

```bash
git clone https://github.com/hari-srec/PersoanlProject.git bakeflow
cd bakeflow

# 1. Local services (MySQL 3307, Redis 6380)
cp .env.example .env
docker compose up -d
docker compose ps                       # wait until both show "healthy"

# 2. Backend on http://localhost:8080 (Flyway creates the schema on first start)
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# 3. Frontend on http://localhost:5173 (in a second terminal)
cd frontend
nvm use                                 # or: fnm use – reads .nvmrc (Node 26)
npm ci
npm run dev
```

Open <http://localhost:5173>. The **System status** page (`/status`) works without signing in.

### First login (development)

On its first start the `dev` profile creates one platform administrator, because no staff account exists yet:

| Username | Password | Notes |
|----------|----------|-------|
| `admin` | `warm bread at dawn` | Development only. You must choose a new password at first login (12–64 characters; a few unrelated words work well) |

The `dev` profile also seeds sample data once (ADR-052): the organization **Chennai Delights Bakery** with the branches **Anna Nagar (ANN)**, **T. Nagar (TNG)** and **Velachery (VEL)**, and these staff users (no forced password change):

| Username | Password | Role | Branches |
|----------|----------|------|----------|
| `org.admin` | `warm bread at dawn` | Organization admin | all (no assignment needed) |
| `tng.manager` | `warm bread at dawn` | Branch manager | TNG |
| `tng.staff` | `warm bread at dawn` | Branch staff | TNG |
| `ann.staff` | `warm bread at dawn` | Branch staff | ANN |

Override the password with `BAKEFLOW_DEV_STAFF_PASSWORD`. To re-seed, reset the database (see "Stopping and resetting").

The dev profile also seeds a **sample catalog** (module 3.3): cakes, pastries, breads, cookies, puffs/savouries and beverages with sizes, prices, standard costs and branch availability. **Its HSN codes (`9901`, `9902`) and GST rates (5 %) are placeholders for development only** – not real codes or rates. Product images are stored under `backend/data/files` (ignored by git; override with `BAKEFLOW_STORAGE_LOCAL_ROOT`).

Sign in at <http://localhost:5173/login>. Refreshing the page keeps you signed in (refresh cookie); **Sign out** in the header ends the session in all tabs.

Outside the `dev` profile there are **no defaults**: set `BAKEFLOW_AUTH_JWT_SECRET` (`openssl rand -base64 48`), `BAKEFLOW_AUTH_ALLOWED_ORIGINS`, and for the very first start `BAKEFLOW_BOOTSTRAP_ADMIN_USERNAME` / `BAKEFLOW_BOOTSTRAP_ADMIN_PASSWORD`, or the backend refuses to start (see `.env.example`).

| URL | What it is |
|-----|------------|
| <http://localhost:5173> | React app (status page) |
| <http://localhost:8080/api/v1/system/info> | Backend system information (JSON) |
| <http://localhost:8080/actuator/health> | Health check (`"status":"UP"`, plus liveness/readiness groups) |
| <http://localhost:8080/swagger-ui.html> | Swagger UI (OpenAPI). Use **Authorize** with an access token from the login response |

## Tests and checks

```bash
# Backend: unit tests, integration tests (Testcontainers – Docker must be running),
# Spring Modulith and ArchUnit checks, Spotless formatting check, JaCoCo coverage gates
# (unit + integration merged: ≥ 80 % lines, ≥ 70 % branches, application packages ≥ 85 % lines; ADR-054).
# Always with clean (see CLAUDE.md). Merged report: backend/target/site/jacoco-merged/index.html
cd backend && ./mvnw -B clean verify
./mvnw spotless:apply                   # fix formatting

# Frontend
cd frontend && npm run lint && npm run format:check && npm test && npm run build
npm run format                          # fix formatting
```

GitHub Actions runs the same commands on every push and pull request.

## Stopping and resetting

```bash
docker compose stop                     # stop services, keep data
docker compose down -v                  # remove containers AND local data (fresh database next time)
```

## Troubleshooting (short list)

| Problem | Fix |
|---------|-----|
| Image pull fails with `lookup … [::1]:53: connection refused` (Colima) | `colima restart` |
| Port 3307 or 6380 already in use | Change `MYSQL_HOST_PORT` / `REDIS_HOST_PORT` in `.env` (and `DB_URL` for the backend) |
| Testcontainers: "Could not find a valid Docker environment" | Docker is not running, or Colima needs the Testcontainers settings in [development-environment.md §2.7](documentation/01-technology-stack/development-environment.md#27-docker-colima) |
| `npm ci` fails with `EBADENGINE` | Wrong Node version: run `nvm use` (Node 26 is required) |
| `curl` login/refresh/logout returns `403 AUTH_ORIGIN_REJECTED` | Add `-H 'Origin: http://localhost:5173'` (browsers send it automatically) |
| Integration tests fail with a missing MapStruct bean or `Unresolved compilation problem` | VS Code wrote into `backend/target/`; keep `java.autobuild.enabled` off and rerun `./mvnw -B clean verify` |

More: [development-environment.md §7](documentation/01-technology-stack/development-environment.md#7-common-problems-and-fixes).
