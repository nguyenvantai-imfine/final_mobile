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


## T39 booking extension — Hotel reservations and movie tickets (2026-12-03)

### Implemented source scope

The existing `UtilityServiceActivity` now supports HOTEL and MOVIE booking forms using the shared utility catalogue and checkout path:

- **Hotel:** select hotel/provider and room type; display price per night; enter check-in and check-out dates, guest count and number of nights; validate future/check-out dates, 1–7 nights, guest capacity and the selected catalogue room; calculate total as catalogue price × nights.
- **Movie:** select cinema and movie; choose future show date and a catalogue-provided showtime; select available seats from the catalogue seat layout; enforce 1–6 seats and calculate total as price per seat × selected seat count. Unavailable/blocked seats are disabled and selection is cleared when the movie changes.
- Both booking types use the shared `CashTransactionOtpActivity` demo OTP flow and `UtilityCheckoutRepository.purchaseAfterOtp(...)`; receipt/result descriptions include the booking details.
- The result screen explicitly states that the app records a demo TDT Bank transaction only. It does not confirm a real hotel reservation or cinema booking.

### Firestore validation and seed data

- `firestore.rules` requires `otpVerified == true` for TOPUP, HOTEL and MOVIE transaction/order paths.
- HOTEL Rules match the selected room type to the catalogue and enforce guest capacity (maximum six).
- MOVIE Rules match cinema/movie/showtime, require selected seats to be available, require quantity to equal seat count (1–6), and reject duplicate seat IDs.
- New `firebase-seed/seed-booking-catalog.js` is dry-run by default. It expects the existing HOTEL/CGV/GALAXY service documents to match; it does not create or overwrite service documents. It plans 4 hotel room catalogue records and 8 cinema/movie catalogue records (two movies at each of four cinema locations), and only creates missing catalogue documents when explicitly run with `--apply`.
- Commands from repository root:

```bash
cd firebase-seed
npm run booking-catalog:dry
# Review all PLAN/EXISTS rows and confirm the expected 12 records before applying:
npm run booking-catalog:apply
```

### Focused Rules tests and validation boundary

Run the focused utility suite from the **firestore-tests** directory (not firebase-seed):

```bash
cd ../firestore-tests
npm install
npm run test:utilities
```

The test source now includes HOTEL/MOVIE success fixtures and negative cases for missing OTP, invalid movie seat, invalid showtime and duplicate seat IDs. The test command is declared in `firestore-tests/package.json`; running it from `firebase-seed` produces npm's “Missing script: test:utilities” because npm reads only the current directory's package.json.

**Validation status at this handoff:** source-level inspection and repository changes are committed. The Owner has not yet supplied a successful run of the booking catalogue dry-run/apply, Firestore Rules Emulator suite, Gradle build or Android device acceptance for this extension. Do not describe these as passed. Firestore Rules have not been confirmed deployed for this extension.

### Demo limitations / remaining work

- OTP is generated and checked locally in the Android app; it is not SMS-delivered or verified by a trusted backend and is not production-grade 2FA.
- Hotel/cinema providers are fictional/demo catalogue entries; no external provider API or real payment is connected.
- Seat availability is validated against the catalogue at checkout, but there is no transactional shared seat-lock/hold mechanism. Concurrent customers may attempt to select the same seat before either order commits.
- Next owner steps: run booking catalogue dry-run and review; apply only after confirming the plan; run `npm run test:utilities` inside `firestore-tests`; only after Rules tests pass and Owner review, deploy Rules; then run Android build/unit tests and device acceptance for hotel and movie flows.


## Booking date picker refinement — 2026-12-03

- Replaced free-text date inputs in the HOTEL and MOVIE forms with read-only fields that open the native Android calendar picker (`DatePickerDialog`).
- Movie show date and hotel check-in date have a minimum selectable date of tomorrow; today and all earlier dates are disabled by the picker.
- Hotel checkout cannot be opened until check-in is selected. Its calendar minimum is the later of tomorrow or the day after check-in, so checkout must be strictly after both today and check-in.
- If the user changes check-in to a date on/after an already selected checkout, the old checkout is cleared and must be selected again.
- The client-side form validation and checkout builder independently revalidate both hotel dates as future dates and ensure checkout > check-in. Movie date is also revalidated as future before enabling checkout and before order creation.
- Selected dates continue to be stored as `yyyy-MM-dd`, preserving the existing order/Firestore field contract.
- Source commit: `f347d030f00f262c5b6e19e5078c33617f84c680`.
- Validation so far: targeted source assertions confirmed the picker wiring, tomorrow minimum, checkout-after-check-in constraint, and ISO date persistence. Android Gradle build and on-device calendar interaction have not yet been run; do not mark those checks passed.


---

## T40 flight booking, shopping cart and unified OTP gate — 2026-12-03

### Flight booking

- Added an airline selector using providerCode/providerName and a flight selector using the schedule catalogue.
- The flight form includes departure date (native Android calendar), departure time, fare class and seat selection. It shows the route/flight code and fare price for the selected class.
- The calendar uses the catalogue's available date range and disables today/past dates. The form checks the selected date against the schedule, checks the departure/arrival-time pair, fare class/price and available unique seats.
- Sample flight schedule seed is firebase-seed/seed-flight-catalog.js, dry-run by default. It plans four schedule documents across Vietnam Airlines and VietJet Air; apply only after reviewing the dry-run and confirming matching FLIGHT_VNA/FLIGHT_VJ service documents.

Commands from repository root:

    cd firebase-seed
    npm run flight-catalog:dry
    # Only after reviewing all PLAN/EXISTS rows:
    npm run flight-catalog:apply

The catalogue uses fictional coursework flight schedule data. It is not a live airline schedule, ticket inventory or airline booking API.

### Shopping and cart

- SHOP screen hides the provider/product spinner form and displays active SHOP catalogue products as cards with title, provider/description, price and an Add to cart action.
- Cart is stored locally per signed-in customer UID in SharedPreferences. It supports add/increment, decrement and remove; delivery address is collected at checkout.
- The cart currently allows up to 3 distinct products, each with quantity 1–5. The distinct-item cap keeps Firestore Rules document-access checks within transaction limits.
- After OTP success, UtilityCheckoutRepository.purchaseShopCartAfterOtp re-reads each catalogue item/provider and the customer's demo Checking account in a Firestore transaction, then writes one paid SHOP order, one SHOP ledger transaction and one account debit atomically. The local cart is cleared only after transaction success.
- Cart contents are local until checkout; the completed order and ledger are persisted in Firestore. If the product catalogue cannot load, the local cart is retained and checkout remains disabled.

### OTP and Firestore Rules

- Unified OTP requirement now covers all utility catalogue categories: TOPUP, FLIGHT, HOTEL, MOVIE, SHOP, GIFT and INSURANCE. The pre-existing BILL payment flow also continues through the shared OTP activity.
- The common OTP screen routes FLIGHT/HOTEL/MOVIE/GIFT/INSURANCE through catalogue revalidation and purchaseAfterOtp; SHOP revalidates all cart lines and calls the atomic cart checkout.
- Firestore Rules require otpVerified == true for the seven utility catalogue categories and validate flight date/time/fare/seats plus every SHOP cart line, catalogue price, quantity, uniqueness and total.
- Rules test source now includes flight schedule tampering tests, a multi-item SHOP cart success case, invalid/duplicate cart lines and missing-OTP denials across all seven utility categories.

### Validation status / owner execution

**Source status:** flight selectors, shop catalogue/cart, cart checkout, shared OTP routing and Firestore Rules/test source are committed on feature/tv1-phase-1.

**Owner-reported validation (2026-12-03):**
- Flight catalogue seed dry-run and apply both completed; 4 sample flight schedule documents were created.
- Firestore Emulator started with the project Rules. T38 passed 9/9 tests.
- T39 passed 14/17 tests. Three successful-write cases (FLIGHT purchase, SHOP purchase and multi-item SHOP cart) hit the Firestore Rules 1,000-expression evaluation ceiling. The other 14 tests passed.
- The first optimization raised T39 to 16/17: FLIGHT and single-item SHOP passed, but the multi-item SHOP case still exceeded the 1,000-expression budget.
- A second Rules optimization now validates each product against its own utility catalogue entry but validates each distinct service/provider document only once per cart. It also routes SHOP around the single-item catalog validator so the first cart item is not redundantly read before cart validation.
- The second optimization has not yet been rerun in the Owner's Emulator. Android Gradle build, unit tests and device acceptance are also still pending.

Run the focused Emulator suite from the repository root:

    cd firestore-tests
    npm run test:utilities

Then run Android validation from the repository root:

    ./gradlew --stop
    ./gradlew --no-configuration-cache :app:assembleDebug
    ./gradlew :app:testDebugUnitTest

Only deploy Rules after the focused Emulator suite passes and the Owner approves.

### Limitations

- The six-digit OTP remains locally generated and locally checked by the Android app; it is not SMS-delivered or verified by a trusted server. A modified client can bypass it, so it is coursework/demo-only, not production 2FA.
- Flight schedules, airline names and prices are sample data; no real carrier ticket issuance or payment settlement occurs.
- Shop catalogue and payment are simulated. No real merchant order API is called.
- Flight seats and SHOP stock are validated against catalogue data at checkout, but there is no distributed seat/stock hold or reservation lock. Simultaneous customers may select the same seat or last item before either checkout completes.
- Shopping cart lines are locally persisted until successful checkout; the cart itself is not a cross-device Firestore cart.


## Firestore Rules compile-error follow-up — 2026-12-03

- Owner's first Emulator run showed L206:11 mismatched input 'service' expecting IDENTIFIER; service is reserved in the Rules grammar. Renamed the local variable in validShopCartLine to serviceData and updated its field references.
- The reported Unexpected 'match' at the later /users/{uid} block occurred in the same Rules compile response. The block is correctly nested under the top-level database match in the current file; rerun the compiler to confirm the parser cascade is resolved.
- Placed a synchronized copy at firestore-tests/firestore.rules and configured firestore-tests/firebase.json with firestore.rules, so the Rules file stays inside the Emulator project directory. Added prepare:rules to copy the canonical root Rules file into that location before every npm test:utilities run.
- Fix commits: 46958c9416496fff0df729913e63480bbc9e7165 (reserved identifier) and 2c5029c303bb6edd06df76247f77615582d7a9a6 (Emulator config).
- The Owner must sync the branch and rerun npm run test:utilities. No Emulator test result after this fix is available yet.


## Firestore Rules expression-budget optimization — 2026-12-03

- T38 passed 9/9 in the Owner's Emulator run after the Rules path and reserved-word fixes.
- The first T39 run passed 14/17; FLIGHT, SHOP and multi-item SHOP successful commits exceeded the 1,000-expression evaluation budget.
- Avoided running validUtilityOrderCatalog/validUtilityOrderDetails redundantly on the paired transaction-create and account-update rules. The full catalogue, price, flight-detail and SHOP-cart checks remain on the order-create rule; its success is required as part of the same atomic batch. The transaction and account rules continue to validate ownership, OTP flag, order/transaction linkage and exact balance changes.
- SHOP skips the second validShopCartCatalog invocation inside validUtilityOrderDetails because validUtilityOrderCatalog already validates every cart line.
- Commit: 4efddb4b60f91db39936548147b34255d98ed389 (root Rules) and 8e4f759c7f00247e03ea2296739b21dcdf317d90 (Emulator Rules copy).
- Rerun npm run test:utilities to verify the reduced Rules expression count before deploying.


## SHOP cart expression-budget follow-up — 2026-12-03

- Owner rerun after the first optimization: T38 9/9 and T39 16/17; all T39 cases passed except the multi-item SHOP cart, which still exceeded 1,000 expressions.
- Removed repeated service_catalog reads from validShopCartLine. Each cart line is still checked against its own utility_catalog document, including active/demo status, category, service ID, provider fields, title, price, quantity and line total.
- Added validShopCartService and deduplicated provider validation by service ID across up to three cart lines. Carts containing multiple providers remain supported; each distinct service ID is independently validated once.
- Split validUtilityOrderCatalog into SHOP cart and single-item paths, avoiding unnecessary first-item catalogue/provider lookups before validating the SHOP lines.
- Commit: 7fd6e70e56fcb259cc2a0ec8dd6f5de65b2750e9.
- Rerun npm run test:utilities before considering T39 complete or deploying Rules.
