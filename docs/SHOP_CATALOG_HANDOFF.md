# SHOP Catalogue Diagnostic and Seed Handoff

**Repository:** `nguyenvantai-imfine/final_mobile`  
**Branch:** `feature/tv1-phase-1`  
**Firebase project:** `ebank-final`  
**Scope:** read-only diagnostic and idempotent demo SHOP catalogue seeding.

## What the Android screen expects

The SHOP screen loads `utility_catalog` documents where:
- `category == "SHOP"`
- `active == true`
- `isDemo == true`
- `serviceId`, `providerCode`, `providerName`, `title` are non-empty strings
- `priceVnd` is a positive integer VND amount

Each provider must also exist in `service_catalog` and match the fields checked during OTP checkout.

The original T39 seed declared four SHOP items. This extension defines twelve demo products across `SHOP_DEMO` (TDT Mart) and `SHOP_TECH` (TDT Tech). It reuses the original four document IDs and adds eight missing product IDs.

## Commands

Run from repository root:

```bash
cd firebase-seed
npm install
npm run shop-catalog:check
npm run shop-catalog:dry
```

- `shop-catalog:check` reads the live project and reports all current SHOP rows, validity, provider documents, and which of the twelve target products are missing. It does not write data.
- `shop-catalog:dry` performs the same checks and prints the planned provider/product additions. It does not write data.
- After reviewing the output and confirming the project is `ebank-final`, run:

```bash
npm run shop-catalog:apply
npm run shop-catalog:check
```

The apply script creates only missing provider/product documents. It does not overwrite or delete existing rows and does not modify users, accounts, balances, orders, or transactions. If an existing target document has mismatched fields, the script stops rather than overwriting it.

## Android catalogue behavior

The repository now queries `utility_catalog` by the requested `category`, then filters for `active == true` and `isDemo == true`. An empty category is treated as an empty result rather than a Firestore read error. A real read failure (for example, permission denied or network unavailable) is surfaced with its actual error message instead of the generic "Danh mục tiện ích chưa sẵn sàng" toast.

## Validation boundary

The repository changes and seed script are committed to the integration branch. The live Firestore collection cannot be inspected from GitHub alone; run `shop-catalog:check` on the developer machine with the existing Service Account credentials to confirm the current `ebank-final` data. Do not claim live seed completion until `shop-catalog:apply` reports created/skipped counts and the follow-up check reports twelve valid demo products.
