# BakeFlow

Multi-branch bakery management and online ordering platform: batch-level inventory with FEFO, production, POS billing with GST, expiry and wastage management, and a customer ordering website.

> **Status:** Phase 2 (project setup) in progress. Full "run from a fresh clone" instructions are added at the end of Phase 2.

## Repository layout

| Path | Contents |
|------|----------|
| `documentation/` | Requirements, decisions, conventions – start at [documentation/README.md](documentation/README.md) |
| `backend/` | Spring Boot 4 application (Java 21) – added in Phase 2 |
| `frontend/` | React + TypeScript single-page application – added in Phase 2 |
| `docker-compose.yml` | Local MySQL 8.4 (port 3307) and Redis 8 (port 6380) |
| `CLAUDE.md` | Working rules for AI assistants and contributors |

## Quick start (local services)

```bash
cp .env.example .env
docker compose up -d
docker compose ps        # both services should show "healthy"
```
