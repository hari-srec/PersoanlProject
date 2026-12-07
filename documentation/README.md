# BakeFlow Documentation

**BakeFlow** is a multi-branch bakery management and online ordering platform: batch-level inventory with FEFO, production, POS billing with GST, expiry and wastage management, and a customer ordering website.

This folder is the **single source of truth** for the project. Code is written only after the documentation for a step has been reviewed.

## Table of Contents

1. [Purpose](#1-purpose)
2. [How to Navigate](#2-how-to-navigate)
3. [Official Roadmap Summary](#3-official-roadmap-summary)
4. [Folder Map](#4-folder-map)
5. [Document Index](#5-document-index)
6. [ID Conventions](#6-id-conventions)

---

## 1. Purpose

This documentation:

- explains **what** BakeFlow must do (requirements) and **why** (business rules and goals),
- records **how** it will be built (decisions, design, database, APIs),
- lets every piece of code and every test be traced back to a requirement, and
- serves as a learning resource for professional software architecture.

The original brief is [master-prompt.md](master-prompt.md). It is **read-only input**. Its Phase 0–12 numbering is superseded by the roadmap below.

## 2. How to Navigate

| If you want to… | Start here |
|-----------------|-----------|
| Understand the product in 5 minutes | [project-vision.md](00-project-overview/project-vision.md) |
| See the rules that must never be broken | [business-requirements.md](00-project-overview/business-requirements.md) |
| Find what a feature must do | [functional-requirements.md](00-project-overview/functional-requirements.md) |
| See quality targets (speed, security…) | [non-functional-requirements.md](00-project-overview/non-functional-requirements.md) |
| Know who can do what | [user-roles-and-personas.md](00-project-overview/user-roles-and-personas.md) |
| See what is built when | [feature-roadmap.md](00-project-overview/feature-roadmap.md) |
| Check assumptions and decisions waiting for the owner | [scope-and-assumptions.md](00-project-overview/scope-and-assumptions.md) |
| See which technologies are used and why | [technology-stack.md](01-technology-stack/technology-stack.md), [technology-justification.md](01-technology-stack/technology-justification.md) |
| Set up your Mac for development | [development-environment.md](01-technology-stack/development-environment.md) |
| Follow naming and structure rules | [coding-conventions.md](01-technology-stack/coding-conventions.md) |
| Understand key technical decisions | [design-decisions.md](02-system-design/design-decisions.md) |
| Run the project from a fresh clone | [Root README](../README.md) |
| Understand the error format of every API | [error-response-format.md](04-api-documentation/error-response-format.md) |
| Record an audit entry from a module | [audit-framework.md](02-system-design/audit-framework.md) |
| Look up a table or column | [data-dictionary.md](03-database-design/data-dictionary.md) |
| Understand local containers and CI | [docker-architecture.md](08-deployment/docker-architecture.md), [ci-pipeline.md](08-deployment/ci-pipeline.md) |
| Check current progress | [implementation-status.md](09-phase-tracking/implementation-status.md) |
| See known shortcuts and their payback plan | [technical-debt.md](09-phase-tracking/technical-debt.md) |

**Suggested reading order for newcomers:** vision → business requirements → roles → functional requirements → roadmap → technology stack → coding conventions → design decisions.

## 3. Official Roadmap Summary

| Phase | Content |
|-------|---------|
| **1 – Documentation** | 1.1 Overview, requirements & key decisions · 1.2 Technology stack · ~~1.3–1.8~~ merged into per-module design steps (see note below) |
| **2 – Tech stack & project setup** | Skeleton, Docker, Flyway, CI, audit framework |
| **3 – Module implementation** | 3.1 Auth · 3.2 Organization, branches & employees · 3.3 Catalog & pricing · 3.4 Batches & ledger · 3.5 FEFO & concurrency · 3.6 Adjustments, expiry job & alerts · 3.7 Production · 3.8 POS & billing · 3.9 Customer accounts & browsing · 3.10 Cart, checkout, reservation & payment · 3.11 Orders & tracking · 3.12 Discounts & near-expiry offers · 3.13 Wastage · 3.14 Inter-branch transfer · 3.15 Notifications & audit trail · 3.16 Analytics & reports · 3.17 Forecasting · 3.18 Loyalty & reviews |
| **4 – Advanced engineering** | Redis caching, async events, performance |
| **5 – Hardening & deployment** | Security hardening, load tests, backups, production deployment |

**Change of plan (06-Dec-2026):** the separate documentation steps 1.3–1.8 are replaced by **just-in-time design**. Every Phase 3 module begins with a **DESIGN step** that adds the module's tables to `03-database-design/data-dictionary.md`, its endpoints to `04-api-documentation/` and its workflows to `05-business-workflows/`. The owner reviews the design before any code is written. Cross-cutting documents (system design, security, testing, deployment) grow with each module. A full consistency review happens when MVP-A is complete.

Details, MVP scope and dependencies: [feature-roadmap.md](00-project-overview/feature-roadmap.md).

## 4. Folder Map

```
documentation/
├── README.md                  ← you are here
├── master-prompt.md           ← original brief (read-only)
├── 00-project-overview/       ← vision, requirements, roles, roadmap, scope   (step 1.1)
├── 01-technology-stack/       ← stack, justification, environment, conventions (step 1.2)
├── 02-system-design/          ← ADR log, audit framework; HLD/LLD & diagrams grow per module
├── 03-database-design/        ← data dictionary (Phase 2: audit_log); grows per module design step
├── 04-api-documentation/      ← error response format; REST API reference per module
├── 05-business-workflows/     ← business processes with sequence diagrams; grows per module
├── 06-security/               ← authentication, authorization, permission matrix; grows per module
├── 07-testing/                ← test strategy and scenarios                   (step 1.7)
├── 08-deployment/             ← local Docker, CI pipeline; production in Phase 5
└── 09-phase-tracking/         ← implementation status, technical debt         (step 1.1)
```

## 5. Document Index

### Created

| Document | Folder | Step |
|----------|--------|------|
| [Project vision](00-project-overview/project-vision.md) | 00-project-overview | 1.1 |
| [Business requirements](00-project-overview/business-requirements.md) | 00-project-overview | 1.1 |
| [Functional requirements](00-project-overview/functional-requirements.md) | 00-project-overview | 1.1 |
| [Non-functional requirements](00-project-overview/non-functional-requirements.md) | 00-project-overview | 1.1 |
| [User roles and personas](00-project-overview/user-roles-and-personas.md) | 00-project-overview | 1.1 |
| [Feature roadmap](00-project-overview/feature-roadmap.md) | 00-project-overview | 1.1 |
| [Scope, assumptions and open questions](00-project-overview/scope-and-assumptions.md) | 00-project-overview | 1.1 |
| [Technology stack](01-technology-stack/technology-stack.md) | 01-technology-stack | 1.2 |
| [Technology justification](01-technology-stack/technology-justification.md) | 01-technology-stack | 1.2 |
| [Development environment](01-technology-stack/development-environment.md) | 01-technology-stack | 1.2 |
| [Coding conventions](01-technology-stack/coding-conventions.md) | 01-technology-stack | 1.2 |
| [Design decisions (ADR log)](02-system-design/design-decisions.md) | 02-system-design | 1.1, 1.2, Phase 2 amendments |
| [Audit framework](02-system-design/audit-framework.md) | 02-system-design | Phase 2 |
| [Data dictionary](03-database-design/data-dictionary.md) | 03-database-design | Phase 2 (`audit_log`), then each module |
| [Error response format](04-api-documentation/error-response-format.md) | 04-api-documentation | Phase 2 |
| [Docker architecture](08-deployment/docker-architecture.md) | 08-deployment | Phase 2 |
| [CI pipeline](08-deployment/ci-pipeline.md) | 08-deployment | Phase 2 |
| [Authentication API (staff)](04-api-documentation/auth-api.md) | 04-api-documentation | 3.1 design |
| [Authentication workflows](05-business-workflows/authentication-workflows.md) | 05-business-workflows | 3.1 design |
| [Authentication and authorization](06-security/authentication-and-authorization.md) | 06-security | 3.1 design |
| [Permission matrix](06-security/permission-matrix.md) | 06-security | 3.1 design, grows per module |
| [3.1 implementation plan](09-phase-tracking/plans/3.1-auth-implementation-plan.md) | 09-phase-tracking | 3.1 design |
| [Organization API](04-api-documentation/organization-api.md), [Branch API](04-api-documentation/branch-api.md), [Staff API](04-api-documentation/staff-api.md) | 04-api-documentation | 3.2 design |
| [Organization workflows](05-business-workflows/organization-workflows.md) | 05-business-workflows | 3.2 design |
| [Branch access control](06-security/branch-access-control.md) | 06-security | 3.2 design |
| [3.2 implementation plan](09-phase-tracking/plans/3.2-organization-implementation-plan.md) | 09-phase-tracking | 3.2 design |
| [Implementation status](09-phase-tracking/implementation-status.md) | 09-phase-tracking | 1.1 |
| [Technical debt register](09-phase-tracking/technical-debt.md) | 09-phase-tracking | 1.1 |

### Planned

Document names below are indicative. They are confirmed when each step starts.

| Planned content | Folder | Status |
|-----------------|--------|--------|
| ER diagram, database schema, indexing, normalisation, sample data & queries | 03-database-design | Planned – grows with each module's design step |
| Business workflows (16 processes with sequence diagrams) | 05-business-workflows | Planned – grows with each module's design step |
| API documentation per module (the shared error format already exists) | 04-api-documentation | Planned – grows with each module's design step |
| High-level design, low-level design and the 9 required diagrams | 02-system-design | Planned – grows with each module |
| Security documentation for later modules (branch isolation in 3.2, payments in 3.10) | 06-security | Planned – grows with each module |
| Testing strategy and scenarios | 07-testing | Planned – grows with each module |
| Production deployment documentation (images, hosting, backups, monitoring) | 08-deployment | Planned – Phase 5 |
| Documentation consistency review | 09-phase-tracking | Planned – when MVP-A is complete |

## 6. ID Conventions

All IDs are permanent and never reused, so later documents can trace back to them.

| Prefix | Meaning | Defined in |
|--------|---------|-----------|
| `BG-xx` | Business goal | business-requirements.md |
| `BR-xx` | Business rule | business-requirements.md |
| `FR-CUS-xx` / `FR-BR-xx` / `FR-ADM-xx` | Functional requirement (customer / branch / central admin) | functional-requirements.md |
| `NFR-xx` | Non-functional requirement | non-functional-requirements.md |
| `AS-xx` | Assumption | scope-and-assumptions.md |
| `OQ-xx` | Open question for the owner | scope-and-assumptions.md |
| `OS-xx` | Out-of-scope item | scope-and-assumptions.md |
| `L-xx` | Known limitation | scope-and-assumptions.md |
| `SG-xx` | Architect suggestion (not in the original brief) | scope-and-assumptions.md |
| `ADR-xxx` | Architecture decision record | design-decisions.md |
| `TD-xx` | Technical debt item | technical-debt.md |

Note: the folders for later steps are created but kept empty until their step. Git does not track empty folders, so they will appear in the repository once they contain documents.
