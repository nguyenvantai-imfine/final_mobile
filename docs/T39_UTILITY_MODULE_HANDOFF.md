# T38–T39 Utility Module Handoff

**Repository:** `nguyenvantai-imfine/final_mobile`  
**Integration branch:** `feature/tv1-phase-1`  
**Scope:** demo Firestore data, working Android flows, Checking debit and transaction history.  
**Provider mode:** simulated only; no provider API, real payment, Cloud Functions or Storage.

## Active Utilities

| Hub tile | Firestore source | Android flow | Payment |
|---|---|---|---|
| Electricity | `orders` BILL / `ELEC_EVNHCMC` | `UtilityBillPaymentActivity` | T38 atomic bill payment |
| Water | `orders` BILL / `WATER_SAWACO` | `UtilityBillPaymentActivity` | T38 atomic bill payment |
| Internet | `orders` BILL / `BILL_INTERNET` | `UtilityBillPaymentActivity` | T38 atomic bill payment |
| Tuition | `orders` BILL / `BILL_TUITION` | `UtilityBillPaymentActivity` | T38 atomic bill payment |
| Television | `orders` BILL / `BILL_TV` | `UtilityBillPaymentActivity` | T38 atomic bill payment |
| Mobile top-up | `utility_catalog` / TOPUP | `UtilityServiceActivity` | T39 atomic purchase |
| Flight | `utility_catalog` / FLIGHT | `UtilityServiceActivity` | T39 atomic purchase |
| Hotel | `utility_catalog` / HOTEL | `UtilityServiceActivity` | T39 atomic purchase |
| Movie tickets | `utility_catalog` / MOVIE | `UtilityServiceActivity` | T39 atomic purchase |
| Shopping | `utility_catalog` / SHOP | `UtilityServiceActivity` | T39 atomic purchase |
| Gift vouchers | `utility_catalog` / GIFT | `UtilityServiceActivity` | T39 atomic purchase |
| Insurance packages | `utility_catalog` / INSURANCE | `UtilityServiceActivity` | T39 atomic purchase |

All 12 tiles are connected. Gift and insurance require recipient/insured-person details; tuition and TV use customer-owned BILL orders, just like electricity, water and Internet.

## Payment and Data Contract

For bill payments, T38 reads the signed-in Customer's own unpaid `orders` document and atomically:
1. changes the order to `PAID`;
2. subtracts the exact amount from the owned demo Checking account's `balance` and `availableBalance`;
3. appends one immutable `BILL` transaction row.

For TOPUP, FLIGHT, HOTEL, MOVIE, SHOP, GIFT and INSURANCE, T39 reads the active product and provider from `utility_catalog` and `service_catalog`, validates category-specific order details, then atomically:
1. creates an immediately-paid order in `orders`;
2. subtracts the exact Firestore catalog price × quantity from the owned demo Checking account;
3. creates an immutable transaction row whose `type` matches the service category.

The Security Rules verify owner UID, active demo Checking ownership, active catalog/provider, item/provider identity, exact catalog price and total, bounded quantity, category-specific detail shape and catalog-detail matching, order/ledger pairing and before/after balances. Client writes cannot create standalone utility orders or ledger rows. The catalog is read-only from the Android client.

## Seed Data

From the repository root:

```bash
cd firebase-seed
npm run utility-services:dry
npm run utility-services:apply
```

The T39 script creates only missing documents: four supplementary demo service providers in `service_catalog` when absent, 26 product catalog items across TOPUP/FLIGHT/HOTEL/MOVIE/SHOP/GIFT/INSURANCE, and three BILL orders (Internet, tuition and TV) for each ACTIVE demo Customer. It writes only `service_catalog`, `utility_catalog` and `orders`; it does not update accounts, balances or transactions.

Sample lookup codes:
- Electricity: `DEMO-ELECTRIC-001`
- Water: `DEMO-WATER-001`
- Internet: `DEMO-INTERNET-001`
- Tuition: `DEMO-TUITION-001`
- Television: `DEMO-TV-001`

Existing T38 electricity/water orders do not need to be reseeded.

## Focused Firestore Rules Tests

From `firestore-tests`:

```bash
npm install
npm run test:utilities
```

The focused test command selects T38 and T39, so the unrelated T28 test failure does not block utility-rule verification. T38 includes successful electric, water, Internet, tuition and TV payments, plus amount mismatch, other-owner and duplicate-payment denials. T39 includes successful purchases for all seven categories, plus negative checks for invalid catalog pricing, insufficient available balance, flight-route tampering, unpaired orders and cross-customer account writes.

The last owner-provided full Rules run had 43 passing / 2 failing tests before the expanded T39 and additional BILL cases were added. The original T38 electric/water suite passed 5/5 at that point. The expanded suites have not yet been run by the owner. T28 is explicitly deferred by the project owner; T31's post-denial missing-document assertion was corrected to inspect the Emulator with Rules disabled.

## Remaining Owner Verification

1. Pull the latest `feature/tv1-phase-1` branch.
2. Ensure `firestore-tests` resolves Firebase CLI 15.37 or later and JDK 21+ is active. Android Studio's bundled JBR 25 was confirmed on the owner machine.
3. Run the T39 seed dry-run, then apply it once.
4. Run `npm run test:utilities`.
5. Run `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest`.
6. Test each active tile on Android. Confirm a successful payment reduces Checking balance, marks the order paid, creates one transaction-history row and prevents a second bill payment.

**Status:** implementation committed; emulator execution, Android build and device acceptance remain pending. Firestore Rules have not been deployed to the live Firebase project.
