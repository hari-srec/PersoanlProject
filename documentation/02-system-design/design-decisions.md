# BakeFlow – Architecture Decision Records (ADR Log)

> **Steps:** 1.1 (ADR-001 – 015, Accepted) · 1.2 (ADR-016 – 034, Accepted 06-Dec-2026 with the Phase 2 plan) · **Source:** Phase 1.1 prompt, [master-prompt.md](../master-prompt.md) Appendix C

## Table of Contents

1. [What Is an ADR?](#what-is-an-adr)
2. [Decision Index](#decision-index)
3. [ADR-001 – Modular monolith architecture](#adr-001--modular-monolith-architecture)
4. [ADR-002 – Batch-level inventory with FEFO allocation](#adr-002--batch-level-inventory-with-fefo-allocation)
5. [ADR-003 – Flyway for all schema changes; Hibernate ddl-auto=validate](#adr-003--flyway-for-all-schema-changes-hibernate-ddl-autovalidate)
6. [ADR-004 – DECIMAL(12,2) / BigDecimal for all money values](#adr-004--decimal122--bigdecimal-for-all-money-values)
7. [ADR-005 – Store timestamps in UTC; display in Asia/Kolkata](#adr-005--store-timestamps-in-utc-display-in-asiakolkata)
8. [ADR-006 – GST support on products and invoices](#adr-006--gst-support-on-products-and-invoices)
9. [ADR-007 – Razorpay as payment gateway](#adr-007--razorpay-as-payment-gateway)
10. [ADR-008 – Pessimistic locking for stock allocation plus optimistic locking on batches](#adr-008--pessimistic-locking-for-stock-allocation-plus-optimistic-locking-on-batches)
11. [ADR-009 – Separate staff-user and customer account tables](#adr-009--separate-staff-user-and-customer-account-tables)
12. [ADR-010 – Gap-free invoice numbering per branch per financial year](#adr-010--gap-free-invoice-numbering-per-branch-per-financial-year)
13. [ADR-011 – Idempotency-Key header for billing and payment APIs](#adr-011--idempotency-key-header-for-billing-and-payment-apis)
14. [ADR-012 – Cart is not a reservation; time-limited reservation at checkout](#adr-012--cart-is-not-a-reservation-time-limited-reservation-at-checkout)
15. [ADR-013 – Expiry validated at allocation time, not only by scheduled jobs](#adr-013--expiry-validated-at-allocation-time-not-only-by-scheduled-jobs)
16. [ADR-014 – Discounts stored separately; original price never modified](#adr-014--discounts-stored-separately-original-price-never-modified)
17. [ADR-015 – Append-only stock movement ledger for every quantity change](#adr-015--append-only-stock-movement-ledger-for-every-quantity-change)
17. [ADR-016 – Spring Boot 4.1.x on Java 21 LTS](#adr-016--spring-boot-41x-on-java-21-lts)
18. [ADR-017 – Dependency version policy](#adr-017--dependency-version-policy)
19. [ADR-018 – Maven with the Maven Wrapper](#adr-018--maven-with-the-maven-wrapper)
20. [ADR-019 – MySQL 8.4 LTS](#adr-019--mysql-84-lts)
21. [ADR-020 – Package-by-module structure enforced by Spring Modulith and ArchUnit](#adr-020--package-by-module-structure-enforced-by-spring-modulith-and-archunit)
22. [ADR-021 – No Lombok; Java records for DTOs](#adr-021--no-lombok-java-records-for-dtos)
23. [ADR-022 – MapStruct for DTO mapping](#adr-022--mapstruct-for-dto-mapping)
24. [ADR-023 – JWT with Spring Security Resource Server (Nimbus), not JJWT](#adr-023--jwt-with-spring-security-resource-server-nimbus-not-jjwt)
25. [ADR-024 – Token storage in the browser and same-origin deployment](#adr-024--token-storage-in-the-browser-and-same-origin-deployment)
26. [ADR-025 – ShedLock for scheduled jobs](#adr-025--shedlock-for-scheduled-jobs)
27. [ADR-026 – Single React SPA built with Vite, not Next.js](#adr-026--single-react-spa-built-with-vite-not-nextjs)
28. [ADR-027 – Frontend data layer: TanStack Query, Axios, React Hook Form, Zod; no Redux](#adr-027--frontend-data-layer-tanstack-query-axios-react-hook-form-zod-no-redux)
29. [ADR-028 – REST API conventions](#adr-028--rest-api-conventions)
30. [ADR-029 – Database naming conventions and Flyway versioning](#adr-029--database-naming-conventions-and-flyway-versioning)
31. [ADR-030 – Redis for caching only, introduced in Phase 4](#adr-030--redis-for-caching-only-introduced-in-phase-4)
32. [ADR-031 – File storage behind an interface; local disk first](#adr-031--file-storage-behind-an-interface-local-disk-first)
33. [ADR-032 – Invoice printing: browser print first, server PDF later](#adr-032--invoice-printing-browser-print-first-server-pdf-later)
34. [ADR-033 – Email via Spring Mail; Mailpit in development](#adr-033--email-via-spring-mail-mailpit-in-development)
35. [ADR-034 – Razorpay integration through the official Java SDK behind PaymentGateway](#adr-034--razorpay-integration-through-the-official-java-sdk-behind-paymentgateway)
36. [ADR-035 – Staff accounts are owned by the auth module](#adr-035--staff-accounts-are-owned-by-the-auth-module)
37. [ADR-036 – Roles and permissions: reference tables, one role per staff user, permissions resolved on the server](#adr-036--roles-and-permissions-reference-tables-one-role-per-staff-user-permissions-resolved-on-the-server)
38. [ADR-037 – Refresh tokens: opaque, hashed, rotated, grouped in sessions with reuse detection](#adr-037--refresh-tokens-opaque-hashed-rotated-grouped-in-sessions-with-reuse-detection)
39. [ADR-038 – CSRF: no CSRF tokens; SameSite=Strict cookie plus Origin allow-list on cookie endpoints](#adr-038--csrf-no-csrf-tokens-samesitestrict-cookie-plus-origin-allow-list-on-cookie-endpoints)
40. [ADR-039 – Password hashing and policy](#adr-039--password-hashing-and-policy)
41. [ADR-040 – Account lockout after repeated failed logins](#adr-040--account-lockout-after-repeated-failed-logins)
42. [ADR-041 – First SUPER_ADMIN bootstrapped from environment variables](#adr-041--first-super_admin-bootstrapped-from-environment-variables)
43. [ADR-042 – Endpoint authorization with @RequiresPermission, deny by default](#adr-042--endpoint-authorization-with-requirespermission-deny-by-default)
44. [ADR-043 – Audit records the actor's role; explicit actor for authentication events](#adr-043--audit-records-the-actors-role-explicit-actor-for-authentication-events)
45. [ADR-044 – Organization settings as typed columns in one row per organization](#adr-044--organization-settings-as-typed-columns-in-one-row-per-organization)
46. [ADR-045 – Branch codes: three capital letters, unique per organization forever, immutable](#adr-045--branch-codes-three-capital-letters-unique-per-organization-forever-immutable)
47. [ADR-046 – Branch opening hours as a weekly schedule in IST](#adr-046--branch-opening-hours-as-a-weekly-schedule-in-ist)
48. [ADR-047 – Who may manage whom (staff management authority)](#adr-047--who-may-manage-whom-staff-management-authority)
49. [ADR-048 – Branch access control: one service, one annotation, 404 outside the organization and 403 inside](#adr-048--branch-access-control-one-service-one-annotation-404-outside-the-organization-and-403-inside)
50. [ADR-049 – Organization isolation in data access](#adr-049--organization-isolation-in-data-access)
51. [ADR-050 – Staff management lives in the organization module; auth publishes StaffAccountApi and two small SPIs](#adr-050--staff-management-lives-in-the-organization-module-auth-publishes-staffaccountapi-and-two-small-spis)
52. [ADR-051 – Server-generated temporary passwords for new staff and admin resets](#adr-051--server-generated-temporary-passwords-for-new-staff-and-admin-resets)
53. [ADR-052 – Development data from a dev-only Java seeder](#adr-052--development-data-from-a-dev-only-java-seeder)
54. [ADR-053 – `audit_log` stays without foreign keys](#adr-053--audit_log-stays-without-foreign-keys)
55. [ADR-054 – Coverage thresholds enforced in the build](#adr-054--coverage-thresholds-enforced-in-the-build)
56. [ADR-055 – Catalog model: products, variants, HSN codes, allergens](#adr-055--catalog-model-products-variants-hsn-codes-allergens)
57. [ADR-056 – Effective-dated prices, costs and GST rates: contiguous append-only timelines](#adr-056--effective-dated-prices-costs-and-gst-rates-contiguous-append-only-timelines)
58. [ADR-057 – Standard costs are confidential and served by separate endpoints only](#adr-057--standard-costs-are-confidential-and-served-by-separate-endpoints-only)
59. [ADR-058 – A variant is offered at a branch only while it is sellable](#adr-058--a-variant-is-offered-at-a-branch-only-while-it-is-sellable)
60. [ADR-059 – Product images: JPEG/PNG only, re-encoded, random keys, public read by key](#adr-059--product-images-jpegpng-only-re-encoded-random-keys-public-read-by-key)
61. [ADR-060 – Catalog read API for other modules; organization status and directory APIs](#adr-060--catalog-read-api-for-other-modules-organization-status-and-directory-apis)
62. [ADR-061 – Schema ready for branch price overrides, not implemented](#adr-061--schema-ready-for-branch-price-overrides-not-implemented)
63. [ADR-062 – Inventory batch model: quantity identity, statuses, fixed dates, server batch numbers](#adr-062--inventory-batch-model-quantity-identity-statuses-fixed-dates-server-batch-numbers)
64. [ADR-063 – Stock movement ledger: one row per batch change with all deltas](#adr-063--stock-movement-ledger-one-row-per-batch-change-with-all-deltas)
65. [ADR-064 – Batch lock order by primary key, and deadlock retry at the outermost boundary](#adr-064--batch-lock-order-by-primary-key-and-deadlock-retry-at-the-outermost-boundary)
66. [ADR-065 – InventoryApi: allocation, idempotency per reference, reservations](#adr-065--inventoryapi-allocation-idempotency-per-reference-reservations)
67. [ADR-066 – Stock adjustments: reasons, approval thresholds, confidential value](#adr-066--stock-adjustments-reasons-approval-thresholds-confidential-value)
68. [ADR-067 – Expiry handling: status job, write-off records, batch block](#adr-067--expiry-handling-status-job-write-off-records-batch-block)
69. [ADR-068 – Inventory alerts computed on read](#adr-068--inventory-alerts-computed-on-read)
70. [ADR-069 – Scheduled jobs and housekeeping](#adr-069--scheduled-jobs-and-housekeeping)
56. [How to Add a New ADR](#how-to-add-a-new-adr)

---

## What Is an ADR?

An **Architecture Decision Record** captures one important technical decision: the problem (context), what was decided, the alternatives considered and the consequences, good and bad. ADRs are never deleted. If a decision changes, a new ADR **supersedes** the old one, so the history of reasoning is kept.

**Status values:** `Proposed` (under discussion) · `Accepted` (in force) · `Superseded by ADR-xxx` · `Deprecated`.

Where the architect has a concern about an accepted decision, it is written under **Consequences → Concerns** and raised as an open question in [scope-and-assumptions.md](../00-project-overview/scope-and-assumptions.md#5-open-questions-oq-xx).

---

## Decision Index

| ID | Title | Status | Related requirements | Concern raised |
|----|-------|--------|----------------------|----------------|
| ADR-001 | Modular monolith architecture | Accepted | NFR-42, NFR-35 | – |
| ADR-002 | Batch-level inventory with FEFO allocation | Accepted | BR-03, BR-04 | OQ-15, OQ-17 (resolved) |
| ADR-003 | Flyway for all schema changes; ddl-auto=validate | Accepted | NFR-25 | – |
| ADR-004 | DECIMAL(12,2) / BigDecimal for money | Accepted | NFR-23 | – |
| ADR-005 | UTC storage, Asia/Kolkata display | Accepted | NFR-48 | – |
| ADR-006 | GST support (HSN, effective-dated rates, CGST/SGST/IGST) | Accepted (amended 1.1 review) | FR-BR-24, FR-ADM-06 | OQ-01, OQ-16 (resolved) |
| ADR-007 | Razorpay payment gateway (test mode in dev) | Accepted | FR-CUS-14, NFR-18 | – |
| ADR-008 | Pessimistic locking + @Version on batches | Accepted | BR-09, BR-12, BR-13, NFR-26–28 | OQ-22 (resolved: keep both) |
| ADR-009 | Separate staff-user and customer tables | Accepted | BR-14 | – |
| ADR-010 | Gap-free invoice numbering per branch per FY | Accepted (amended 1.1 review) | NFR-24 | OQ-02 (resolved: `ANN/2627/000123`) |
| ADR-011 | Idempotency-Key for billing and payment APIs | Accepted (amended Phase 2) | NFR-11 | – |
| ADR-012 | Cart ≠ reservation; time-limited reservation at checkout | Accepted | BR-09, BR-10 | – |
| ADR-013 | Expiry validated at allocation time | Accepted | BR-05 | – |
| ADR-014 | Discounts stored separately | Accepted | BR-07 | – |
| ADR-015 | Append-only stock movement ledger | Accepted | BR-08, NFR-22 | – |
| ADR-016 | Spring Boot 4.1.x on Java 21 LTS | Accepted (amended Phase 2) | NFR-16, NFR-44 | OQ-24, OQ-25 (resolved: Java 21, Boot 4.1) |
| ADR-017 | Dependency version policy | Accepted (amended Phase 2) | NFR-16, NFR-44 | – |
| ADR-018 | Maven with the Maven Wrapper | Accepted | NFR-44 | – |
| ADR-019 | MySQL 8.4 LTS | Accepted | NFR-09, NFR-21 | – |
| ADR-020 | Package-by-module structure enforced by Spring Modulith and ArchUnit | Accepted (amended Phase 2) | NFR-42 | – |
| ADR-021 | No Lombok; Java records for DTOs | Accepted | NFR-41 | – |
| ADR-022 | MapStruct for DTO mapping | Accepted (amended Phase 2) | NFR-38 | – |
| ADR-023 | JWT with Spring Security Resource Server (Nimbus), not JJWT | Accepted | NFR-14, BR-14 | – |
| ADR-024 | Token storage in the browser and same-origin deployment | Accepted | NFR-14, NFR-17 | – |
| ADR-025 | ShedLock for scheduled jobs | Accepted (amended Phase 2) | NFR-07, NFR-35 | – |
| ADR-026 | Single React SPA built with Vite, not Next.js | Accepted | NFR-03, NFR-37 | – |
| ADR-027 | Frontend data layer: TanStack Query, Axios, React Hook Form, Zod; no Redux | Accepted | NFR-36, NFR-37 | – |
| ADR-028 | REST API conventions | Accepted (amended Phase 2) | NFR-38, NFR-43, NFR-11 | – |
| ADR-029 | Database naming conventions and Flyway versioning | Accepted | NFR-21, NFR-23, NFR-25 | – |
| ADR-030 | Redis for caching only, introduced in Phase 4 | Accepted | NFR-03, NFR-12 | – |
| ADR-031 | File storage behind an interface; local disk first | Accepted | AS-34 | – |
| ADR-032 | Invoice printing: browser print first, server PDF later | Accepted | NFR-40, FR-BR-24 | – |
| ADR-033 | Email via Spring Mail; Mailpit in development | Accepted (amended Phase 2) | AS-58, FR-CUS-03 | – |
| ADR-034 | Razorpay integration through the official Java SDK behind PaymentGateway | Accepted | FR-CUS-14, NFR-18 | – |
| ADR-035 | Staff accounts are owned by the auth module | Accepted (3.1 design) | NFR-13, NFR-34 | OQ-32 |
| ADR-036 | Roles and permissions: reference tables, one role per staff user, permissions resolved on the server | Accepted (3.1 design) | AS-22, BR-14, NFR-15 | OQ-28 |
| ADR-037 | Refresh tokens: opaque, hashed, rotated, grouped in sessions with reuse detection | Accepted (3.1 design) | NFR-14 | OQ-29, OQ-31 |
| ADR-038 | CSRF: no CSRF tokens; SameSite=Strict cookie plus Origin allow-list on cookie endpoints | Accepted (3.1 design) | NFR-14, NFR-16 | – |
| ADR-039 | Password hashing and policy | Accepted (3.1 design) | NFR-13 | OQ-30 |
| ADR-040 | Account lockout after repeated failed logins | Accepted (3.1 design) | NFR-19 | OQ-33 |
| ADR-041 | First SUPER_ADMIN bootstrapped from environment variables | Accepted (3.1 design) | NFR-13 | OQ-34 |
| ADR-042 | Endpoint authorization with @RequiresPermission, deny by default | Accepted (3.1 design) | NFR-15, BR-14 | – |
| ADR-043 | Audit records the actor's role; explicit actor for authentication events | Accepted (3.1 design) | NFR-29, BR-15 | – |
| ADR-044 | Organization settings as typed columns in one row per organization | Accepted (3.2 design) | FR-ADM-16 | see ADR |
| ADR-045 | Branch codes: three capital letters, unique per organization forever, immutable | Accepted (3.2 design) | ADR-010, NFR-24 | see ADR |
| ADR-046 | Branch opening hours as a weekly schedule in IST | Accepted (3.2 design) | AS-32, AS-11 | see ADR |
| ADR-047 | Who may manage whom (staff management authority) | Accepted (3.2 design) | FR-ADM-03, FR-BR-38 | see ADR |
| ADR-048 | Branch access control: one service, one annotation, 404 outside the organization and 403 inside | Accepted (3.2 design) | BR-14, NFR-15 | see ADR |
| ADR-049 | Organization isolation in data access | Accepted (3.2 design) | NFR-34, NFR-15 | see ADR |
| ADR-050 | Staff management lives in the organization module; auth publishes StaffAccountApi and two small SPIs | Accepted (3.2 design) | NFR-42 | see ADR |
| ADR-051 | Server-generated temporary passwords for new staff and admin resets | Accepted (3.2 design) | FR-BR-38 | see ADR |
| ADR-052 | Development data from a dev-only Java seeder | Accepted (3.2 design) | – | see ADR |
| ADR-053 | `audit_log` stays without foreign keys | Accepted (3.2 design) | NFR-29, NFR-31 | see ADR |
| ADR-054 | Coverage thresholds enforced in the build | Accepted (3.2 design) | NFR-41 | see ADR |
| ADR-055 | Catalog model: products, variants, HSN codes, allergens | Accepted (3.3 design) | FR-ADM-04, 05, 06 | see ADR |
| ADR-056 | Effective-dated prices, costs and GST rates: contiguous append-only timelines | Accepted (3.3 design) | ADR-006, ADR-014 | see ADR |
| ADR-057 | Standard costs are confidential and served by separate endpoints only | Accepted (3.3 design) | FR-ADM-08 | see ADR |
| ADR-058 | A variant is offered at a branch only while it is sellable | Accepted (3.3 design) | FR-BR-02 | see ADR |
| ADR-059 | Product images: JPEG/PNG only, re-encoded, random keys, public read by key | Accepted (3.3 design) | ADR-031, AS-34 | see ADR |
| ADR-060 | Catalog read API for other modules; organization status and directory APIs | Accepted (3.3 design) | NFR-42 | see ADR |
| ADR-061 | Schema ready for branch price overrides, not implemented | Accepted (3.3 design) | OQ-07 | see ADR |
| ADR-062 | Inventory batch model: quantity identity, statuses, fixed dates, server batch numbers | Accepted (3.4 design) | BR-01–03, BR-13, OQ-56, 57, 59, 60 | see ADR |
| ADR-063 | Stock movement ledger: one row per batch change with all deltas | Accepted (3.4 design) | BR-08, NFR-22, NFR-30 | see ADR |
| ADR-064 | Batch lock order by primary key, and deadlock retry at the outermost boundary | Accepted (3.5 design, owner revision) | BR-04, BR-05, BR-13, NFR-27, AS-27 | see ADR |
| ADR-065 | InventoryApi: allocation, idempotency per reference, reservations | Accepted (3.5 design) | BR-09, BR-10, ADR-011, OQ-58 | see ADR |
| ADR-066 | Stock adjustments: reasons, approval thresholds, confidential value | Accepted (3.6 design) | FR-BR-11, AS-54, OQ-61, 62, 66, 68 | see ADR |
| ADR-067 | Expiry handling: status job, write-off records, batch block | Accepted (3.6 design) | FR-BR-13, FR-BR-34, BR-05, OQ-64, 67 | see ADR |
| ADR-068 | Inventory alerts computed on read | Accepted (3.6 design) | FR-BR-12, FR-BR-14, OQ-63 | see ADR |
| ADR-069 | Scheduled jobs and housekeeping | Accepted (3.6 design) | NFR-07, NFR-35, TD-14, OQ-65 | see ADR |

---

## ADR-001 – Modular monolith architecture

- **Status:** Accepted
- **Context:** BakeFlow has about 18 business modules (inventory, billing, orders and so on) and is built by a **single developer**. Many operations cross modules in one transaction: a POS sale allocates stock (inventory), creates an invoice (billing) and records discounts (discount). Master-prompt Appendix C recommends starting with a modular monolith.
- **Decision:** Build **one deployable Spring Boot application** organized into clearly separated modules (for example `catalog`, `inventory`, `billing`, `order`). Each module owns its tables and exposes a public service interface. Other modules may not reach into its internal classes or repositories. One MySQL database is shared, with table ownership per module.
- **Alternatives considered:**
  - *Microservices:* independent scaling and deployment, but distributed transactions (sagas), network failures, service discovery and much more DevOps. Too costly for one developer and current volumes.
  - *Traditional layered monolith (no module boundaries):* simplest to start, but tends to become a "big ball of mud" where everything depends on everything.
- **Consequences:**
  - ✅ Simple ACID transactions across inventory, billing and orders.
  - ✅ One build, one deployment, easy local development.
  - ✅ Modules can be extracted into services later if needed.
  - ⚠️ Boundaries must be enforced by discipline and automated architecture tests (NFR-42), otherwise they erode.
  - ⚠️ The whole application scales as one unit; acceptable for NFR-32 volumes.

## ADR-002 – Batch-level inventory with FEFO allocation

- **Status:** Accepted
- **Context:** Bakery items expire within hours or days. Two batches of the same product can have different expiry times (Appendix A: A001 expires 25-Nov, A002 expires 26-Nov). Product-level stock cannot say which units to sell first, discount or discard.
- **Decision:** Stock is held **per batch** (branch + product/variant + batch number + manufacturing time + expiry time + quantities). Allocation for any sale or reservation selects sellable batches **ordered by earliest expiry time** (FEFO), with batch ID as a tie-breaker, splitting quantity across batches when needed. Product-level totals are calculated from batches.
- **Alternatives considered:**
  - *Product-level stock:* simple, but fails BR-03 and BR-04.
  - *FIFO (first in, first out):* uses manufacturing or receipt time. It is wrong when a later batch has a shorter shelf life (for example bought-in items).
  - *Manual batch selection by staff:* slow at the counter and error-prone.
- **Consequences:**
  - ✅ Exact knowledge of what expires when; enables discounts, alerts and wastage per batch.
  - ⚠️ One sale line may map to several batches, so sale and order lines need a line-to-batch allocation detail.
  - ⚠️ **Concern:** when one line draws from a discounted and a full-price batch, pricing must be split. **Resolved (OQ-15):** invoice lines are split per batch and price (AS-56).
  - ⚠️ **Concern:** the system's FEFO choice may differ from the item physically handed over (**L-02**). **Resolved (OQ-17):** system FEFO plus shelf practice in the MVP (AS-57).

## ADR-003 – Flyway for all schema changes; Hibernate ddl-auto=validate

- **Status:** Accepted
- **Context:** Letting Hibernate create or alter tables automatically (`ddl-auto=update`) can silently create wrong columns, never drops anything and is not repeatable across environments.
- **Decision:** Every schema change is a **versioned Flyway SQL migration** (`V1__init.sql`, `V2__…`) committed with the code. Hibernate runs with `spring.jpa.hibernate.ddl-auto=validate`, so startup **fails** if entities and schema disagree.
- **Alternatives considered:**
  - *Hibernate `update`/`create`:* fast for prototypes, unsafe for real data.
  - *Liquibase:* equally capable (XML/YAML/SQL changelogs, rollback support). Flyway's plain SQL is simpler to learn and review.
- **Consequences:**
  - ✅ Repeatable schema in every environment, reviewed like code, testable with Testcontainers.
  - ⚠️ Migrations already applied must never be edited; fixes go in a new migration.
  - ⚠️ Changes must be backward-compatible during deployment (for example add a column, deploy, then remove the old one later).

## ADR-004 – DECIMAL(12,2) / BigDecimal for all money values

- **Status:** Accepted
- **Context:** Floating-point numbers (`float`, `double`) cannot represent values like 0.10 exactly, which causes rounding errors in bills and tax.
- **Decision:** All money columns are `DECIMAL(12,2)` (up to ₹9,999,999,999.99), held in Java as `BigDecimal`. Rounding is explicit: `RoundingMode.HALF_UP` to 2 decimals, applied at **line level** for tax and discount, then summed. Percentages (GST rate, discount %) use `DECIMAL(5,2)`.
- **Alternatives considered:**
  - *`double`:* rejected because of rounding errors.
  - *Integer paise (`BIGINT`):* exact and fast, but every display and calculation must convert, and it is easy to get wrong. Razorpay uses paise, so conversion happens only at that boundary.
- **Consequences:**
  - ✅ Exact, auditable amounts that match printed invoices.
  - ⚠️ The rounding rules (line-level vs invoice-level) must be documented once (step 1.3 / 1.5) and used everywhere.
  - ⚠️ Conversion to and from paise is needed at the Razorpay boundary.

## ADR-005 – Store timestamps in UTC; display in Asia/Kolkata

- **Status:** Accepted
- **Context:** Expiry times, reservations and reports depend on correct time. Mixing server-local and user-local times causes off-by-5:30 bugs.
- **Decision:** All timestamps are **stored in UTC** and handled as `Instant` in Java. The JVM and JDBC connection are set to UTC. Times are **converted to Asia/Kolkata only for display** and for interpreting user input. "Business day", daily reports and financial year are computed on the **IST calendar** (AS-21).
- **Alternatives considered:**
  - *Store in IST:* simple while all users are in India, but breaks with servers in other regions, cloud defaults and any future expansion.
  - *Store with offset (`TIMESTAMP WITH TIME ZONE`):* MySQL has no such type.
- **Consequences:**
  - ✅ Unambiguous times, safe server placement.
  - ⚠️ Daily boundaries must be converted: the IST day 25-Nov runs from 24-Nov 18:30 UTC to 25-Nov 18:30 UTC. Reports and FY logic must use a shared helper.
  - ⚠️ MySQL `DATETIME` has no time zone, so the UTC convention must be enforced in configuration and tested. **Decided in step 1.2:** columns use `DATETIME(6)` holding UTC values ([coding-conventions.md](../01-technology-stack/coding-conventions.md#43-data-types)).

## ADR-006 – GST support on products and invoices

- **Status:** Accepted
- **Context:** Indian retail sales need GST invoices. Bakery items have different HSN codes and GST rates.
- **Decision:** Each product variant references an **HSN code**. GST rates are stored **per HSN code with effective dates** (`effective_from`, optional `effective_to`), so the rate applied to a sale is the one in force at the time of sale. **Rates are never hard-coded**; when the government changes a rate, the admin adds a new effective-dated rate. Each invoice line stores a **snapshot** of HSN, rate, taxable value and **CGST, SGST and IGST amounts**, so later rate changes never alter old invoices. The invoice stores totals per tax component and the organization's GSTIN. *(Amended in the step 1.1 review, OQ-01.)*
- **Alternatives considered:**
  - *Tax only at invoice level:* cannot handle mixed-rate bills.
  - *Look up current rates at reporting time:* wrong when rates change.
  - *No GST in the MVP:* invoices would not be legally usable.
- **Consequences:**
  - ✅ Legally structured invoices; correct tax reports per rate.
  - ✅ Rate changes need no code change or deployment; history stays correct.
  - ⚠️ All branches are in Tamil Nadu (AS-03, confirmed), so every sale is intra-state (CGST + SGST). IGST columns exist but stay zero in the MVP. Supporting IGST properly would need place-of-supply logic.
  - ⚠️ **Resolved (OQ-16):** regular GST registration, a single GSTIN in Tamil Nadu, an invoice series per branch (AS-04).
  - ⚠️ Rate lookup must use the IST business date of the sale (ADR-005), and overlapping effective periods for the same HSN code must be rejected.
  - ⚠️ BakeFlow stores rates configured by the admin; it does not decide tax law (AS-05).

## ADR-007 – Razorpay as payment gateway

- **Status:** Accepted
- **Context:** Online orders need Indian payment methods (UPI, cards, net banking) with good developer documentation and a free test mode.
- **Decision:** Use **Razorpay**, in **test mode** during development (AS-19). Flow: the server creates a Razorpay order; the customer pays in Razorpay Checkout; the server **verifies the payment signature**; a **webhook** reconciles payments where the browser never returned. Refunds use the Razorpay Refund API. All Razorpay calls sit behind a `PaymentGateway` interface.
- **Alternatives considered:** PayU, Cashfree, Stripe India, PhonePe PG. All are viable. Razorpay was chosen for wide adoption, clear documentation and easy test mode.
- **Consequences:**
  - ✅ Card and UPI data never touch BakeFlow servers (NFR-18).
  - ⚠️ The webhook endpoint must be public, signature-verified and idempotent.
  - ⚠️ Vendor dependency is limited by the `PaymentGateway` abstraction.
  - ⚠️ Razorpay calls are made **outside** stock-lock transactions (NFR-28).

## ADR-008 – Pessimistic locking for stock allocation plus optimistic locking on batches

- **Status:** Accepted
- **Context:** Two cashiers, or a cashier and an online checkout, may try to take the last unit of a batch at the same moment (Appendix C). Without control, both succeed and stock goes negative (BR-13).
- **Decision:**
  1. **Allocation** (POS, checkout reservation, transfer dispatch, wastage, adjustment) reads candidate batches with **`SELECT … FOR UPDATE`** inside a transaction. This locks those rows until commit, so a competing transaction waits and then sees the updated quantity.
  2. Batch entities also carry a **`@Version`** column (optimistic locking). Any update made without a row lock (for example blocking a batch or editing metadata) fails cleanly if someone else changed the row first.
  3. Rows are locked in a **consistent order** (by batch ID; detailed by [ADR-064](#adr-064--batch-lock-order-by-primary-key-and-deadlock-retry-at-the-outermost-boundary): primary key only, ascending ID, plus deadlock retry) to avoid deadlocks. Transactions are short. Deadlock or lock-timeout errors are retried up to 3 times (NFR-27, 28).
  4. Database **CHECK constraints** (quantities ≥ 0) are the final safety net.
- **Alternatives considered:**
  - *Optimistic locking only:* fine with low contention, but at busy counters the same popular batch is hit often, causing many retries.
  - *Atomic conditional update* (`UPDATE … SET qty = qty - n WHERE qty >= n`): very efficient for one row, but FEFO across several batches needs to read and decide first.
  - *Application-level or distributed locks (Redis):* extra infrastructure, and the database is already the source of truth.
- **Consequences:**
  - ✅ No overselling, proven by a concurrency test (NFR-26).
  - ⚠️ Lock waits under high contention. Mitigated by short transactions and no external calls while locked.
  - ⚠️ **Concern (minor):** two locking mechanisms on the same row can confuse developers. Rule of thumb: pessimistic for quantity changes, `@Version` for everything else. A pessimistic update also increments the version. **Resolved (OQ-22):** keep both mechanisms.

## ADR-009 – Separate staff-user and customer account tables

- **Status:** Accepted
- **Context:** Staff and customers differ greatly. Staff have roles, branch assignments and an organization. Customers have addresses, carts, orders and loyalty. Their login rules, numbers and privacy needs also differ.
- **Decision:** Two tables, `staff_user` and `customer` (names finalised in 1.3), with separate authentication endpoints. The JWT carries a **principal type** (`STAFF` or `CUSTOMER`). Staff endpoints reject customer tokens and the other way round.
- **Alternatives considered:**
  - *One `user` table with a type column:* less duplication, but many nullable columns and a higher risk of a customer getting staff permissions through a bug.
  - *External identity provider (Keycloak, Auth0):* powerful but heavy for this project's learning goals and scale.
- **Consequences:**
  - ✅ Strong separation; a mistake in customer code cannot grant staff access.
  - ⚠️ A person who is both an employee and a customer has two accounts (acceptable).
  - ⚠️ Some authentication code (password hashing, token issuing) is shared through common components.

## ADR-010 – Gap-free invoice numbering per branch per financial year

- **Status:** Accepted
- **Context:** GST rules require invoice numbers that are consecutive and unique per financial year (series allowed). Auto-increment IDs leave gaps after a rollback and are shared across branches.
- **Decision:** Keep a **sequence row per (branch, document type, financial year)**. When an invoice is issued, the row is locked (`SELECT … FOR UPDATE`), incremented and used **in the same transaction** as the invoice insert. A rollback therefore rolls back the number too, leaving no gap. Invoices are never deleted; corrections are made with credit notes, which have their **own separate gap-free series** (AS-37, SG-08 accepted).
- **Format (amended in the step 1.1 review, OQ-02):**

  | Document | Pattern | Example | Length |
  |----------|---------|---------|-------:|
  | Tax invoice | `{BRANCH}/{FY}/{6-digit counter}` | `ANN/2627/000123` | 15 |
  | Credit note | `{BRANCH}C/{FY}/{5-digit counter}` | `ANNC/2627/00012` | 15 |

  `{BRANCH}` is the 3-letter branch code; `{FY}` is the financial year as `2627` for 2026-27. **Reason:** GST rules (Rule 46 of the CGST Rules) limit an invoice serial number to **16 characters** (letters, digits, `-` and `/`). The earlier example `ANN/2026-27/000123` was 18 characters and would not have been compliant. The 6-digit counter allows 999,999 invoices per branch per year (about 2,700 a day), far above expected volume. The counter resets on 1 April (IST).
- **Alternatives considered:**
  - *Database auto-increment:* gaps on rollback, global not per branch.
  - *Generate numbers in memory:* breaks with several instances or restarts.
  - *Assign numbers in a nightly batch:* customers need a numbered invoice immediately.
- **Consequences:**
  - ✅ Legally compliant continuous series per branch.
  - ⚠️ The sequence row is a contention point per branch. Billing at one branch is serialised briefly; fine at about 2,000 bills/day.
  - ✅ **Resolved (OQ-02):** the format stays within the 16-character limit.
  - ⚠️ Branch codes must be exactly 3 letters and unique per organization, so the format never exceeds 16 characters.

## ADR-011 – Idempotency-Key header for billing and payment APIs

- **Status:** Accepted
- **Context:** Networks fail. A cashier might click "Pay" twice, or the browser might retry after a timeout. Without protection this creates duplicate invoices, double stock deduction or double refunds.
- **Decision:** Endpoints that create invoices, payments, refunds, checkout reservations and order placements require an **`Idempotency-Key`** header (a client-generated UUID). The server stores key + user + endpoint + request hash + response. A repeat with the same key returns the **stored response** without running the operation again. The same key with a different request body returns `422`. Keys expire after **24 hours**.
- **Alternatives considered:**
  - *Rely on UI button disabling:* does not cover network retries.
  - *Natural unique constraints only:* not every operation has a natural key.
- **Consequences:**
  - ✅ Safe retries (NFR-11).
  - ⚠️ Needs a key store table (and possibly Redis later) plus a clean-up job.
  - ⚠️ Concurrent requests with the same key must be handled (the second one waits or gets `409`).
- **Amendment (07-Dec-2026, Phase 2 plan C5):** the idempotency key store (table, filter and clean-up job) was **not** built in Phase 2. It is built in **module 3.8**, the first module with an endpoint that needs it (POS bills), so its design is reviewed together with real use. The frontend rule (one key per user action, reused on retries) is unchanged.

## ADR-012 – Cart is not a reservation; time-limited reservation at checkout

- **Status:** Accepted
- **Context:** If adding to cart reserved stock, abandoned carts would lock stock away from counter customers. If nothing is ever reserved, a customer could pay for stock that was just sold at the counter (Appendix C).
- **Decision:** Adding to cart **does not touch inventory**. Availability is re-checked when the cart is viewed. **At checkout**, the system reserves stock by FEFO (ADR-002, ADR-008) for a limited time (default **15 minutes**, AS-13). On successful payment, the reservation is **extended until the pickup deadline** (AS-38) and finally converted to a sale at handover (AS-14). On payment failure, timeout, cancellation or no-show, it is **released** (BR-10). A scheduled job releases expired reservations within 1 minute (NFR-07).
- **Alternatives considered:**
  - *Reserve on add-to-cart:* stock hoarding.
  - *No reservation, check at payment:* customers pay for unavailable items, causing refunds and complaints.
- **Consequences:**
  - ✅ Fair to counter customers; safe for online customers.
  - ⚠️ A customer may see "available" in the cart and find it gone at checkout. The UI must explain this clearly.
  - ⚠️ A payment that succeeds just after the reservation expired must be handled: re-reserve if possible, otherwise refund automatically.

## ADR-013 – Expiry validated at allocation time, not only by scheduled jobs

- **Status:** Accepted
- **Context:** A scheduled job that marks batches expired runs periodically. Between runs, a batch can be past its expiry time but still have status `ACTIVE`. Appendix C explicitly warns against relying only on jobs.
- **Decision:** Every allocation query includes **`expires_at > now()`** (and status not blocked), regardless of stored status. Online availability uses `expires_at > now() + online cut-off` (AS-27). The scheduled job (every 5 minutes, AS-28) **also** updates status, removes items from online listings and raises alerts, but it is not the safety mechanism.
- **Alternatives considered:**
  - *Job only:* leaves a window of up to one job interval in which expired food can be sold.
  - *Database event scheduler:* same window problem, and logic hidden in the database.
- **Consequences:**
  - ✅ BR-05 is guaranteed at the moment of sale (AS-42).
  - ⚠️ Status and reality may briefly disagree; screens should derive "expired" from `expires_at`, not only from status.
  - ⚠️ Index design must support `(branch, product, expires_at)` lookups (step 1.3).

## ADR-014 – Discounts stored separately; original price never modified

- **Status:** Accepted
- **Context:** If a near-expiry discount overwrote the product price, the original price would be lost, reports would show wrong revenue and the discount might stay after the batch is gone (BR-07).
- **Decision:** Prices live in a **price table with effective dates** (history kept). Discounts are **separate records**: rules, batch-level applied discounts with approver and validity, and manual line discounts. Invoice and order lines store **original unit price, discount amount, discount reference and final price** separately. Every discount change is audited (Appendix C).
- **Alternatives considered:**
  - *Overwrite the price:* loses information (rejected by BR-07).
  - *Store only the final price on lines:* cannot report discount cost.
- **Consequences:**
  - ✅ Accurate discount-cost reporting and full history.
  - ⚠️ More tables and joins; price calculation needs one shared "pricing service".

## ADR-015 – Append-only stock movement ledger for every quantity change

- **Status:** Accepted
- **Context:** BR-08 requires every inventory change to be recorded. Stock differences must be explainable ("why does B001 show 18 when we counted 17?").
- **Decision:** Every quantity change writes a row to a **stock movement ledger**: type (for example `PRODUCTION_IN`, `RECEIPT_IN`, `RESERVE`, `RESERVATION_RELEASE`, `SALE_OUT`, `TRANSFER_OUT`, `TRANSFER_IN`, `ADJUSTMENT_IN/OUT`, `WASTAGE_OUT`), batch, quantity, the resulting quantities, user, time (UTC) and reference document (invoice, order, transfer, adjustment, wastage). Rows are **never updated or deleted**. Batch quantity columns are kept as a fast **current-state cache**, updated in the **same transaction** as the ledger insert.
- **Alternatives considered:**
  - *Quantities only, no history:* fails BR-08.
  - *Full event sourcing (state rebuilt from events only):* powerful but complex for a first project; reads become harder.
  - *Database triggers writing history:* hides business context (who, why, reference).
- **Consequences:**
  - ✅ Complete, explainable stock history; supports audits and reconciliation.
  - ⚠️ The ledger grows fast (about 10,000+ rows/day at MVP volumes). It needs good indexes and, later, partitioning or archiving.
  - ⚠️ Batch cache and ledger could drift through a bug, so a reconciliation check is needed (NFR-22, SG-12).
  - ⚠️ Production database permissions should prevent UPDATE and DELETE on the ledger (NFR-30).

---

## ADR-016 – Spring Boot 4.1.x on Java 21 LTS

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** The brief asks for Java 21 and Spring Boot. On 24-Nov-2026: Spring Boot **3.5.x open-source support ended on 30-Jun-2026** (last release 3.5.16); **4.1.3** is the latest 4.1 patch (20-Nov-2026); **4.2.0** was released on 19-Nov-2026. springdoc-openapi 3.x, Testcontainers 2.x, Flyway (with `spring-boot-starter-flyway` + `flyway-mysql`) and Spring Modulith 2.x all target Spring Boot 4.
- **Decision:** Use **Spring Boot 4.1.x** (pin 4.1.3 or the latest 4.1 patch at Phase 2 start) on **Java 21 LTS** (Eclipse Temurin). Upgrade to 4.2.x before Phase 5, once springdoc-openapi and Spring Modulith confirm support.
- **Alternatives considered:**
  - *3.5.x:* well known, but no free security patches; a later 3 → 4 migration (Jakarta EE 11, Jackson 3, Hibernate 7, Security 7) would cost more than starting on 4.
  - *4.2.0:* newest, but too fresh for third-party libraries.
  - *Java 25 LTS:* supported by Boot 4, but the brief specifies 21 and nothing in BakeFlow needs 25 (OQ-24).
- **Consequences:**
  - ✅ Supported, modern baseline for the whole project.
  - ⚠️ Many tutorials still show Spring Boot 3 code (for example `com.fasterxml.jackson` imports, `RestTemplate`), so learning material must be checked against version 4.
  - ⚠️ MapStruct and ShedLock compatibility must be confirmed in a Phase 2 spike.
  - ✅ Resolved: Java 21 (OQ-24) and Spring Boot 4.1.x now, 4.2.x before Phase 5 (OQ-25).
- **Amendment (07-Dec-2026, Phase 2 result):** pinned **Spring Boot 4.1.3** on Temurin 21. Spike results: springdoc-openapi **3.2.1** works (Swagger UI and `/v3/api-docs` serve); Spring Modulith **2.1.3** works; MapStruct **1.6.3** and its processor build on Boot 4.1.3, but no mapper exists yet, so the first real mapper (3.2) completes the check (ADR-022); ShedLock **7.11.0** is identified and is added and tested in 3.6 (ADR-025). Exact versions: [technology-stack.md §4](../01-technology-stack/technology-stack.md#4-version-table).

## ADR-017 – Dependency version policy

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Unpinned versions make builds unrepeatable. Brand-new releases sometimes have bugs or, in rare supply-chain attacks, malicious code.
- **Decision:** Pin exact versions (Maven explicit versions; npm `save-exact` plus a committed lock file). Let the Spring Boot BOM manage the libraries it covers; override only with a documented reason. Adopt the latest stable release that has full ecosystem compatibility. Wait 14 days before adopting new releases, except for security fixes. Dependabot opens weekly update PRs. Use LTS runtimes (Java, Node, MySQL). Record each verification date in [technology-stack.md](../01-technology-stack/technology-stack.md#5-version-policy).
- **Alternatives considered:** *version ranges or `latest`* (unrepeatable); *never upgrading* (security risk).
- **Consequences:** ✅ Reproducible builds and controlled upgrades. ⚠️ Upgrades need regular attention (weekly Dependabot review).
- **Amendment (07-Dec-2026, Phase 2):** (1) The 14-day rule also applies to **npm packages including transitive ones** (installed with `npm install --before=<cut-off>`), **Docker image tags** and **GitHub Actions** tags. (2) **Security exception used:** npm `overrides` pin `cross-spawn` 7.1.2 and `minimatch` 11.0.10 (released after the cut-off) to fix advisories in ESLint's dependencies; tracked as TD-11. (3) Dependabot is configured with a **14-day cooldown**, so its pull requests already respect the rule; security updates bypass it. Ignore rules (07-Dec-2026) keep it inside accepted decisions: no Spring Boot / Spring Modulith minor or major upgrades before the planned 4.2 upgrade (ADR-016), no TypeScript major upgrades, no MySQL image ≥ 9 (ADR-019). (4) **Rule 8, accepted by the owner on 07-Dec-2026:** a companion artifact we pin must use the **same version as the library a BOM-managed dependency brings in** (ArchUnit `archunit-junit5` 1.4.2 to match the ArchUnit core 1.4.2 required by Spring Modulith 2.1.3).

## ADR-018 – Maven with the Maven Wrapper

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** The brief specifies Maven. Different Maven versions on different machines cause "works on my machine" problems.
- **Decision:** Use Maven, always run through the **Maven Wrapper** (`./mvnw`) committed to the repository. No global Maven installation is required.
- **Alternatives considered:** *globally installed Maven* (version drift); *Gradle* (faster and flexible, but not required and less readable for learning).
- **Consequences:** ✅ The same Maven version locally and in CI. ⚠️ The first run downloads Maven, which needs internet access.

## ADR-019 – MySQL 8.4 LTS

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** The brief requires MySQL 8. **MySQL 8.0 reached end of life on 30-Apr-2026.** MySQL 8.4 is the current Long-Term Support line; 9.x releases are short-lived "Innovation" releases.
- **Decision:** Use **MySQL 8.4 LTS** (Docker image `mysql:8.4`), InnoDB, `utf8mb4` / `utf8mb4_0900_ai_ci`.
- **Alternatives considered:** *8.0* (end of life); *9.x Innovation* (short support windows); *PostgreSQL* (not requested).
- **Consequences:** ✅ Years of security fixes; native arm64 images for Apple Silicon. ⚠️ 8.4 removed some legacy defaults (for example the `mysql_native_password` plugin is disabled by default), so clients must use `caching_sha2_password`, which Connector/J supports.

## ADR-020 – Package-by-module structure enforced by Spring Modulith and ArchUnit

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** ADR-001 chose a modular monolith. Without automatic checks, module boundaries erode (NFR-42).
- **Decision:** One top-level package per module (`com.bakeflow.<module>`), with sub-packages `api`, `application`, `domain`, `infrastructure`. The **module root package is the published interface** for other modules (facade interfaces, records, events); all sub-packages are internal. **Spring Modulith** verifies module boundaries and cycles in a test; **ArchUnit** enforces layer rules inside modules. Full rules in [coding-conventions.md §2](../01-technology-stack/coding-conventions.md#2-java-backend-structure).
- **Alternatives considered:** *package-by-layer* (`controllers`, `services`, … across the whole app: boundaries invisible); *Maven multi-module* (hard boundaries, but more build ceremony for one developer); *ArchUnit only*.
- **Consequences:** ✅ Boundaries are visible and tested; modules can be extracted later. ⚠️ The word `api` means the HTTP layer, while the module's published API is its root package. This is documented to avoid confusion.
- **Amendment (07-Dec-2026, Phase 2):** (1) `com.bakeflow.shared` is declared `@ApplicationModule(type = OPEN)`, so other modules may use its sub-packages (`shared.error`, `shared.security`, …); it must stay free of business logic. (2) A `system` module holds operational endpoints (`/api/v1/system/info`). (3) Only `spring-modulith-starter-core` and `spring-modulith-starter-test` are used. **`spring-modulith-starter-jpa` was tried and removed:** it adds the event publication registry, which needs an `event_publication` table; with `ddl-auto=validate` the application fails to start without it. It is reconsidered, with a Flyway migration for that table, when asynchronous module events are introduced (Phase 4). (4) `ArchitectureTest` enforces five rules (listed in coding-conventions §2.2).

## ADR-021 – No Lombok; Java records for DTOs

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Lombok reduces boilerplate, but works by hooking into compiler internals. Its `@Data` and `@EqualsAndHashCode` are risky on JPA entities. Problems with Lombok on Spring Boot 4 projects have been reported.
- **Decision:** **Do not use Lombok.** Request and response DTOs, events and value objects are **Java records**. Entities have explicit (IDE-generated) getters and only the setters or business methods they need.
- **Alternatives considered:** *Lombok everywhere*; *Lombok for entities only*.
- **Consequences:** ✅ No annotation-processor surprises; explicit, debuggable code; no entity `equals`/`hashCode` traps. ⚠️ Somewhat longer entity classes.

## ADR-022 – MapStruct for DTO mapping

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Entities must never be returned from the API, so entity-to-DTO mapping is needed throughout.
- **Decision:** Use **MapStruct 1.6.x** (compile-time generated mappers, Spring component model), configured so that **unmapped target properties are compile errors**. Mappers live in each module's `application` package.
- **Alternatives considered:** *hand-written mappers* (no dependency, repetitive); *ModelMapper* (reflection-based, runtime errors).
- **Consequences:** ✅ Fast, type-safe mapping. ⚠️ An open report of a bean-creation issue on Spring Boot 4.0.2 must be checked in the Phase 2 spike; fallback is hand-written mappers.
- **Amendment (07-Dec-2026, Phase 2):** MapStruct **1.6.3** and `mapstruct-processor` are configured with `-Amapstruct.defaultComponentModel=spring` and `-Amapstruct.unmappedTargetPolicy=ERROR`, and the project builds on Spring Boot 4.1.3. The compiler warns that these options are unused, because no mapper exists yet. The first mapper (module 3.2) is the remaining compatibility check; the fallback is unchanged. **Update (3.1 slice 5):** the first real mapper (`StaffProfileMapper`) arrived in 3.1 and works on Spring Boot 4.1.3; every mapper now uses the shared `@MapperConfig` `BakeFlowMapperConfig` (Spring component model, unmapped targets are errors), checked by ArchitectureTest.

## ADR-023 – JWT with Spring Security Resource Server (Nimbus), not JJWT

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** The brief requires JWT. BakeFlow both issues and validates its own tokens.
- **Decision:** Use **Spring Security's OAuth2 Resource Server** support and its **Nimbus JOSE + JWT** encoder and decoder (`NimbusJwtEncoder`, `NimbusJwtDecoder`) for issuing and validating tokens. Sign with **HS256** and a secret of at least 256 bits from an environment variable. Claims: subject (user ID), principal type (`STAFF`/`CUSTOMER`, ADR-009), organization ID, roles, issued-at and expiry. Branch assignments are **looked up server-side**, not trusted from the token (BR-14).
- **Alternatives considered:**
  - *JJWT 0.13.x:* popular and simple, but an extra dependency duplicating built-in support.
  - *RS256 (asymmetric keys):* needed only when other services validate tokens without the secret.
  - *External identity provider (Keycloak):* too heavy for now.
- **Consequences:** ✅ Versions managed by Spring Boot; standard Spring Security integration. ⚠️ HS256 means the same secret signs and verifies, so it must be kept out of code and rotated if leaked. Switch to RS256 if tokens are ever validated elsewhere.
- **Amendment (proposed, 3.1 design, 07-Dec-2026):** the token carries a **single `role` claim** instead of a role list (one role per staff user, ADR-036); permissions are **not** in the token. Added claims: `pt` (principal type), `org` (organization ID, absent for SUPER_ADMIN), `sid` (session ID, ADR-037), `pcr` (password change required, ADR-039), `jti`. `iss` = `bakeflow`, `aud` = `bakeflow-api`. The JOSE header has `typ: at+jwt` (RFC 9068). Validation is pinned to **HS256** and checks `iss`, `aud`, `typ`, `exp` (clock skew at most 30 s) and `pt`. The secret comes from `BAKEFLOW_AUTH_JWT_SECRET` (Base64, at least 32 bytes = 256 bits). Start-up fails if it is missing or too short in any profile except `dev`, whose default lives only in `application-dev.yml`; tests supply their own key in `src/test/resources/application-test.yml`. Rotating the secret invalidates all access tokens, and clients recover silently through refresh. Details: [authentication-and-authorization.md](../06-security/authentication-and-authorization.md).

## ADR-024 – Token storage in the browser and same-origin deployment

- **Status:** Accepted (step 1.2; security details elaborated in step 1.7; accepted 06-Dec-2026)
- **Context:** Where the SPA keeps tokens decides exposure to XSS (script injection) and CSRF (forged cross-site requests).
- **Decision:** The **access token** (15 minutes) is held **in memory only** (JavaScript variable or React context) and sent in the `Authorization` header. The **refresh token** is an opaque random value in an **HttpOnly, Secure, SameSite=Strict cookie** scoped to the refresh endpoint path; it is stored **hashed** in MySQL and rotated on every use. The SPA and API are served from the **same origin** (Vite dev proxy locally, a reverse proxy in production), so normal operation needs no CORS. CORS stays configured with an explicit, empty-by-default allow-list.
- **Alternatives considered:** *tokens in `localStorage`* (readable by any injected script); *everything in cookies with server sessions* (stateful, needs CSRF tokens on all writes).
- **Consequences:** ✅ Injected scripts cannot read the refresh token; SameSite=Strict blocks cross-site use of the cookie. ⚠️ A page reload loses the in-memory access token, so the app calls `/auth/refresh` on start-up. ⚠️ The refresh endpoint must also check the `Origin` header.
- **Amendment (proposed, 3.1 design, 07-Dec-2026):** staff endpoints live under `/api/v1/auth/staff/…`; the staff cookie is `bakeflow_staff_refresh` with `Path=/api/v1/auth/staff` (customers get their own cookie and path in 3.9). Refresh tokens are grouped in sessions with an absolute lifetime and reuse detection (ADR-037). The Origin check and the CSRF reasoning are in ADR-038. `Secure` can be switched off only in the `dev` profile, because some browsers reject `Secure` cookies on `http://localhost`.

## ADR-025 – ShedLock for scheduled jobs

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Scheduled jobs (batch expiry, reservation release, no-show cancellation, nightly reconciliation) must not run twice at the same time once more than one backend instance is running (NFR-35).
- **Decision:** Use **ShedLock** with its JDBC lock provider (a `shedlock` table in MySQL) on every `@Scheduled` job, from module 3.6 onward. Jobs are also written to be **idempotent**, so a repeated run causes no harm.
- **Alternatives considered:** *no locking* (fine for one instance, unsafe later); *Quartz clustered scheduler* (heavier); *database advisory locks written by hand*.
- **Consequences:** ✅ Safe horizontal scaling. ⚠️ ShedLock 7.x compatibility with Spring Boot 4.1 must be confirmed in the Phase 2 spike.
- **Amendment (07-Dec-2026, Phase 2):** ShedLock **7.11.0** (07-Nov-2026) is the chosen version. It is not added in Phase 2 because no scheduled job exists; it is added, with the `shedlock` table migration and a test, in module 3.6.
- **Amendment (08-Dec-2026, start of 3.6, implemented):** `shedlock-spring` and `shedlock-provider-jdbc-template` **7.11.0** (Maven Central 09-Nov-2026; 7.12.0 of 24-Nov-2026 was exactly 14 days old and is left to Dependabot). Table `shedlock` (`V202612081200`), `JdbcTemplateLockProvider` with `usingDbTime()` (database clock), `@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")`. The lock configuration is always active; only `@EnableScheduling` is switched off in tests (`bakeflow.jobs.enabled=false`), so tests call job methods directly under the lock. Every job declares `lockAtMostFor` (crash safety) and `lockAtLeastFor` (no immediate repeat on another instance) in its Javadoc; the job list is in ADR-069.

## ADR-026 – Single React SPA built with Vite, not Next.js

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Three user areas (customer, branch, admin). Most screens are behind a login; public pages are a branch catalog.
- **Decision:** **One** React + TypeScript SPA built with **Vite**, with three **lazy-loaded route areas** (`/shop`, `/branch`, `/admin`), so staff code is not downloaded by customers and the other way round. It is deployed as static files behind the reverse proxy.
- **Alternatives considered:** *Next.js* (SSR and SEO, but adds a Node server and a second logic layer); *three separate SPAs* (stronger isolation, triple builds).
- **Consequences:** ✅ Simple build and hosting; one shared design system. ⚠️ Limited SEO for public catalog pages; revisit if organic search becomes important.

## ADR-027 – Frontend data layer: TanStack Query, Axios, React Hook Form, Zod; no Redux

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Most frontend state is server data; forms are central (POS, stock receipt, admin).
- **Decision:** **TanStack Query** for all server state; **Axios** as the single HTTP client with interceptors (token, correlation ID, refresh, error conversion); **React Hook Form + Zod** for forms and validation; React context for the little global client state (current user, selected branch). **No Redux.**
- **Alternatives considered:** *Redux Toolkit / RTK Query*; *SWR*; *Formik + Yup*; *fetch without a library*.
- **Consequences:** ✅ Less code; consistent loading, error and caching behaviour. ⚠️ Developers must learn query keys and invalidation.

## ADR-028 – REST API conventions

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Consistent APIs are easier to use, document and test. Step 1.5 needs fixed rules.
- **Decision:** `/api/v1` prefix; plural `kebab-case` resources; branch-scoped URLs `/api/v1/branches/{branchId}/…` with server-side verification; organization taken from the token, never the URL; `camelCase` JSON; **money as decimal strings**; ISO-8601 **UTC** timestamps; `YYYY-MM-DD` business dates; zero-based pagination with a fixed page envelope; **RFC 9457 Problem Details** errors extended with `code`, `traceId` and `errors`; `Idempotency-Key` header; **404 for resources of another organization** (no existence leak). Full rules in [coding-conventions.md §5](../01-technology-stack/coding-conventions.md#5-rest-api-conventions).
- **Alternatives considered:** *money as JSON numbers* (risk of binary floating-point rounding in JavaScript); *custom error envelope* (non-standard); *GraphQL* (more flexible queries, more complexity).
- **Consequences:** ✅ Predictable APIs; standard error format supported by Spring. ⚠️ The frontend must parse money strings for display, and never for authoritative arithmetic.
- **Amendment (07-Dec-2026, Phase 2, accepted deviation):** the Problem Details `type` is a URN, **`urn:bakeflow:problem:<code-in-kebab-case>`** (for example `urn:bakeflow:problem:shared-validation-failed`), instead of an `https` URL, because there is no public documentation site to point to. Shared codes are prefixed `SHARED_`. Full format: [error-response-format.md](../04-api-documentation/error-response-format.md).

## ADR-029 – Database naming conventions and Flyway versioning

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Step 1.3 needs fixed naming and type rules. The MVP build order (MVP-A modules 3.12 and 3.16 before MVP-B modules 3.9–3.11) breaks any migration numbering tied to module numbers.
- **Decision:** Singular `snake_case` tables; `id BIGINT` primary keys; `<table>_id` foreign keys; constraint prefixes `pk_` (documentation only, since MySQL names primary keys `PRIMARY`), `fk_`, `uk_`, `idx_`, `ck_`; standard columns `created_at`, `created_by`, `updated_at`, `updated_by`, `version`, with append-only tables keeping only the `created_*` columns; `DECIMAL(12,2)` money; `DATETIME(6)` UTC timestamps; `VARCHAR(30)` status values enforced by check constraints (no MySQL `ENUM`). Flyway files are named **`V<yyyyMMddHHmm>__<module>_<description>.sql`**. Full rules in [coding-conventions.md §4](../01-technology-stack/coding-conventions.md#4-database-conventions).
- **Alternatives considered:** *plural table names*; *sequential migration numbers* (collide on parallel branches); *module-number versions* (out-of-order failures); *MySQL `ENUM`* (alters the table to change, sorts by position).
- **Consequences:** ✅ Consistent schema that matches entity names. ⚠️ The 64-character identifier limit needs consistent abbreviations for long constraint names.

## ADR-030 – Redis for caching only, introduced in Phase 4

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** The brief lists Redis. Stock correctness depends on transactions and row locks (ADR-008), which Redis cannot provide together with MySQL data.
- **Decision:** Introduce **Redis 8** in **Phase 4** through Spring's cache abstraction and Spring Data Redis, for catalog and availability-display caching (and optionally idempotency look-ups and rate-limit counters). Redis is **never** the source of truth for stock, reservations, invoices, payments or orders, and never used for stock locks. The application must work, more slowly, if Redis is down (NFR-12).
- **Alternatives considered:** *Redis from Phase 2* (complexity before it is needed); *Caffeine in-process cache* (simpler, but not shared across instances; may be used for small reference data); *Valkey* (BSD-licensed drop-in alternative to Redis).
- **Amendment (06-Dec-2026, Phase 2 plan C3):** the Redis **container** (host port 6380) is added to Docker Compose in Phase 2 so the local environment is complete. The backend gets **no Redis dependency** (Spring Data Redis) until Phase 4, so application start-up and health never depend on Redis (NFR-12).
- **Consequences:** ✅ Simpler MVP; a clear rule for what may be cached. ⚠️ Cache invalidation rules must be defined in Phase 4.

## ADR-031 – File storage behind an interface; local disk first

- **Status:** Accepted (step 1.2; resolves AS-34; accepted 06-Dec-2026)
- **Context:** Product images must not be stored in the database (AS-34). Hosting is not chosen yet (step 1.7).
- **Decision:** A `FileStorage` interface in `shared` with a **local-disk implementation** (a Docker volume) for development and MVP, and an **S3-compatible implementation** (AWS S3, Cloudflare R2, or MinIO for local testing) added when hosting is chosen. The database stores only the file key and metadata. Uploads are validated (image types only, size limit, re-encoded or checked).
- **Alternatives considered:** *images in MySQL BLOBs* (bloats backups); *S3 from day one* (cloud account needed early).
- **Consequences:** ✅ No cloud dependency during development; the swap is a configuration change. ⚠️ A local volume must be backed up and is a single point of failure until moved to object storage.

## ADR-032 – Invoice printing: browser print first, server PDF later

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Counter staff need printed invoices on 80 mm thermal printers or A4 (NFR-40). Customers may later download PDF invoices (FR-CUS-25, post-MVP).
- **Decision:** **MVP:** invoices are HTML views with **print CSS** for 80 mm and A4, printed with the browser's print dialog (the thermal printer is installed as a system printer). **Post-MVP:** server-side PDFs rendered from the same HTML template with **OpenHTMLtoPDF**.
- **Alternatives considered:** *iText* (AGPL or commercial licence); *JasperReports* (heavy designer tooling); *ESC/POS direct printer commands* (fast, but needs a local agent or WebUSB); *client-side PDF libraries* (inconsistent output).
- **Consequences:** ✅ No server PDF dependency in the MVP; one template for screen and paper. ⚠️ Printing goes through the browser dialog (kiosk-mode printing can be configured per counter PC).

## ADR-033 – Email via Spring Mail; Mailpit in development

- **Status:** Accepted (step 1.2; accepted 06-Dec-2026)
- **Context:** Password reset is in MVP-B (AS-58); notifications come later (3.15). Development must never send real emails.
- **Decision:** Use **Spring Mail** (SMTP) behind a small `EmailSender` interface. In development and tests, emails go to **Mailpit** (SMTP on port 1025, web inbox on port 8025). The production SMTP provider is chosen in step 1.7. Emails are sent **after** the transaction commits (transactional event listener), never inside stock-locking transactions.
- **Alternatives considered:** *a provider's HTTP API SDK directly* (ties code to one vendor); *MailHog* (unmaintained; Mailpit is its active successor).
- **Consequences:** ✅ Safe local testing; provider-independent. ⚠️ Production deliverability (SPF, DKIM, DMARC) must be set up in step 1.7.
- **Amendment (07-Dec-2026, Phase 2 plan C4):** the Mailpit container is **not** in the Phase 2 `docker-compose.yml`. It is added in **module 3.9** together with the first email (password reset), so no unused service runs before then.

## ADR-034 – Razorpay integration through the official Java SDK behind PaymentGateway

- **Status:** Accepted (step 1.2; extends ADR-007; accepted 06-Dec-2026)
- **Context:** ADR-007 chose Razorpay. We need order creation, payment signature verification, webhook signature verification and refunds.
- **Decision:** Use the official **`razorpay-java`** SDK, wrapped by BakeFlow's `PaymentGateway` interface in the `payment` module. Signatures are verified with the SDK's utilities. In tests, Razorpay's HTTP API is replaced by **WireMock**. Keys come from environment variables (test keys in development).
- **Alternatives considered:** *calling the REST API with `RestClient`* (full control, more code); *a third-party wrapper library*.
- **Consequences:** ✅ Less code; officially maintained signature checks. ⚠️ The SDK brings its own HTTP and JSON libraries, so check for dependency conflicts when it is added (module 3.10).

## ADR-035 – Staff accounts are owned by the auth module

- **Status:** Accepted (3.1 design, accepted 07-Dec-2026; OQ-32 resolved)
- **Context:** Coding-conventions §2.1 placed "staff user" in the `organization` module (3.2), but login (3.1) needs staff accounts first. Staff also need an organization reference before the `organization` table exists.
- **Decision:** The **`auth` module owns the `staff_user` table**: identity (username, name, email), credentials, role, active flag and login state. In 3.2 the `organization` module manages staff (create, deactivate, reset password, change role) **through a published `StaffAccountApi` in the auth module root**, and owns **branch assignment** itself. **Rule for 3.2:** deactivating a staff user or changing their role **revokes all their sessions immediately** (`ACCOUNT_DEACTIVATED` / `ROLE_CHANGED`), so no new access token is issued; an access token already in the browser stays valid for at most 15 minutes (OQ-36). Usernames are stored in lower case and are unique regardless of case. `staff_user.organization_id` is created now as a nullable `BIGINT` without a foreign key; 3.2 adds `fk_staff_user_organization_id` when `organization` exists. `NULL` is allowed only for SUPER_ADMIN (system scope), enforced by the application now and by 3.2 tests.
- **Alternatives considered:** *`organization` owns `staff_user`, `auth` owns a separate `staff_credential` table* (two tables for one account, and auth would depend on 3.2 for its core entity); *create a minimal `organization` table in 3.1* (pulls 3.2 scope forward); *dummy organization row seeded in 3.1* (fake data in production).
- **Consequences:** ✅ 3.1 is self-contained; security-critical columns live in one module. ✅ No forward dependency on 3.2. ⚠️ Coding-conventions §2.1 is updated: `auth` owns staff accounts, `organization` owns branch assignment. ⚠️ Until 3.2, nothing stops an invalid `organization_id` in the database (only the bootstrap admin, with `NULL`, exists).

## ADR-036 – Roles and permissions: reference tables, one role per staff user, permissions resolved on the server

- **Status:** Accepted (3.1 design, accepted 07-Dec-2026; OQ-28 resolved)
- **Context:** AS-22 fixes five roles but requires a permission table so custom roles can be added later. Later modules need fine-grained checks (for example "approve adjustment"). ADR-023 listed "roles" as a token claim.
- **Decision:**
  - Tables `role`, `permission` and `role_permission`, seeded by Flyway. They are **reference tables**: changed only by migrations, never by the application. A new table kind in coding-conventions §4.2 with standard columns `id`, `code`, `created_at`, `created_by`.
  - **One role per staff user** (`staff_user.role_id`). Branch scope comes from branch assignments (3.2), not from the role.
  - Permission codes are `UPPER_SNAKE_CASE` `<MODULE>_<RESOURCE>_<ACTION>` (for example `INVENTORY_ADJUSTMENT_APPROVE`). **Each module owns its permissions**: it declares the constants in a `XPermissions` class in its root package and seeds the `permission` and `role_permission` rows in its own migration.
  - The access token carries only the **role code**. At request time, authorities are built from an in-memory `role → permissions` map loaded from the database at start-up (reference data changes only with a deployment).
  - Scope (organization, branch) is **not** encoded in permission codes. It is checked separately in application services (BR-14, 3.2).
- **Alternatives considered:** *permissions inside the JWT* (tokens grow with every module, and permission changes wait for token expiry); *roles as a Java enum only* (contradicts AS-22); *many roles per user or a role per branch* (more flexible, rarely needed by bakeries, complicates every check); *Spring `RoleHierarchy`* (implicit grants are harder to review than an explicit matrix).
- **Consequences:** ✅ Small tokens; one reviewable matrix ([permission-matrix.md](../06-security/permission-matrix.md)). ✅ Modules add permissions without touching auth code. ⚠️ An integration test must prove that every permission used in code exists in the database and the other way round.

## ADR-037 – Refresh tokens: opaque, hashed, rotated, grouped in sessions with reuse detection

- **Status:** Accepted (3.1 design, accepted 07-Dec-2026; OQ-29, OQ-31 resolved)
- **Context:** ADR-024 keeps the refresh token in an HttpOnly cookie, stored hashed and rotated. NFR-14 limits refresh tokens to 7 days and requires revocation on logout or deactivation. A stolen refresh token must not stay usable.
- **Decision:**
  - A refresh token is **32 random bytes from `SecureRandom`, Base64URL-encoded** (43 characters). It carries no meaning and is not a JWT.
  - The server stores only its **SHA-256 hash** (hex). That is sufficient because the token has 256 bits of entropy; a slow password hash is not needed.
  - Every login creates a **session** (`staff_session`, the token "family"). Each refresh **rotates**: the presented token is marked used and a new token in the same session is issued.
  - **Reuse detection:** presenting a token that was already used, or one that belongs to a revoked session, **revokes the whole session**. This is audited as `REFRESH_TOKEN_REUSE_DETECTED`, and the request gets the same `401` as any invalid token.
  - Sessions have an **absolute lifetime** of **12 hours** for staff (configurable; OQ-29). Refresh tokens never outlive their session. Re-authentication for sensitive POS actions is decided in 3.8.
  - Logout revokes the session. A password change revokes all sessions of that user and starts a new one. Deactivation and role changes (3.2) revoke all sessions immediately.
  - The access token carries the session ID (`sid`) for logs and audit.
  - The frontend serialises refreshes across browser tabs with the **Web Locks API** (one refresh at a time per browser), so tabs do not race each other into false reuse detection.
  - **Fallback, recorded but not implemented:** if strict detection causes too many false logouts in practice (lost responses on shop Wi-Fi), a **~10-second grace window** can be added in which the just-rotated token is answered with `401` without revoking the session.
- **Alternatives considered:** *JWT refresh tokens* (cannot be revoked without a store anyway); *no rotation* (a stolen token works until it expires); *BCrypt for token hashes* (slow for no benefit with random tokens); *a reuse grace period* (tolerates lost responses on flaky networks, but weakens detection; kept as the fallback above; OQ-31 decided strict).
- **Consequences:** ✅ A stolen refresh token is detected the first time both the thief and the owner use it. ✅ Logout and deactivation really end sessions. ⚠️ Rows accumulate: a clean-up job (with ShedLock, ADR-025) deletes expired sessions and tokens from module 3.6 (TD-14). ⚠️ A lost refresh response on a bad network logs the user out (audited as reuse).

## ADR-038 – CSRF: no CSRF tokens; SameSite=Strict cookie plus Origin allow-list on cookie endpoints

- **Status:** Accepted (3.1 design, accepted 07-Dec-2026; replaces TD-02)
- **Context:** Phase 2 disabled Spring Security's CSRF protection (TD-02). Bearer-token requests cannot be forged cross-site, because browsers never attach the `Authorization` header automatically. Only the refresh and logout endpoints rely on a cookie.
- **Decision:**
  - Spring's CSRF token mechanism stays **disabled** for the whole API.
  - The refresh cookie is `HttpOnly`, `Secure` (configurable off only in the `dev` profile), **`SameSite=Strict`**, and `Path=/api/v1/auth/staff`, so it is sent only to the staff refresh and logout endpoints.
  - **Login, refresh and logout** require an **`Origin` header that matches a configured allow-list** (`bakeflow.auth.allowed-origins`). A missing or foreign `Origin` returns `403 AUTH_ORIGIN_REJECTED`. Applying it to login also blocks login CSRF and scripted logins from other sites.
  - CORS stays closed (ADR-024), so foreign pages cannot read responses or send custom headers.
- **Alternatives considered:** *Spring's double-submit CSRF token* (works, but adds a token round-trip to every SPA start-up for two endpoints that SameSite and Origin already protect); *a custom header such as `X-Requested-With`* (equivalent protection, but less explicit than an allow-list); *SameSite only* (one layer; older browsers and some edge cases do not honour it).
- **Consequences:** ✅ Two independent defences on the only cookie-authenticated endpoints; no CSRF token plumbing in the SPA. ⚠️ Non-browser clients (curl, Bruno) must send an allowed `Origin` header to log in, refresh or log out. ⚠️ The allow-list must be set per environment.

## ADR-039 – Password hashing and policy

- **Status:** Accepted (3.1 design, accepted 07-Dec-2026; OQ-30 resolved)
- **Context:** NFR-13 requires BCrypt with cost ≥ 12. NIST SP 800-63B favours length over composition rules and recommends checking against common passwords. BCrypt only uses the first 72 bytes of a password.
- **Decision:**
  - Hash with a **`DelegatingPasswordEncoder` whose default is `BCryptPasswordEncoder(12)`**. Stored hashes carry the `{bcrypt}` prefix, so a future algorithm (for example Argon2) can be introduced without a mass reset.
  - **Policy:** **12–64 characters and at most 72 bytes in UTF-8** (BCrypt's limit; both are validated, because 64 Tamil letters or emoji can exceed 72 bytes). The minimum is configurable (OQ-30). Violations return `400 AUTH_PASSWORD_POLICY_VIOLATION` with one `errors` entry per broken rule. There are **no composition rules**.
  - **Context-specific checks (NIST, added 07-Dec-2026):** a password is rejected if, reduced to its letters (also after undoing common substitutions such as `@→a`, `0→o`, `3→e`), it consists of configured **blocked words** plus fewer than 4 other letters (`Bakery@2026!!`, `bakeflow12345`, `B@k3ry2026!!`); if it is **one repeated character** (`aaaaaaaaaaaa`); or if it is a **simple sequence** of digits, the alphabet or keyboard rows, forwards or backwards (`123456789012`, `abcdefghijkl`, `qwertyuiopas`). Passphrases that merely contain a blocked word (`warm bread at dawn`) pass. Blocked words come from `bakeflow.auth.password.blocked-words`; module 3.2 adds branch names. A password is rejected if it is on a bundled common-password list (top 10,000), contains the username, or equals the current password. Spaces and any Unicode characters are allowed.
  - A staff user can have **`is_password_change_required`** set: after bootstrap (ADR-041), and later after an admin password reset (FR-BR-38, 3.2). While it is set, the access token carries `pcr: true` and grants only the "own profile" and "own password" permissions. Every other endpoint returns `403 AUTH_PASSWORD_CHANGE_REQUIRED`.
  - Passwords never appear in logs, audit snapshots, exception messages or API responses.
- **Alternatives considered:** *Argon2id as default* (stronger against GPUs, but NFR-13 names BCrypt and BCrypt has no native dependency); *composition rules* (NIST advises against them; they lead to predictable passwords); *a breached-password API such as HIBP* (an external call during password changes; reconsider in Phase 5).
- **Consequences:** ✅ Standard, auditable hashing; an upgrade path. ⚠️ BCrypt cost 12 takes about 250 ms per check, which is acceptable for login but must not be used in per-request paths. ⚠️ A 12-character minimum is a change for counter staff, who will need short guidance on using passphrases.

## ADR-040 – Account lockout after repeated failed logins

- **Status:** Accepted (3.1 design, accepted 07-Dec-2026; OQ-33 resolved)
- **Context:** NFR-19 requires locking or throttling after 5 failed attempts in 15 minutes per account. Redis-based rate limiting is deferred to Phase 4.
- **Decision:**
  - Per-account counters on `staff_user` (`failed_login_count`, `last_failed_login_at`, `locked_until`).
  - **5 failures within a 15-minute window lock the account for 15 minutes.** All three values are configurable. The counter restarts when the last failure is older than the window, and is cleared by a successful login.
  - **Wrong current passwords on "change own password" count as failures too**, so a stolen access token cannot be used to guess the password.
  - **Every login failure looks the same** (OQ-33 = No): unknown username, wrong password, locked account and inactive account all return `401 AUTH_LOGIN_FAILED` with the message *"Invalid username or password, or the account is temporarily locked. Try again later or contact your manager."* The real reason is recorded **only in the audit log**.
  - To keep timing equal, a BCrypt comparison runs on every attempt: against the stored hash, or a dummy hash for unknown users. For a locked account its result is ignored, so the lock never reveals whether a guess was right.
  - When failures on **change own password** lock the account, all of that user's sessions are revoked as well, because only someone holding a valid access token can reach that endpoint. Locks caused by login failures leave existing sessions alone, so an attacker cannot sign a manager out of the POS just by typing wrong passwords.
  - Locking is audited (`ACCOUNT_LOCKED`). Unlocking happens automatically when the lock expires; an admin unlock action arrives with staff management in 3.2.
  - Login bookkeeping columns are updated with targeted `UPDATE` statements that do **not** change `version`, `updated_at` or `updated_by`, so logins never conflict with an admin editing the account.
- **Alternatives considered:** *IP-based throttling* (needs a shared store; shop staff share one public IP); *progressive delays* (harder to explain to staff); *CAPTCHA* (poor fit for a POS); *permanent lock until admin unlock* (an easy denial-of-service against managers).
- **Consequences:** ✅ Meets NFR-19 without Redis. ✅ Responses reveal neither account existence nor lock state. ⚠️ An attacker who knows a username can keep that account locked (denial of service); the 15-minute auto-unlock limits the damage, and audit entries show the attack. ⚠️ A locked staff member sees only the generic message, so managers need to know to check the audit log (or wait 15 minutes); the admin unlock arrives in 3.2.

## ADR-041 – First SUPER_ADMIN bootstrapped from environment variables

- **Status:** Accepted (3.1 design, accepted 07-Dec-2026; OQ-34 resolved)
- **Context:** Staff management arrives in 3.2, and nobody can log in to create the first account. Hard-coded or migration-seeded passwords are not acceptable.
- **Decision:**
  - At start-up, **only when the `staff_user` table is empty**, a bootstrap runner creates one SUPER_ADMIN from `BAKEFLOW_BOOTSTRAP_ADMIN_USERNAME`, `BAKEFLOW_BOOTSTRAP_ADMIN_PASSWORD` and `BAKEFLOW_BOOTSTRAP_ADMIN_FULL_NAME`.
  - The password must pass the password policy, and the account is created with `is_password_change_required = true`. The action is audited as `STAFF_USER_BOOTSTRAPPED` with actor `SYSTEM`; the snapshot holds the username and role, never the password.
  - **Only the `dev` profile provides default values.** In any other profile, an empty table plus missing variables **stops start-up** with a clear message. Once any staff exists, the variables are ignored and can be removed.
  - Concurrent start of two instances is safe because of the unique username: the second insert fails and is ignored.
  - Tests disable the runner (`bakeflow.auth.bootstrap.enabled=false`) and create their own users.
- **Alternatives considered:** *Flyway seed with a known password* (the same password in every installation); *a command-line tool* (extra tooling for a one-off step); *warn and continue* (a production system nobody can log in to).
- **Consequences:** ✅ No password in the repository; the first login forces a personal password. ⚠️ The operator must set the variables for the first production start.

## ADR-042 – Endpoint authorization with @RequiresPermission, deny by default

- **Status:** Accepted (3.1 design, accepted 07-Dec-2026)
- **Context:** Phase 2 denied everything except a few public paths. Later modules need a consistent, testable way to state who may call each endpoint.
- **Decision:**
  - **URL rules (`SecurityFilterChain`)** decide only *public vs authenticated*. Public: `POST /api/v1/auth/staff/login`, `/refresh` and `/logout`; `GET /api/v1/system/**`; health; OpenAPI and Swagger (TD-05). Everything else requires a valid staff access token.
  - **Method security (`@EnableMethodSecurity`)** decides *which permission*. Every controller method carries exactly one of:
    - **`@RequiresPermission("CODE")`**: a meta-annotation for `@PreAuthorize("hasAuthority('{value}')")`, using Spring Security's annotation templates.
    - **`@AuthenticatedOnly`**: any signed-in staff, for example logout.
    - **`@PublicEndpoint`**: documents that the URL rules allow anonymous access.
  - An **ArchUnit rule** fails the build if a controller method has none of them.
  - Organization and branch scope checks (BR-14) live in application services and are built in 3.2.
  - The annotations live in `shared.security`. Permission constants live in each module's root package (ADR-036).
- **Alternatives considered:** *URL-pattern rules only* (permission matrix spread across one large configuration class; easy to miss new endpoints); *`@PreAuthorize` with raw SpEL everywhere* (typos are only found at runtime); *checks only in services* (endpoint permissions harder to see and to test with `@WebMvcTest`).
- **Consequences:** ✅ Every endpoint's permission is visible next to its code, enforced by a test, and testable in web-layer tests. ⚠️ Services called by other modules must still check scope; the annotation only protects HTTP entry points.
- **Amendment (3.3, 08-Dec-2026):** one more public URL rule: `GET /api/v1/product-images/*` (product photos by random key, ADR-059), annotated `@PublicEndpoint`.
- **Amendment (accepted, 3.2 design, 07-Dec-2026):** two more access annotations for endpoints under `/api/v1/branches/{branchId}/…` (ADR-048): **`@RequiresBranchPermission("CODE")`** for reads and **`@RequiresBranchWritePermission("CODE")`** for writes. Each combines the permission with the branch scope check and counts as the single access annotation; an endpoint with a `branchId` path variable must use one of them.

## ADR-043 – Audit records the actor's role; explicit actor for authentication events

- **Status:** Accepted (3.1 design, accepted 07-Dec-2026; replaces TD-03 and TD-12)
- **Context:** NFR-29 requires "who (user ID and role)". During login, nobody is authenticated yet, but the audit entry must name the account. Failed logins have no authenticated actor at all.
- **Decision:**
  - A new migration adds **`audit_log.actor_role VARCHAR(30) NULL`**.
  - `CurrentActorProvider` returns a **`CurrentActor(key, role)`** record. Its implementation in the auth module reads the authenticated staff principal (`STAFF:<id>`, role code) and falls back to `SYSTEM` (role `NULL`) when no user is signed in, for example in scheduled jobs.
  - `AuditEntryRequest` gains **`withActor(CurrentActor)`** to override the actor. Only the auth module uses it:
    - successful login: the account that logged in
    - failed login and lockout: the new actor key **`ANONYMOUS`**, with the account as the entity, if it exists
  - JPA auditing (`created_by`/`updated_by`) uses the same provider. The logging context (MDC) gains `staffId`.
  - Failed logins for **unknown usernames** are audited without storing the typed username, because people sometimes type their password into the username field.
- **Alternatives considered:** *a role column taken from the current role at viewing time* (wrong after role changes); *encoding the role in the actor key* (`STAFF:12:BRANCH_MANAGER` breaks the key format used in every table); *not auditing failed logins* (loses brute-force evidence).
- **Consequences:** ✅ Meets NFR-29 for user actions. ✅ Rows written before 3.1 keep `actor_role = NULL`. ⚠️ Failed logins can be used to flood `audit_log` until rate limiting arrives in Phase 4 (TD-16).

## ADR-044 – Organization settings as typed columns in one row per organization

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026)
- **Context:** FR-ADM-16 needs organization settings that later modules read: stock adjustment approval thresholds (AS-54, OQ-13, OQ-23), checkout reservation minutes (AS-13, OQ-10), the no-show refund policy (AS-32, OQ-04) and the online sale cut-off (AS-27). Each needs validation and a default.
- **Decision:** A table **`organization_setting`** with **one row per organization** (created together with the organization) and **one typed column per setting**, each with a database default and a check constraint. The Java side is a typed `OrganizationSettings` record published by the organization module (`OrganizationSettingsApi.settingsOf(orgId)`). A new setting is a new column added by a migration, together with the code that uses it. Updates use optimistic locking (`version`).
- **Alternatives considered:** *key-value table (`setting_key`, `setting_value`)*: new settings need no migration, but every value is text, defaults and validation move into code, type errors appear at run time, and the database cannot enforce ranges or "percentage required only for partial refunds"; *JSON column*: same weaknesses plus harder querying; *settings in `application.yml`*: not per organization and not editable by the owner.
- **Consequences:** ✅ Type safety, database-level validation, simple reads, a readable audit before/after. ✅ Fits the small, slowly growing set of settings. ⚠️ Each new setting needs a migration (acceptable: it always needs code too). ⚠️ Branch-level overrides, if ever needed, need a second table.

## ADR-045 – Branch codes: three capital letters, unique per organization forever, immutable

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026; OQ-37 resolved)
- **Context:** The branch code is part of every invoice and credit note number (`ANN/2627/000123`, ADR-010). GST requires those numbers to be unique and continuous per series, and Rule 46 limits them to 16 characters.
- **Decision:** A branch code is **exactly three capital letters A–Z** (database check, case-sensitive). It is **unique per organization including deactivated branches** and is **never reused**, so a historical invoice number can never be issued again. It is **immutable from creation**: the API has no field to change it; a typo is fixed by deactivating the unused branch and creating a new one. The display **name** can change freely.
- **Alternatives considered:** *editable until the first invoice exists* (needs a check across modules on every edit, and the rule silently changes meaning once 3.8 exists; OQ-37); *separate invoice prefix field* (FR-ADM-02 mentions one, but two identifiers that must stay consistent invite mistakes, so the code *is* the prefix); *longer codes* (risk the 16-character limit).
- **Consequences:** ✅ Invoice numbers stay unique and compliant forever; one simple rule. ⚠️ A mistyped code before go-live means a new branch (cheap, since nothing references it yet).

## ADR-046 – Branch opening hours as a weekly schedule in IST

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026; OQ-44 resolved)
- **Context:** No-show orders are cancelled automatically at branch closing time (AS-32), and pickup must happen before closing (AS-11, AS-38).
- **Decision:** Table **`branch_opening_hours`** with **exactly seven rows per branch** (ISO day 1 = Monday … 7 = Sunday), created with the branch: `opens_at` and `closes_at` as `TIME` in **Asia/Kolkata local time**, or `is_closed` for a closed day. A day cannot run past midnight (`opens_at < closes_at`). The business day remains the IST calendar day (AS-21), independent of opening hours. Holidays and special opening days are out of scope for the MVP.
- **Alternatives considered:** *21 columns on `branch`* (rigid, hard to read); *JSON* (no constraints); *UTC times* (wrong twice a year in zones with daylight saving; India has none, but local wall-clock times are what staff enter and see).
- **Consequences:** ✅ Simple, validated, enough for no-show cancellation and pickup deadlines. ⚠️ A branch open past midnight, or a one-off holiday, needs a later extension (exceptions table).

## ADR-047 – Who may manage whom (staff management authority)

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026; OQ-38, OQ-39, OQ-40, OQ-47, OQ-48 resolved)
- **Context:** FR-ADM-03 lets organization admins create and assign staff; FR-BR-38 lets branch managers manage staff of their own branch with "roles at or below BRANCH_STAFF". Privilege escalation through staff management must be impossible.
- **Decision:** Roles are ranked by `role.display_order` (SUPER_ADMIN 1 > ORG_ADMIN 2 > BRANCH_MANAGER 3 > BRANCH_STAFF 4). An actor may act on a target staff member only if **all** rules hold:
  1. **Never on yourself** through staff management: no changing your own role, branches, active state, lock or password (use "change own password").
  2. **Rank:** the target's current role **and** any new role must rank **strictly below** the actor's role, except that SUPER_ADMIN may also manage other SUPER_ADMINs (OQ-39).
  3. **Organization:** the target belongs to the actor's organization (SUPER_ADMIN: any organization).
  4. **Branch (BRANCH_MANAGER only):** the actor may manage only BRANCH_STAFF whose branch assignments are **all** among the manager's own branches, and may assign or unassign only the manager's own branches (OQ-40).
  5. **ORG_ADMIN accounts** are created and changed only by SUPER_ADMIN (OQ-38).
  6. **Last organization admin:** the last active ORG_ADMIN of an active organization cannot be deactivated or demoted (OQ-48). **Race-safe:** the service first locks the organization row (`SELECT … FROM organization WHERE id = ? FOR UPDATE`), then counts the active ORG_ADMINs and applies the change, all in **one transaction**. Two simultaneous deactivations of the last two admins are serialised on that row lock, so exactly one succeeds (concurrency test). Every operation that can reduce the number of active ORG_ADMINs (deactivate, demote) takes the same lock.
  7. **Role and branches fit together:** ORG_ADMIN has no branch assignments; BRANCH_MANAGER and BRANCH_STAFF have at least one active branch of the same organization; SUPER_ADMIN has no organization.
  Usernames are immutable after creation (OQ-47). Every management action is audited with before/after snapshots.
- **Alternatives considered:** *permission checks only* (cannot express "only roles below mine" or "only my branches"); *any admin may grant any role* (escalation risk); *managers may manage other managers* (a manager could lock out a peer).
- **Consequences:** ✅ No path to grant more power than you hold; one service (`StaffManagementPolicy`) implements all rules and is unit-tested exhaustively. ⚠️ Staff working in a manager's branch and another branch can only be managed by an ORG_ADMIN.

## ADR-048 – Branch access control: one service, one annotation, 404 outside the organization and 403 inside

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026; OQ-42 resolved)
- **Context:** BR-14 and NFR-15 require every branch-scoped operation to verify organization and branch access on the server; changing `branchId` or `organizationId` in a request must yield 403 or 404, never data.
- **Decision:**
  - **`BranchAccessApi`** (organization module root, published) answers "may the current staff user act in branch X?" from **current database data, never from token claims**: the caller's **organization must be active**, the branch's organization must equal the caller's organization, and the caller's **branch assignments are read from `staff_branch_assignment`**. Results may be cached **only for the duration of one request** (request-scoped bean); there is no longer-lived cache, so unassigning a branch, deactivating a branch or deactivating the organization takes effect **on the next request**. ORG_ADMIN may access every branch of the organization; BRANCH_MANAGER and BRANCH_STAFF only their assigned, **active** branches; SUPER_ADMIN has **no** access to branch-scoped business endpoints (it has no organization; support happens through platform endpoints, OQ-42). A request from a caller whose organization has become inactive is rejected with `403 ORGANIZATION_INACTIVE` (login and refresh are blocked as well, ADR-050).
  - Branch-scoped endpoints live under `/api/v1/branches/{branchId}/…` and carry one of two meta-annotations:
    - **`@RequiresBranchPermission("CODE")`** for **reads**: `@PreAuthorize("hasAuthority('CODE') and @branchAccess.canRead(#branchId)")`. ORG_ADMIN may read an **inactive** branch (history, reports); branch roles may not (they have no access to inactive branches).
    - **`@RequiresBranchWritePermission("CODE")`** for **writes**: `@PreAuthorize("hasAuthority('CODE') and @branchAccess.canWrite(#branchId)")`. Same access rules, and additionally the branch must be **active**; a write to an inactive branch is rejected with **`409 ORGANIZATION_BRANCH_INACTIVE`**.
    ArchUnit fails the build if a controller method has a `branchId` path variable without one of them; `POST`/`PUT`/`PATCH`/`DELETE` methods must use the write variant, except methods also marked **`@InactiveBranchAllowed`** (only "reactivate branch"). Both count as the "exactly one access annotation" of ADR-042.
  - **Why 409 for writes to an inactive branch:** the request itself is valid; the current *state* of the branch conflicts with it, and the conflict is resolved by changing that state (reactivation). That is the documented meaning of 409 in coding-conventions §5.4; 422 is reserved for requests that break a business rule regardless of state.
  - **Deactivated branches:** reads of their data stay allowed for ORG_ADMIN; writes are rejected (409); staff assigned only to that branch stay active but have no branch access (the admin staff list flags them with `hasActiveBranch = false`); deactivated branches are hidden from the branch switcher and from `GET /branches` unless `?active=false` or `?active=all` is requested.
  - **Status codes:** a branch that does not exist **or belongs to another organization → 404** (existence is not revealed, consistent with ADR-028); a branch of the caller's own organization that the caller is not assigned to, or that is inactive (for branch roles) → **403 `ORGANIZATION_BRANCH_ACCESS_DENIED`** (branches of one's own organization are not secret: every staff member sees the branch list). Resources *inside* a branch (for example batch 99 under branch 1) are always looked up by `id`, `branch_id` **and** `organization_id`; a mismatch is **404**.
  - Application services repeat the check (`BranchAccessApi.requireAccess(branchId)`) when they are called by other modules, so the rule does not depend on the HTTP layer alone.
- **Alternatives considered:** *always 404* (hides nothing new inside the organization and makes legitimate "not assigned" errors confusing for staff); *always 403* (reveals which branch IDs exist in other organizations); *branch list in the JWT* (stale until the next token; assignments change in 3.2 and must apply immediately).
- **Consequences:** ✅ One reviewed code path for BR-14, enforced by a build rule and covered by negative tests. ✅ Assignment changes apply on the next request. ⚠️ One extra indexed query per branch-scoped request (cacheable in Phase 4).
- **Amendment (owner decision, 3.2 slice 3, 07-Dec-2026; closes TD-21):**
  - **Enforcement point:** method security (`@PreAuthorize`) runs only after Spring MVC has read and validated the request body, so a caller without the permission could get `400` with field names. An **`AccessRuleInterceptor`** (`shared.security`, a `HandlerInterceptor`) now enforces the access annotation of every endpoint **before argument resolution and body validation**, in the fixed order authentication → permission (`@RequiresPermission`, `@RequiresBranchPermission`, `@RequiresBranchWritePermission`) → branch scope (the `{branchId}` URI template variable, with the 404 / 403 / 409 rules above). Method security stays as a **second layer**. The interceptor reaches the branch check through the `BranchScopeGuard` interface in `shared.security`, which `BranchAccessService` (bean `branchAccess`) implements, so `shared` does not depend on `organization`.
  - **Request-scoped cache:** kept in the current request's attributes (no scoped-proxy bean); interceptor and method security therefore share one set of queries per request.
  - **`@InactiveBranchAllowed`** goes with the **read** variant: "reactivate branch" is `@RequiresBranchPermission(ORGANIZATION_BRANCH_MANAGE)` + `@InactiveBranchAllowed`, so both layers allow it on an inactive branch. ArchUnit allows `@InactiveBranchAllowed` only on writing endpoints that use `@RequiresBranchPermission`.

## ADR-049 – Organization isolation in data access

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026)
- **Context:** NFR-34 makes every business table carry `organization_id`; NFR-15 forbids cross-organization access. A forgotten `WHERE organization_id = ?` is the classic multi-tenant bug.
- **Decision:**
  - The caller's organization always comes from the token (`AuthenticatedStaff.organizationId`), never from request input. SUPER_ADMIN acts on an organization only through `/api/v1/platform/organizations/{organizationId}/…` endpoints (or an explicit `organizationId` field where documented, for example creating staff).
  - Repositories of organization-owned entities extend Spring Data's plain `Repository` and **do not expose `findById`, `findAll`, `existsById` or `deleteById`**; every look-up takes `organizationId` (for example `findByIdAndOrganizationId`). An ArchUnit rule enforces this for entities implementing the marker interface `OrganizationOwned`.
  - Relations that must stay inside one organization use **composite foreign keys** `(organization_id, x_id)` → parent `(organization_id, id)`, so the database itself rejects, for example, assigning a staff member to another organization's branch.
- **Alternatives considered:** *Hibernate `@Filter` or `@TenantId`* (automatic, but easy to bypass with native queries and harder to see in code reviews; `@TenantId` also needs a tenant resolver for start-up jobs); *separate schema per organization* (heavy for one organization, AS-02).
- **Consequences:** ✅ Isolation visible in every repository signature, enforced by a build rule and by the database. ⚠️ Slightly longer repository method names.

## ADR-050 – Staff management lives in the organization module; auth publishes StaffAccountApi and two small SPIs

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026; builds on ADR-035 resolved)
- **Context:** Staff accounts belong to auth (ADR-035), branches and assignments to organization. The management rules (ADR-047) need both. Spring Modulith forbids dependency cycles.
- **Decision:**
  - The **organization** module owns `/api/v1/staff/…`, `StaffManagementService`, `StaffManagementPolicy` and `staff_branch_assignment`. It calls auth's published **`StaffAccountApi`** for account changes (create with temporary password, update profile, change role, deactivate/reactivate, unlock, reset password, list/revoke sessions). Auth revokes sessions itself on deactivation and role change (rule from 3.1).
  - Auth needs two things from organization without depending on it, so it publishes **service-provider interfaces** that organization implements: `PasswordBlockedWordsProvider` (branch names and codes, organization display name, read per check) and `StaffLoginEligibility` (login and refresh are refused while the staff member's organization is inactive).
  - Dependency direction is **organization → auth** only; ModularityTest proves it.
- **Alternatives considered:** *everything in auth* (auth would own branches, wrong module); *organization owns `staff_user`* (rejected in ADR-035); *events instead of SPIs* (asynchronous, but password checks and login need a synchronous answer).
- **Consequences:** ✅ No cycles; each module owns its tables. ⚠️ Staff lists combine two modules' data through the API (fine at 50 staff, AS-30).

## ADR-051 – Server-generated temporary passwords for new staff and admin resets

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026; OQ-41 resolved)
- **Context:** New staff need a first password; admins must be able to reset a forgotten password (FR-BR-38, TD-17). Staff passwords are never sent by email (no email for staff in the MVP).
- **Decision:** The server generates a **temporary password** with **`SecureRandom`**: **four words** drawn independently from the **EFF Large Wordlist** (7,776 entries; the 7,772 words of 3–9 lower-case letters are used, the four hyphenated entries are skipped because words are joined with hyphens; Electronic Frontier Foundation, CC BY 3.0 US, bundled as `auth/eff-large-wordlist.txt` with a notice) joined by hyphens, plus a hyphen and **two random digits**, for example `crumpet-lagoon-velvet-orbit-42`. **Entropy:** log2(7772⁴ × 100) = 4 × 12.92 + 6.64 ≈ **58.3 bits** (above the required ~50). **Length:** 18–42 ASCII characters, so always within 12–64 characters and 72 bytes. Every generated password is checked against the **full password policy** for that account (common list, username, blocked words incl. branch names, repetition, sequences, length and bytes); a rare failure is simply regenerated (at most 10 attempts, then an error), which lowers the entropy negligibly. A test generates 1,000 passwords and asserts all pass the policy. It is returned **once** in the response, shown once in the UI, never stored except as a BCrypt hash, never logged or audited. The account gets `is_password_change_required = true` and `temporary_password_expires_at = now + 72 h` (OQ-41); a login with an expired temporary password fails with the generic login error and is audited as `LOGIN_FAILED` with reason `TEMPORARY_PASSWORD_EXPIRED`. A reset also unlocks the account and revokes all its sessions.
- **Alternatives considered:** *admin types the temporary password* (weak, reused passwords; the admin knows it); *reset link by email* (no staff email channel in the MVP); *no expiry* (forgotten temporary passwords stay valid indefinitely).
- **Consequences:** ✅ Strong first passwords, one-time display, forced change. ⚠️ The admin must pass the password on verbally or in person; the UI warns that it is shown only once.

## ADR-052 – Development data from a dev-only Java seeder

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026; OQ-45; amends coding-conventions §4.6 resolved)
- **Context:** The owner needs one organization, the three branches and one user per role in development to try the access rules. Production must never contain this data. Coding-conventions §4.6 planned a Flyway location `db/devdata`.
- **Decision:** A **`DevDataSeeder`** (`@Profile("dev")` `ApplicationRunner` in the organization module's `infrastructure.devdata` package) creates the data **through the application services**, so domain rules, password hashing and audit all apply. It is idempotent (does nothing if the organization `Chennai Delights Bakery` exists). Dev users get the documented dev password and no forced change. A test proves the seeder bean does not exist outside the `dev` profile.
- **Alternatives considered:** *Flyway `db/devdata` SQL* (needs pre-computed BCrypt hashes in the repository, bypasses domain rules, and dev-only migration versions make a database unusable with other profiles); *manual setup in the UI* (slow, not repeatable).
- **Consequences:** ✅ Realistic data created by the same rules as production. ⚠️ Coding-conventions §4.6 is amended: development sample data comes from the dev seeder, not from `db/devdata`.
- **Implementation note (3.2 slice 5):** the seeded users get the dev password through auth's `DevelopmentPasswords` interface, whose only implementation is a `@Profile("dev")` bean (policy-checked, clears the forced change), so no other environment can set a known password. Usernames: `org.admin`, `tng.manager`, `tng.staff`, `ann.staff` (README). The seeder runs after the bootstrap admin runner (explicit `@Order`) and uses GSTIN `33AAACD5678E1ZS`.

## ADR-053 – `audit_log` stays without foreign keys

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026; closes TD-04; OQ-50 resolved)
- **Context:** TD-04 planned foreign keys from `audit_log.organization_id` and `branch_id`. Audit history must outlive any change elsewhere and is kept 8 years (NFR-31).
- **Decision:** **No foreign keys on `audit_log`.** Organizations and branches are never hard-deleted (they are deactivated), so the IDs remain valid anyway. The audit framework is called only from application services that have just loaded those entities, and ArchUnit/integration tests cover the scope values.
- **Alternatives considered:** *foreign keys* (protect against typos in IDs, but every audit insert would take a shared lock on the parent branch row, a hot row during billing (ADR-010 sequences), and any future archiving or data-retention deletion of parents would be blocked by history rows).
- **Consequences:** ✅ Append-only history independent of the rest of the schema; no lock coupling with branch rows. ⚠️ The database does not catch a wrong `branch_id` in an audit row; the application must.

## ADR-054 – Coverage thresholds enforced in the build

- **Status:** Accepted (3.2 design, accepted 07-Dec-2026; closes TD-07; OQ-51 resolved)
- **Context:** NFR-41 requires at least 70 % service-layer line coverage (90 % for allocation, billing, refunds and discounts). TD-07 noted that JaCoCo reported unit tests only. At the end of 3.1 combined coverage was about 92 % lines and 82 % branches (application layer about 99 %).
- **Decision:** Merge unit and integration coverage (`jacoco:merge`) and run `jacoco:check` in `verify`: **whole backend ≥ 80 % lines and ≥ 70 % branches; `..application..` packages ≥ 85 % lines**; generated MapStruct classes and `package-info` excluded. The 90 % rules for critical modules are added in those modules (3.5, 3.8, 3.12).
- **Alternatives considered:** *exactly the NFR (70 %)* (below today's level, so it would allow coverage to fall a long way unnoticed); *per-class minimums* (noisy for small classes).
- **Consequences:** ✅ Coverage cannot erode silently; CI fails with the uncovered packages listed. ⚠️ Thresholds may need a documented adjustment if a module is legitimately hard to test.

## ADR-055 – Catalog model: products, variants, HSN codes, allergens

- **Status:** Accepted (3.3 design, fast mode, 08-Dec-2026)
- **Context:** FR-ADM-04/05/06, OQ-08 (categories per organization), OQ-09 (variants from day one), OQ-19 (whole units), ADR-006 (rates per HSN code).
- **Decision:** New module **`catalog`** (depends on organization, auth, audit, shared). A **product** belongs to one organization category and one **HSN code**; all its **variants** share that HSN code ("each variant references an HSN code" through its product). Every sellable item is a **variant** with an organization-unique, immutable upper-case **SKU**; quantities are whole units. Food type `VEG`/`EGG`/`NON_VEG`, storage type `AMBIENT`/`CHILLED`/`FROZEN`, `default_shelf_life_hours` (1–8,760) and allergens (FSSAI list as codes in `product_allergen`) live on the product. GST rates live in `gst_rate` per HSN code (ADR-006); the rate is the total percentage, the CGST/SGST split is calculated at billing (3.8). HSN codes are organization data (each tenant's admin configures them). All tables are organization-owned with composite foreign keys (ADR-049).
- **Alternatives considered:** *HSN/rate per variant* (variants of one product never differ in tax; more data entry); *shelf life per variant* (not needed for bakery sizes; can be added as an optional override); *allergens as a comma string* (no validation).
- **Consequences:** ✅ One place per fact; rates change without touching products. ⚠️ A product whose variants needed different HSN codes would have to be split into two products.

## ADR-056 – Effective-dated prices, costs and GST rates: contiguous append-only timelines

- **Status:** Accepted (3.3 design, fast mode; OQ-52 owner decision)
- **Context:** ADR-006 and ADR-014 require history kept forever and point-in-time lookups; the owner requires no overlapping periods, concurrency safety and no back-dating.
- **Decision:**
  - Periods are **half-open** `[effective_from, effective_to)`, `effective_to NULL` = open-ended. Per parent (variant for price/cost, HSN code for rates) they form one **contiguous timeline**.
  - **Granularity:** prices and costs use **UTC instants** (`DATETIME(6)`), starting now or at a scheduled future time; GST rates use **IST dates** (`DATE`), today or later, and are looked up with the IST business date of the sale (ADR-005).
  - **Adding** a period: the service locks the parent row (`PESSIMISTIC_WRITE`, `SELECT … FOR UPDATE`), rejects a start before now/today (`422 CATALOG_EFFECTIVE_DATE_IN_PAST`, with 5 s clock tolerance for instants) or not after the latest period's start (`409 CATALOG_PERIOD_CONFLICT`), sets the latest period's `effective_to` to the new start and inserts the new open period, in one transaction.
  - **Cancelling:** only the last period, only before it starts; the previous period becomes open-ended again. Started periods are never edited or deleted.
  - **Database backstop:** unique `(parent, effective_from)` and `effective_to > effective_from`; a concurrency test proves no overlaps under parallel writes.
  - **Read the history with a locking read after the parent lock** (`findHistoryForUpdate`, `SELECT … FOR UPDATE`). Under MySQL's REPEATABLE READ a plain read returns the transaction's snapshot, taken at its first read (for example the organization check) *before* the lock wait, so it would miss a period committed by the transaction that held the lock (found by `PeriodConcurrencyIT` in 3.3 slice 2; optimistic locking had turned it into a spurious `409 SHARED_CONFLICT`).
- **Alternatives considered:** *exclusion constraints* (not available in MySQL); *triggers* (hidden logic, hard to test); *optimistic locking only* (two inserts do not conflict on a version); *dates for prices* (no immediate mid-day price change).
- **Consequences:** ✅ Overlap-free by construction, cheap point-in-time queries (`from <= t < to`). ⚠️ A wrongly entered started period can only be corrected by a newer period (history shows the correction).

## ADR-057 – Standard costs are confidential and served by separate endpoints only

- **Status:** Accepted (3.3 design, fast mode; OQ-53 owner decision)
- **Context:** Standard unit cost (FR-ADM-08) reveals margins; only ORG_ADMIN may see it.
- **Decision:** New permissions `CATALOG_COST_VIEW` / `CATALOG_COST_MANAGE` (ORG_ADMIN only). Cost data is returned **only** by `/variants/{variantId}/costs`; **no other response type has a cost field** (no conditional serialisation). A test checks every endpoint that returns variant data for every role and asserts no cost appears. The published `CatalogApi.standardCostAt` is server-side only. Cost audit rows contain amounts, so the audit viewer (3.15) must filter them by `CATALOG_COST_VIEW`.
- **Alternatives considered:** *nullable cost fields filled by role* (one forgotten check leaks data; `null` vs absent is easy to get wrong); *JSON views* (implicit, easy to misconfigure).
- **Consequences:** ✅ A leak would need a new endpoint, which the permission check and the test cover. ⚠️ The admin UI makes one extra request for costs.

## ADR-058 – A variant is offered at a branch only while it is sellable

- **Status:** Accepted (3.3 design, fast mode; OQ-55 owner decision)
- **Decision:** Switching a variant on for POS or online at a branch requires an active product and variant, a **current price** and a **current GST rate** for its HSN code (`409 CATALOG_VARIANT_NOT_SELLABLE` / `CATALOG_VARIANT_INACTIVE`). Because started periods cannot be removed (ADR-056), a sellable variant stays sellable until it is deactivated. `CatalogApi.isSoldAt` re-checks everything at the time of the sale.
- **Consequences:** ✅ The POS never lists an item it cannot bill. ⚠️ Setting up a product needs price and tax before branches can offer it.

## ADR-059 – Product images: JPEG/PNG only, re-encoded, random keys, public read by key

- **Status:** Accepted (3.3 design, fast mode; implements ADR-031)
- **Decision:** `shared.storage.FileStorage` (store, open, delete by key) with `LocalDiskFileStorage` (`bakeflow.storage.local.root`). Uploads: type **detected from the magic bytes** (JPEG `FF D8 FF`, PNG `89 50 4E 47 0D 0A 1A 0A`) — file name and declared type are ignored; ≤ 2 MB (multipart limit and service check); image dimensions read from the header before decoding, ≤ 4,000 × 4,000 px (decompression bombs); decoded and **re-encoded** with the JDK's ImageIO, which drops EXIF/GPS and any appended payload; stored under a **random 128-bit key** (`<32 hex>.jpg|png`); the original file name is never stored or used in paths. Keys are validated by a strict pattern and resolved paths must stay inside the storage root. **Reading** `GET /api/v1/product-images/{key}` is **public** (product photos are not secret and will appear on the storefront, 3.9; `<img>` tags cannot send bearer tokens) with `nosniff`, `inline` and long immutable caching. WebP is not accepted in the MVP (the JDK cannot decode it; a codec library would be a new dependency).
- **Consequences:** ✅ No user-controlled bytes or names are served as-is. ⚠️ Anyone with an image URL can fetch that image (acceptable for product photos).

## ADR-060 – Catalog read API for other modules; organization status and directory APIs

- **Status:** Accepted (3.3 design, fast mode)
- **Decision:** `catalog` publishes `CatalogApi` (`pricingAt`, `isSoldAt`, `variantInfo`, `standardCostAt`; catalog-api.md §9), always scoped by `organizationId`. `organization` publishes two small APIs used by catalog (and later modules): `OrganizationAccessApi.requireActive(organizationId)` (`404` unknown / `403 ORGANIZATION_INACTIVE`, from current data) and `OrganizationDirectoryApi` (find an organization by display name and list its branches; used by dev seeders and later reports). Catalog services receive the caller (`AuthenticatedStaff`) explicitly, so the dev seeder can call them without a security context.
- **Consequences:** ✅ No module reads another module's tables; dependency direction catalog → organization → auth.

## ADR-061 – Schema ready for branch price overrides, not implemented

- **Status:** Accepted (3.3 design, fast mode; OQ-07)
- **Decision:** `variant_price.branch_id` exists (nullable) but a check constraint keeps it `NULL` until branch overrides (FR-ADM-07, FR-BR-03) are built post-MVP. Lookups already take the branch into account in their signature (`pricingAt` callers pass the organization; branch-aware lookup will be added with the feature, falling back to the organization price).
- **Consequences:** ✅ No table redesign later; the override migration drops the check and widens the unique key.

## ADR-062 – Inventory batch model: quantity identity, statuses, fixed dates, server batch numbers

- **Status:** Accepted (3.4 design, fast mode; owner decisions OQ-56, OQ-57, OQ-59, OQ-60)
- **Context:** BR-01 – BR-03 and BR-13 need per-batch quantities that can never go negative or drift. AS-39 fixes whole units. Batch numbers appear on screens, labels and (from 3.8) invoice lines.
- **Decision:**
  1. `inventory_batch` belongs to one organization, branch and variant (composite foreign keys, ADR-049). Its quantities are `INT` columns: `qty_received` (> 0), `qty_available`, `qty_reserved`, `qty_sold`, `qty_wasted`, `qty_transferred_out` (all ≥ 0) and `qty_adjusted` (signed net of adjustments, 3.6). A database CHECK enforces the **quantity identity** `received + adjusted = available + reserved + sold + wasted + transferred_out`, so no write can lose or invent a unit. Expiry write-offs (3.6) count as `wasted`; the ledger type tells them apart.
  2. **Status:** `ACTIVE` (has stock), `DEPLETED` (available and reserved both 0, set automatically; a CHECK keeps a DEPLETED batch empty), `EXPIRED` (set by the 3.6 job, write-off pending), `BLOCKED` (manager block, FR-BR-34, later). Only `ACTIVE` batches are allocated, and expiry is always checked from `expires_at` too (ADR-013). Screens derive "expired" from `expires_at`, not only from the stored status.
  3. **Dates are fixed** (OQ-57): `manufactured_at` and `expires_at` are mandatory, `expires_at > manufactured_at`, and neither can be edited after creation. Mistakes are corrected through 3.6 adjustments or write-off plus a new receipt. For a **receipt**: the manufactured time may be up to 5 minutes in the future (clock skew) and at most **180 days** in the past; expiry defaults to manufactured time + the variant's default shelf life, must be in the future (already-expired goods cannot be received) and at most **2 years** after manufacture (catches typing mistakes such as 2062).
  4. **Batch numbers** are generated by the server (OQ-56): `<branch code>-<yyMMdd IST>-<4-digit daily sequence>`, for example `TNG-261208-0003`, unique per branch. The sequence lives in `inventory_batch_sequence (branch, IST date)` and is incremented with a single `INSERT … ON DUPLICATE KEY UPDATE last_number = LAST_INSERT_ID(last_number + 1)`. The row lock is held until commit, so two receipts never get the same number; a rolled-back receipt also rolls back its number. An optional **supplier lot** number is stored separately for bought-in goods.
  5. Receipts capture **no purchase cost** (OQ-59); valuation uses the catalog standard cost (ADR-057). Permissions (OQ-60): `INVENTORY_BATCH_VIEW` and `INVENTORY_STOCK_RECEIVE` for ORG_ADMIN, BRANCH_MANAGER and BRANCH_STAFF, branch roles only in their assigned active branches. SUPER_ADMIN has neither.
  6. `@Version` on the batch (ADR-008) protects updates made without a row lock. Quantity changes always happen under `SELECT … FOR UPDATE` and also increase the version.
- **Alternatives considered:** a single on-hand column plus derived values (sold and wasted figures would be lost); typed batch numbers (typos and duplicates at the counter); editable expiry (lets anyone extend a batch's life, a food-safety risk).
- **Consequences:** ✅ The database itself rejects lost units and negative stock. ⚠️ Each new movement kind must keep the identity; the per-row ledger check (ADR-063) catches mistakes in tests. ⚠️ At most 9,999 batches per branch per day (far above AS-30 volumes).

## ADR-063 – Stock movement ledger: one row per batch change with all deltas

- **Status:** Accepted (3.4 design, fast mode); refines ADR-015
- **Decision:**
  1. Every change to a batch's quantities writes **exactly one** `stock_movement` row for that batch **in the same transaction** (an operation touching three batches writes three rows). The batch update and ledger insert go through one domain method (`InventoryBatch.apply(MovementKind, qty)` returns the movement), so neither can happen without the other.
  2. A row stores the **signed delta of every quantity column** (`received_delta`, `available_delta`, `reserved_delta`, `sold_delta`, `wasted_delta`, `adjusted_delta`, `transferred_out_delta`), the positive `quantity`, the resulting `available_after` and `reserved_after`, the movement type, reference (`reference_type`, `reference_id`), actor and role (ADR-043), UTC time and correlation ID. A CHECK enforces the identity on every row's deltas, so the batch identity holds by construction.
  3. **Movement types** are distinct per business operation (BR, ADR-015): `RECEIPT_IN`, `PRODUCTION_IN` (3.7), `TRANSFER_IN` / `TRANSFER_OUT` (3.14), `RESERVE`, `RESERVATION_RELEASE`, `SALE_OUT` (counter, from available), `RESERVED_SALE_OUT` (online handover, from reserved), `ADJUSTMENT_IN` / `ADJUSTMENT_OUT` (3.6), `WASTAGE_OUT` (3.13), `EXPIRY_WRITE_OFF` (3.6). Each type has a fixed delta pattern defined in `MovementKind`.
  4. **Append-only:** the entity is `@Immutable` with no setters. The repository extends the bare Spring Data `Repository` and declares only `save` and reads. An ArchUnit rule fails the build if any repository of `StockMovement` declares `delete*`/`update*`/`remove*` methods or a `@Modifying` query, or if any `@Query` anywhere updates or deletes `stock_movement`. In production the application database user will lack UPDATE/DELETE on the table (NFR-30, deployment step; TD-27).
  5. **Reconciliation:** for every batch, the sum of each delta column equals the batch's quantity column, and the last row's `available_after`/`reserved_after` equal the current values. A shared test assertion runs this after every inventory integration test. A scheduled production check is SG-12 (pending owner review).
- **Consequences:** ✅ Any batch figure can be explained row by row; drift is detectable with one query. ⚠️ Seven small integer columns per row (cheap), and the ledger grows fast (ADR-015 already plans archiving).

## ADR-064 – Batch lock order by primary key, and deadlock retry at the outermost boundary

- **Status:** Accepted (3.5 design, fast mode; revised by the owner 08-Dec-2026 after RandomisedInventoryIT found deadlocks); confirms ADR-008 point 3
- **Context:** A first design locked a variant's batches in FEFO order with a range query and released reservations in "variant, expiry, ID" order. The randomised concurrency test found three real deadlocks: an `id IN (…)` locking read locks in primary-key order; a lock through the unique `(organization_id, id)` index collides with the shared foreign-key locks of ledger inserts; a `FOR SHARE` range read of allocation items blocks inserts of concurrent allocations. Lock order must not depend on the optimizer's index choice.
- **Decision:**
  1. **One global lock order:** every path that changes batch quantities (allocation, release, consume, expiry job; receipts only insert new batches and lock none) locks batch rows **only by primary key** (`SELECT … WHERE id = ? FOR UPDATE`, organization checked after locking) and **in ascending batch ID order**. FEFO decides *which* batches to take, never the locking order.
  2. **Allocation steps:** (a) a non-locking read of candidate batch IDs for all requested variants (`ACTIVE`, `qty_available > 0`, `expires_at > limit`); (b) lock them by primary key in ascending ID order; (c) re-validate status, branch, variant, expiry and quantity after locking; (d) apply FEFO in memory (expiry, then ID). A batch received between (a) and (b) may be skipped by that allocation. This is correct, only slightly sub-optimal.
  3. **All inserts after all batch locks:** the allocation header (idempotent `INSERT IGNORE`), allocation items and ledger rows are written only once every batch lock is held. Release and consume read the allocation's items **without** a lock and compare their sum with `stock_allocation.total_quantity`, read under the header's row lock. A stale snapshot therefore fails loudly instead of releasing only part of the units. Replays read header and items with `FOR SHARE`; this is safe because every writer holds all its batch locks before it inserts.
  4. **Sellability is checked twice** (ADR-013): in the candidate read and again after locking. `limit` is `now` for COUNTER and `now + organization online cut-off` for ONLINE (AS-27), from the application clock.
  5. **Deadlock retry by design** (`shared.transaction.TransactionRetry`, NFR-27): the whole transaction is retried up to **3 times** with a short random backoff (10–50 ms × attempt), only on MySQL **1213** (deadlock) or **1205** (lock-wait timeout), and only at the **outermost** transactional boundary. Inside an active transaction the work joins it and the caller's boundary decides. A failed attempt is rolled back completely and inventory operations are idempotent per reference, so a retry is safe. Every retry is logged with the correlation ID and counted in the metric `bakeflow.transaction.retries` (tags `operation`, `reason`). Inventory writes (`allocate`, `release`, `consumeReservation`, `extendReservation`, the expiry job, stock receipt) use it; billing (3.8) and orders (3.10) wrap their own command transactions the same way.
- **Consequences:** ✅ No lock cycles between inventory operations: 20 random seeds of mixed parallel operations ran with 0 deadlocks and 0 retries; a forced deadlock is proven to be retried and to succeed. ⚠️ An allocation locks each candidate batch with one statement (a handful per request at bakery volumes). ⚠️ When `InventoryApi` joins a caller's transaction, that caller must retry (TransactionRetry), since the inner call cannot.

## ADR-065 – InventoryApi: allocation, idempotency per reference, reservations

- **Status:** Accepted (3.5 design, fast mode; owner decision OQ-58)
- **Decision:**
  1. `com.bakeflow.inventory.InventoryApi` is the only way other modules change stock for sales. Writes run through `TransactionRetry` (a new transaction with deadlock retry, or the caller's transaction when one is active, ADR-064): `allocate`, `release`, `consumeReservation`, `extendReservation`, `findAllocation`, `sellableQuantity`.
  2. `allocate(organization, branch, purpose, reference, lines)`: **COUNTER** sells immediately (available → sold, `SALE_OUT`), because a POS bill is created in one transaction (3.8). **ONLINE** reserves (available → reserved, `RESERVE`) for `organization_setting.checkout_reservation_minutes` (AS-13). The result lists, per request line, the batches and quantities taken (needed to split invoice lines, OQ-15/AS-56).
  3. **All-or-nothing:** every line is planned first; if any line is short, nothing is written and `409 INVENTORY_INSUFFICIENT_STOCK` lists, per line, the requested and the sellable quantity (`errors[]` in the HTTP form, `InsufficientStockException.shortages()` in Java).
  4. **Idempotent per reference** (ADR-011 at module level): `stock_allocation` has a unique `(organization_id, reference_type, reference_id)`. A plain look-up of the reference comes first (replay shortcut); otherwise the header is inserted with `INSERT IGNORE` once all batch locks are held (ADR-064). A concurrent duplicate waits on the first transaction's row lock and, once that commits, finds the row. The original result is then returned (`replayed = true`) without allocating again; the same reference with different lines or purpose → `422 INVENTORY_REFERENCE_REUSED`. The request is compared by a SHA-256 of its canonical form (`request_hash`). A rolled-back allocation leaves no header, so a retry runs normally. The HTTP `Idempotency-Key` store for client retries still comes with 3.8 (ADR-011 amendment).
  5. **Reservations** (ONLINE allocations) have status `RESERVED → RELEASED | CONSUMED` and an `expires_at`:
     - `release(reference, reason)` puts reserved units back to available (`RESERVATION_RELEASE`, BR-10). Units of an expired batch also go back to `available` but stay unsellable, because allocation filters by expiry; 3.6 writes them off. Releasing twice is a no-op that returns the current state.
     - `consumeReservation(reference)` turns reserved into sold (`RESERVED_SALE_OUT`, AS-14). It needs status `RESERVED` and `expires_at > now` (**strict, OQ-58**: no grace period). Every reserved batch must still be unexpired at that moment (BR-05). Otherwise `409 INVENTORY_RESERVATION_EXPIRED`, `INVENTORY_RESERVATION_NOT_ACTIVE` or `INVENTORY_BATCH_EXPIRED`, and the order flow (3.10) makes a fresh reservation or refunds (ADR-012).
     - `extendReservation(reference, until)` (after payment, AS-38) needs an active, unexpired reservation and only moves the expiry later.
     - **Expired reservations are released by a job** every minute (NFR-07), each in its own transaction, as actor `SYSTEM` with reason `EXPIRED`. It is switched off in tests (`bakeflow.jobs.enabled=false`) and tested by calling it directly.
  6. Callers (3.8, 3.10) check sellability and pricing through `CatalogApi` before allocating; inventory decides only stock and expiry.
- **Consequences:** ✅ Retries never double-allocate; reservations never strand stock for more than about a minute after expiry. ⚠️ `INSERT IGNORE` hides other errors on that one statement; the header insert therefore validates every column first, and foreign keys are checked by explicit look-ups before it.

## ADR-066 – Stock adjustments: reasons, approval thresholds, confidential value

- **Status:** Accepted (3.6 design, fast mode; owner decisions OQ-61, OQ-62, OQ-66, OQ-68)
- **Context:** FR-BR-11, AS-54, OQ-13/OQ-23: corrections of a batch's quantity, with approval above 5 units or ₹500 at standard cost; no self-approval; every adjustment audited. Standard costs are confidential (ADR-057). Damage and spoilage are wastage (3.13), never adjustments (BR).
- **Decision:**
  1. One `stock_adjustment` row per request: batch, direction `INCREASE`/`DECREASE`, quantity 1 – 10,000, reason, mandatory comment (3 – 500 characters). **Reasons (OQ-61):** `COUNT_CORRECTION` (±), `FOUND_STOCK` (+ only), `RECEIPT_CORRECTION` (±), `QUALITY_HOLD` (− only), `OTHER` (±). A database CHECK ties reason and direction.
  2. **Approval needed** when quantity **>** `adjustment_approval_qty_threshold` **or** value **>** `adjustment_approval_value_threshold`, where value = quantity × standard unit cost in force at request time (`CatalogApi.standardCostAt`, `BigDecimal`, 2 decimals). **No standard cost → approval always needed (OQ-66).** Boundaries: 5 units and exactly ₹500.00 apply immediately; 6 units or ₹500.01 wait.
  3. **Statuses:** `APPLIED` (immediately or after approval), `PENDING`, `REJECTED`, `CANCELLED` (by the creator while pending), `EXPIRED` (pending for **48 hours**, OQ-62; a job marks it). Approvers: BRANCH_MANAGER of the branch and ORG_ADMIN (`INVENTORY_ADJUSTMENT_APPROVE`), **never the creator** (`403 INVENTORY_SELF_APPROVAL`). Rejection needs a comment.
  4. **Only unexpired batches** can be adjusted (OQ-68, `409 INVENTORY_BATCH_EXPIRED`); expired stock leaves only through the expiry write-off (ADR-067). Blocked batches may be adjusted (counting is still possible).
  5. **Applying** (immediately or at approval) follows ADR-064: the adjustment row is locked first (approval), then the batch by primary key; quantities are re-validated under the lock: a decrease larger than the current available quantity → `409 INVENTORY_ADJUSTMENT_EXCEEDS_STOCK` ("Only N units are available now"), nothing changes. One `ADJUSTMENT_IN`/`ADJUSTMENT_OUT` ledger row with reference `STOCK_ADJUSTMENT`/`<id>`. Runs through `TransactionRetry`. Allocation never locks adjustment rows, so the order adjustment → batch cannot form a cycle with allocation's batch-only locks.
  6. **Confidentiality:** the stored `unit_cost` and `value_at_cost` and the approval reason (`QUANTITY`, `VALUE`, `NO_COST`; the last two reveal cost information) appear in responses **only for callers with `CATALOG_COST_VIEW`**; everyone else sees `requiresApproval` only. Audit snapshots contain quantities, reason and status, never cost or value.
  7. Audit actions: `STOCK_ADJUSTMENT_APPLIED`, `STOCK_ADJUSTMENT_REQUESTED`, `STOCK_ADJUSTMENT_APPROVED`, `STOCK_ADJUSTMENT_REJECTED`, `STOCK_ADJUSTMENT_CANCELLED`, `STOCK_ADJUSTMENT_EXPIRED`.
- **Consequences:** ✅ Small corrections are instant, large ones need a second person, and nobody learns costs from the screen. ⚠️ A pending decrease does not hold stock; approval re-checks it.

## ADR-067 – Expiry handling: status job, write-off records, batch block

- **Status:** Accepted (3.6 design, fast mode; owner decisions OQ-64, OQ-67)
- **Decision:**
  1. **Expiry status job** every 5 minutes (AS-28, NFR-07) under ShedLock: reads IDs of `ACTIVE` batches with `expires_at <= now` (no lock), then, in chunks of 100 per transaction (with `TransactionRetry`), locks each by primary key in ascending ID order and sets `EXPIRED` if still `ACTIVE` and expired. No ledger row (no quantity changes), no audit row (system status). Idempotent; never touches unexpired, blocked or depleted batches. Allocation never relied on it (ADR-013).
  2. **Expiry write-off** (`POST …/inventory/expiry-write-offs` with the selected batch IDs): for each batch, under the ADR-064 lock order, re-checks `expires_at <= now` and `qty_available > 0` (else `409 INVENTORY_BATCH_NOT_EXPIRED` / nothing to write off), then moves **all available units** to wasted with one `EXPIRY_WRITE_OFF` ledger row. Each written-off batch gets an insert-only **`expiry_write_off`** row (organization, branch, batch, variant, quantity, actor, time); the ledger row references it (`EXPIRY_WRITE_OFF`/`<id>`). Module 3.13 will attach reasons and cost reporting by referencing these rows, without changing them or the ledger. Reserved units of an expired batch stay reserved until released (job or order flow); after release they are available and the next write-off covers them, so stock released from reservations is never stranded (3.5 note). **Who:** BRANCH_STAFF, BRANCH_MANAGER, ORG_ADMIN (`INVENTORY_EXPIRY_WRITE_OFF`, OQ-64). Audit `EXPIRED_STOCK_WRITTEN_OFF` (batch, quantity; no value). A batch emptied this way becomes `DEPLETED`.
  3. **Block / unblock** (FR-BR-34, OQ-67): BRANCH_MANAGER and ORG_ADMIN (`INVENTORY_BATCH_BLOCK`), with a mandatory reason, audited (`BATCH_BLOCKED`, `BATCH_UNBLOCKED`). Blocking needs a batch with stock; `BLOCKED` batches are never allocated (ADR-064 filter), a reservation on a blocked batch cannot be consumed (`409 INVENTORY_BATCH_BLOCKED`) but can be released; unblocking returns `ACTIVE` (or `DEPLETED` if empty). The expiry job leaves blocked batches alone; expired blocked stock is still written off by the write-off.
- **Consequences:** ✅ Stored status follows reality within 5 minutes; write-offs are explicit, attributable and ready for wastage reporting. ⚠️ Write-off is manual: stock stays "expired, not written off" (and alerted) until someone records it.

## ADR-068 – Inventory alerts computed on read

- **Status:** Accepted (3.6 design, fast mode; owner decision OQ-63)
- **Decision:** `GET …/inventory/alerts` computes, from current data: **near-expiry** batches (unexpired, with stock, expiring within `organization_setting.near_expiry_hours`, new setting, **default 4**, range 1 – 72), **expired, not written off** (with stock, `expires_at <= now`), **low stock** (variants switched on at the branch with a low-stock threshold > 0 whose sellable quantity is below it; variants without any batch included), **blocked** batches with stock, and **pending adjustments** (all of the branch for approvers, own for others). `GET …/inventory/alerts/summary` returns only counts for the header badge (polled every 60 seconds by the UI). Nothing is stored; persisted notifications come in 3.15. No cost or value in any alert.
- **Consequences:** ✅ Always correct, no extra tables or jobs. ⚠️ A few small queries per poll per open screen (fine at AS-30 volumes).

## ADR-069 – Scheduled jobs and housekeeping

- **Status:** Accepted (3.6 design, fast mode; owner decision OQ-65); details ADR-025
- **Decision:** every job is a `@Scheduled` method under `@SchedulerLock`, idempotent, running as actor `SYSTEM`, and delegating to an application service that tests call directly:

| Job (lock name) | Schedule | lockAtMostFor / lockAtLeastFor | Work |
|-----------------|----------|-------------------------------|------|
| `inventory.reservation-release` | every 1 min | 5 min / 10 s | Release expired reservations (ADR-065) |
| `inventory.batch-expiry` | every 5 min | 10 min / 30 s | Mark expired batches (ADR-067) |
| `inventory.adjustment-expiry` | every 15 min | 10 min / 30 s | Expire adjustments pending for 48 h (ADR-066) |
| `auth.session-purge` | daily 03:30 IST | 30 min / 1 min | Delete staff sessions and their refresh tokens **30 days** after expiry or revocation (OQ-65, TD-14), in chunks of 500 |

- **Scheduling switch:** `@EnableScheduling` comes only from `shared.config.SchedulingConfig` (off with `bakeflow.jobs.enabled=false`). Spring Modulith's unused *moments* auto-configuration also enables scheduling by default; it is excluded in `application.yml` (found in 3.6, when the job lock showed scheduled runs inside tests). `SchedulerLockIT` proves no scheduler exists in tests and `SchedulingConfigTest` that it does by default. Tests that touch ShedLock rows expire them (`lock_until` in the past) instead of deleting them, because ShedLock only updates rows it has created once.
- **Consequences:** ✅ Safe with several instances; personal session data (IP, browser) is not kept longer than 30 days after a session ends.

---

## How to Add a New ADR

1. Copy the structure of an existing ADR and use the next number (ADR-016 …).
2. Set **Status: Proposed** and discuss it.
3. When agreed, change it to **Accepted** and add it to the index.
4. To change an earlier decision, write a new ADR and mark the old one `Superseded by ADR-xxx`. Never delete ADRs.

**Expected upcoming ADRs:** async event mechanism details (Phase 4), hosting platform (step 1.7).
