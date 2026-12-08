# BakeFlow – Catalog API (categories, products, variants, tax, prices, costs, availability, images)

> **Module:** 3.3 `catalog` · **Status:** Implemented 08-Dec-2026 (3.3) · **Requirements:** FR-ADM-04, 05, 06, 08; FR-BR-01, 02; BR-07 · **Decisions:** ADR-004, ADR-006, ADR-014, ADR-031, ADR-055 – ADR-061 · **Schema:** [data-dictionary §6](../03-database-design/data-dictionary.md#6-module-catalog-33) · **Error format:** [error-response-format.md](error-response-format.md)

## Table of Contents

1. [Overview](#1-overview)
2. [Common Rules](#2-common-rules)
3. [Categories](#3-categories)
4. [HSN Codes and GST Rates](#4-hsn-codes-and-gst-rates)
5. [Products and Variants](#5-products-and-variants)
6. [Prices and Standard Costs](#6-prices-and-standard-costs)
7. [Branch Catalog (Availability)](#7-branch-catalog-availability)
8. [Product Images](#8-product-images)
9. [Published Read API for Other Modules](#9-published-read-api-for-other-modules)
10. [Error Codes](#10-error-codes)
11. [Audit](#11-audit)

---

## 1. Overview

| Method | URL (prefix `/api/v1`) | Access annotation · permission |
|--------|------------------------|--------------------------------|
| `GET` | `/categories` | `@RequiresPermission(CATALOG_VIEW)` |
| `POST` | `/categories` | `CATALOG_MANAGE` |
| `GET` / `PUT` | `/categories/{categoryId}` | `CATALOG_VIEW` / `CATALOG_MANAGE` |
| `POST` | `/categories/{categoryId}/deactivate` · `/reactivate` | `CATALOG_MANAGE` |
| `PUT` | `/categories/order` | `CATALOG_MANAGE` |
| `GET` / `POST` | `/hsn-codes` | `CATALOG_VIEW` / `CATALOG_TAX_MANAGE` |
| `GET` / `PUT` | `/hsn-codes/{hsnCodeId}` | `CATALOG_VIEW` / `CATALOG_TAX_MANAGE` |
| `POST` | `/hsn-codes/{hsnCodeId}/gst-rates` | `CATALOG_TAX_MANAGE` |
| `DELETE` | `/hsn-codes/{hsnCodeId}/gst-rates/{rateId}` | `CATALOG_TAX_MANAGE` (scheduled rate only) |
| `GET` / `POST` | `/products` | `CATALOG_VIEW` / `CATALOG_MANAGE` |
| `GET` / `PUT` | `/products/{productId}` | `CATALOG_VIEW` / `CATALOG_MANAGE` |
| `POST` | `/products/{productId}/deactivate` · `/reactivate` | `CATALOG_MANAGE` |
| `POST` | `/products/{productId}/variants` | `CATALOG_MANAGE` |
| `GET` / `PUT` | `/variants/{variantId}` | `CATALOG_VIEW` / `CATALOG_MANAGE` |
| `POST` | `/variants/{variantId}/deactivate` · `/reactivate` | `CATALOG_MANAGE` |
| `GET` / `POST` | `/variants/{variantId}/prices` | `CATALOG_VIEW` / `CATALOG_PRICE_MANAGE` |
| `DELETE` | `/variants/{variantId}/prices/{priceId}` | `CATALOG_PRICE_MANAGE` (scheduled price only) |
| `GET` / `POST` | `/variants/{variantId}/costs` | `CATALOG_COST_VIEW` / `CATALOG_COST_MANAGE` |
| `DELETE` | `/variants/{variantId}/costs/{costId}` | `CATALOG_COST_MANAGE` (scheduled cost only) |
| `GET` | `/branches/{branchId}/catalog` | `@RequiresBranchPermission(CATALOG_AVAILABILITY_VIEW)` |
| `PUT` | `/branches/{branchId}/catalog/variants/{variantId}` | `@RequiresBranchWritePermission(CATALOG_AVAILABILITY_MANAGE)` |
| `POST` | `/products/{productId}/images` | `CATALOG_MANAGE` (multipart) |
| `DELETE` | `/products/{productId}/images/{imageId}` | `CATALOG_MANAGE` |
| `GET` | `/product-images/{imageKey}` | `@PublicEndpoint` (random key, ADR-059) |

## 2. Common Rules

- **Organization** from the access token (ADR-049); IDs of another organization → `404`; caller's organization inactive → `403 ORGANIZATION_INACTIVE`; SUPER_ADMIN has no catalog permissions.
- **Access rules before the body is read** (TD-21): a caller without the permission gets `403`, never field errors.
- **Money** as decimal strings with two decimals (`"180.00"`); prices `> 0` (paise allowed, OQ-54), costs `>= 0`; GST rates `"5.00"` (percent).
- **Optimistic locking** (`version`) on categories, HSN codes, products, variants and availability; stale → `409 SHARED_CONFLICT`.
- **Effective periods** (ADR-056): history is never edited. A new price/cost starts **now or later** (instant, `effectiveFrom` optional = now); a new GST rate starts **today or later** (IST date). The new period must start after the latest one, which it closes. Only the **last** period can be cancelled, and only **before it starts**.
- **Costs are confidential** (ADR-057): no response other than `/variants/{variantId}/costs` contains cost data.
- Lists of products are paged (`?page&size&sort=name,asc`); categories, HSN codes, variants of a product and price/cost history are unpaged (small, AS-30).

## 3. Categories

`CategoryResponse`: `{ "id", "name", "description", "displayOrder", "active", "productCount", "version", "createdAt", "updatedAt" }`. `GET /categories?active=true|false|all` (default `all`), sorted by `displayOrder`, then name.

- `POST /categories` `{ "name": "Cakes", "description": null }` → `201`; new categories go to the end of the order. Duplicate name (case-insensitive) → `409 CATALOG_CATEGORY_NAME_TAKEN`.
- `PUT /categories/{id}` `{ "name", "description", "version" }`.
- `PUT /categories/order` `{ "categoryIds": [3, 1, 2] }`: must list **every** category of the organization exactly once (`400` otherwise); sets `displayOrder` 0, 1, 2 …
- Deactivate / reactivate `{ "version" }`. A deactivated category keeps its products (they stay sellable); it cannot receive new products (`409 CATALOG_CATEGORY_INACTIVE`).

## 4. HSN Codes and GST Rates

`HsnCodeResponse`: `{ "id", "code", "description", "currentRate": GstRateResponse|null, "rates": [GstRateResponse…], "version", … }`; `GstRateResponse`: `{ "id", "rate": "5.00", "effectiveFrom": "2026-12-09", "effectiveTo": null, "status": "CURRENT|SCHEDULED|PAST" }`. Rates newest first.

- `POST /hsn-codes` `{ "code": "1905", "description": "…", "rate": "5.00", "effectiveFrom": "2026-12-08" }` (first rate required; `effectiveFrom` ≥ today IST). Duplicate code → `409 CATALOG_HSN_CODE_TAKEN`. Codes are immutable; `PUT` changes the description only.
- `POST /hsn-codes/{id}/gst-rates` `{ "rate": "12.00", "effectiveFrom": "2027-04-01" }`: closes the previous period. `effectiveFrom` before today IST → `422 CATALOG_EFFECTIVE_DATE_IN_PAST`; not after the latest period's start → `409 CATALOG_PERIOD_CONFLICT`.
- `DELETE /hsn-codes/{id}/gst-rates/{rateId}`: only the last rate and only while `effectiveFrom` > today IST; otherwise `409 CATALOG_PERIOD_NOT_CANCELLABLE`. `204`.

## 5. Products and Variants

`ProductResponse`: `{ "id", "name", "description", "category": {id, name}, "hsnCode": {id, code}, "foodType": "VEG|EGG|NON_VEG", "storageType": "AMBIENT|CHILLED|FROZEN", "defaultShelfLifeHours": 48, "allergens": ["GLUTEN","MILK"], "active", "variants": [VariantResponse…], "images": [ImageResponse…], "version", … }`.
`VariantResponse`: `{ "id", "productId", "sku", "name", "displayOrder", "active", "currentPrice": PriceResponse|null, "nextPrice": PriceResponse|null, "version", … }` — **never any cost field**.
`ProductSummaryResponse` (lists): `id`, `name`, `category`, `foodType`, `active`, `variantCount`, `mainImageUrl`.

- `GET /products?categoryId&active&q&page&size&sort` (sort: `name`, `createdAt`).
- `POST /products` `{ "name", "description", "categoryId", "hsnCodeId", "foodType", "storageType", "defaultShelfLifeHours", "allergens": [], "variants": [{ "sku": "CAKE-BF-500", "name": "500 g" }, …] }` — at least one variant (AS-51). SKU upper case `^[A-Z0-9][A-Z0-9-]{1,39}$`, unique in the organization (`409 CATALOG_SKU_TAKEN`), immutable. Name taken → `409 CATALOG_PRODUCT_NAME_TAKEN`. Inactive category → `409 CATALOG_CATEGORY_INACTIVE`. Prices are set separately (§6).
- `PUT /products/{id}`: all product fields except variants, plus `version`.
- `POST /products/{id}/variants` `{ "sku", "name" }`; `PUT /variants/{id}` `{ "name", "displayOrder", "version" }` (no `sku`: `400` "cannot be changed").
- Deactivating a product or variant does not delete history; a deactivated variant is not sold anywhere (read API) but its availability rows are kept.

## 6. Prices and Standard Costs

`PriceResponse` / `CostResponse`: `{ "id", "amount": "180.00", "effectiveFrom": "2026-12-08T05:30:00Z", "effectiveTo": null, "status": "CURRENT|SCHEDULED|PAST" }`.

- `GET /variants/{id}/prices`: full history, newest first (all catalog viewers).
- `POST /variants/{id}/prices` `{ "amount": "180.00", "effectiveFrom": null }` (`null` = now; a future instant schedules it). Back-dating → `422 CATALOG_EFFECTIVE_DATE_IN_PAST` (a few seconds of clock tolerance are allowed); not after the latest start → `409 CATALOG_PERIOD_CONFLICT`. `201`.
- `DELETE /variants/{id}/prices/{priceId}`: scheduled last price only (`409 CATALOG_PERIOD_NOT_CANCELLABLE` otherwise). Cannot remove the current price.
- Costs: same shape and rules on `/variants/{id}/costs`, `amount >= 0`; **403 for every role without `CATALOG_COST_VIEW`/`CATALOG_COST_MANAGE`** (ORG_ADMIN only, OQ-53).
- Prices are never changed by discounts (ADR-014, 3.12).

## 7. Branch Catalog (Availability)

`GET /branches/{branchId}/catalog?availableOnly=false` → `[BranchCatalogItemResponse]`: `{ "variantId", "sku", "productId", "productName", "variantName", "categoryId", "categoryName", "foodType", "defaultShelfLifeHours", "currentPrice", "sellable", "availablePos", "availableOnline", "lowStockThreshold", "version" }` for every **active** variant of active products, sorted by category order, product, variant. `sellable` = has a current price and its HSN code has a current GST rate. Branch roles see only their assigned active branches (ADR-048).

`PUT /branches/{branchId}/catalog/variants/{variantId}` `{ "availablePos": true, "availableOnline": false, "lowStockThreshold": 5, "version": null }` (`version` `null` for the first setting, then the row version). Turning on POS or online availability for a variant **without a current price or current GST rate** → `409 CATALOG_VARIANT_NOT_SELLABLE` (owner decision OQ-55). Inactive variant/product → `409 CATALOG_VARIANT_INACTIVE`. Permission: ORG_ADMIN (all branches) and BRANCH_MANAGER (own active branches).

## 8. Product Images

- `POST /products/{id}/images` (`multipart/form-data`, field `file`): JPEG or PNG **detected from the file content** (the name and declared type are ignored), at most **2 MB** and **4,000 × 4,000 px**; re-encoded on the server (strips EXIF/GPS and other metadata); stored under a random key. At most 5 images per product. Errors: `400 CATALOG_IMAGE_INVALID` (not a JPEG/PNG, corrupt, too many pixels), `413 SHARED_PAYLOAD_TOO_LARGE`, `409 CATALOG_IMAGE_LIMIT`. `201 ImageResponse` `{ "id", "url": "/api/v1/product-images/5f0c….jpg", "contentType", "width", "height", "displayOrder" }`.
- `DELETE /products/{id}/images/{imageId}` → `204` (file removed).
- `GET /product-images/{imageKey}`: public (images will be shown on the storefront, 3.9); key must match `^[0-9a-f]{32}\.(jpg|png)$` (anything else, including `../`, → `404`). Headers: stored `Content-Type`, `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `Cache-Control: public, max-age=31536000, immutable`.

## 9. Published Read API for Other Modules

`com.bakeflow.catalog.CatalogApi` (module root):

| Method | Returns | Used by |
|--------|---------|---------|
| `pricingAt(organizationId, variantId, Instant at)` | `Optional<VariantPricing>`: SKU, names, GST-inclusive `unitPrice` at `at`, `gstRate` and `hsnCode` in force on the **IST date** of `at`, `active` | billing (3.8), orders (3.10) |
| `isSoldAt(organizationId, branchId, variantId, SalesChannel)` | `boolean`: active variant/product, availability row on for the channel, sellable at that moment | POS (3.8), storefront (3.9) |
| `variantInfo(organizationId, variantId)` | `Optional<VariantInfo>`: `defaultShelfLifeHours`, `storageType`, `foodType`, names, `active` | inventory (3.4), production (3.7) |
| `variantInfos(organizationId, Collection<Long> variantIds)` | `Map<Long, VariantInfo>` (unknown IDs left out): one look-up for lists | inventory views (3.4) |
| `availableVariantIds(organizationId, branchId)` | `List<Long>`: variants switched on at the branch for POS or online (flags only) | inventory dev seeder (3.4), POS (3.8) |
| `lowStockThresholds(organizationId, branchId)` | `Map<Long, Integer>`: thresholds > 0 of switched-on variants | inventory alerts (3.6) |
| `standardCostAt(organizationId, variantId, Instant at)` | `Optional<BigDecimal>` | wastage (3.13), margins (3.12) |

## 10. Error Codes

| Code | HTTP | When |
|------|------|------|
| `CATALOG_CATEGORY_NAME_TAKEN` | 409 | Category name already used |
| `CATALOG_CATEGORY_INACTIVE` | 409 | New product in an inactive category |
| `CATALOG_HSN_CODE_TAKEN` | 409 | HSN code already defined |
| `CATALOG_PRODUCT_NAME_TAKEN` | 409 | Product name already used |
| `CATALOG_SKU_TAKEN` | 409 | SKU already used in the organization |
| `CATALOG_EFFECTIVE_DATE_IN_PAST` | 422 | Back-dated price, cost or GST rate (OQ-52) |
| `CATALOG_PERIOD_CONFLICT` | 409 | New period does not start after the latest one |
| `CATALOG_PERIOD_NOT_CANCELLABLE` | 409 | Cancelling a started period or one that is not the last |
| `CATALOG_VARIANT_NOT_SELLABLE` | 409 | Availability without current price or GST rate (OQ-55) |
| `CATALOG_VARIANT_INACTIVE` | 409 | Availability for an inactive variant or product |
| `CATALOG_IMAGE_INVALID` | 400 | Not a valid JPEG/PNG, or too many pixels |
| `CATALOG_IMAGE_LIMIT` | 409 | More than 5 images |
| `SHARED_PAYLOAD_TOO_LARGE` | 413 | Upload larger than 2 MB |

## 11. Audit

Every change is audited with before/after of the changed fields (ADR-043 actor, scope = organization, plus branch for availability): `CATEGORY_CREATED`, `CATEGORY_UPDATED`, `CATEGORY_DEACTIVATED`, `CATEGORY_REACTIVATED`, `CATEGORIES_REORDERED`, `HSN_CODE_CREATED`, `HSN_CODE_UPDATED`, `GST_RATE_SCHEDULED`, `GST_RATE_CANCELLED`, `PRODUCT_CREATED`, `PRODUCT_UPDATED`, `PRODUCT_DEACTIVATED`, `PRODUCT_REACTIVATED`, `VARIANT_CREATED`, `VARIANT_UPDATED`, `VARIANT_DEACTIVATED`, `VARIANT_REACTIVATED`, `VARIANT_PRICE_SCHEDULED`, `VARIANT_PRICE_CANCELLED`, `VARIANT_COST_SCHEDULED`, `VARIANT_COST_CANCELLED`, `PRODUCT_IMAGE_ADDED`, `PRODUCT_IMAGE_REMOVED`, `BRANCH_AVAILABILITY_CHANGED`. Cost audit rows contain amounts: the audit viewer (3.15) must hide them from roles without `CATALOG_COST_VIEW` (ADR-057).
