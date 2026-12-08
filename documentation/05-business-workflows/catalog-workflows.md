# BakeFlow – Catalog Workflows

> **Module:** 3.3 `catalog` · **Status:** Accepted 08-Dec-2026 (fast mode) · **API:** [catalog-api.md](../04-api-documentation/catalog-api.md) · **Decisions:** ADR-055 – ADR-061

## 1. Setting up a new product (ORG_ADMIN Karthik)

1. Karthik checks that the HSN code exists (Catalog → Tax). If not, he adds it with the GST rate his accountant confirmed, effective today.
2. He creates the product **Black Forest Cake** in **Cakes** with the HSN code, food type `EGG`, storage `CHILLED`, shelf life 48 hours, allergens `GLUTEN, MILK, EGG`, and two variants `CAKE-BF-500` (500 g) and `CAKE-BF-1000` (1 kg).
3. He sets each variant's GST-inclusive price, effective now (₹450.00 and ₹850.00), and the standard costs (visible only to him).
4. He uploads a photo; the server checks it is really a JPEG/PNG, removes metadata and stores it under a random name.
5. In the branch catalog of Anna Nagar he switches both variants on for the counter (and online later). The switch is refused while a variant has no current price or its HSN code has no current GST rate.

## 2. Price change on a future date

1. Karthik schedules ₹480.00 for `CAKE-BF-500` from 15-Dec-2026 09:00 IST. The current ₹450.00 period now ends at that instant; nothing in the past changes.
2. Until 15-Dec 09:00 the POS bills ₹450.00; from then on ₹480.00 (the price in force at the billing instant). Invoices snapshot the price (3.8).
3. If the change is called off before 15-Dec 09:00, Karthik cancels the scheduled price; ₹450.00 becomes open-ended again. After 09:00 it can only be replaced by a newer price.

## 3. GST rate change announced by the government

1. The accountant tells Karthik that HSN 1905's rate changes from 1-Apr-2027. Karthik adds the new rate effective `2027-04-01`.
2. Sales on 31-Mar (IST) use the old rate, sales from 1-Apr 00:00 IST the new one; GST-inclusive shelf prices stay unchanged unless he also schedules new prices (the taxable value is back-calculated at billing).
3. Rates are never typed by BakeFlow; seed data rates are placeholders for development only.

## 4. Branch manager adjusts the branch catalog (Lakshmi, TNG)

Lakshmi opens Catalog availability for **T. Nagar** (her branch) and switches `CAKE-BF-1000` off for online orders, keeping it on at the counter, and sets a low-stock threshold of 2. She cannot open Anna Nagar's catalog (403) and never sees costs.

## 5. Concurrency

Two admins scheduling prices for the same variant at the same moment are serialised by a lock on the variant row: one succeeds, the other either succeeds afterwards (later start) or gets `409 CATALOG_PERIOD_CONFLICT`. Periods never overlap.
