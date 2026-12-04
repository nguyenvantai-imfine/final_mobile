# T26–T27 Completion & T28 Handoff

**Project:** TDT Bank Mobile Banking  
**Repository:** `nguyenvantai-imfine/final_mobile`  
**Working branch:** `feature/tv1-phase-1`  
**Package:** `com.example.ck_mobile`  
**Updated:** 2026-12-01

## 1. Accepted task status

### T26 — Internal transfer

**Status: OWNER CONFIRMED COMPLETE**

Task definition from `Ke_hoach_Mobile_Banking_18-28_11(1).xlsx`, sheet `Lộ trình`, row 30: internal transfer with recipient selection, confirmation and OTP.

The Owner confirmed T26 is complete. The Owner also supplied the Firebase CLI output showing that the T26 Firestore Rules compiled and were released to project `ebank-final` using:

```bash
firebase deploy --only firestore:rules --project ebank-final
```

The transfer remains a coursework demo flow between eligible demo Checking accounts. It uses a client-generated demo OTP and atomic paired debit/credit plus matching `TRANSFER_OUT` / `TRANSFER_IN` ledger entries. The local OTP is not trusted production 2FA and this flow must not be used for real funds.

### T27 — Transaction history and filters

**Status: OWNER CONFIRMED COMPLETE**

Task definition from workbook row 31: transaction history list, filtering by month and transaction type, and transaction detail.

The Owner reports that the feature was tested and filtering works successfully. This note records that owner acceptance; it does not claim that additional unreported edge cases or automated tests were independently executed in this session.

## 2. T28 — Officer changes savings interest rates

**Workbook source:** `Lộ trình`, row 32  
**Requirement:** Officer changes savings interest rates (screen + Firestore write + audit log).  
**Dependencies:** T13 and T20  
**Priority / effort:** High / 4 hours  
**Acceptance:** after a rate change, Customer sees the new value.

### Source audit

The branch already had `OfficerInterestRateActivity`, `activity_interest_rate_management.xml`, and the `rates` collection read path. Before this T28 update, the Officer screen only displayed rates; edit actions did not persist a change.

The Customer path already loads active rates when `AccountRepository.getAccountById()` reloads a savings account, resolves the account's `rateId`, and maps `annualRateBps` to the percentage shown by `SavingDetailActivity`. Reopening the affected savings detail therefore reads the updated rate document.

### Implemented on `feature/tv1-phase-1`

- Added `InterestRateRepository.java`.
- Wired the Officer edit actions for 1-, 3-, 6- and 12-month terms.
- The Officer enters a new annual rate and a mandatory reason, then confirms the change.
- The repository performs one Firestore transaction that updates the selected `rates/{rateId}` document and creates an immutable `audit_logs/{logId}` record.
- The rate document records `annualRateBps`, `effectiveFrom`, `updatedAt`, `updatedBy` and `lastAuditLogId`.
- The audit record stores the actor, action, target, reason and before/after basis-point values.
- Firestore Rules only permit an active Officer to update an active demo SAVING rate when its exact matching audit record is created in the same atomic write. Customers retain read-only access to rates; audit-log update/delete remain denied.
- Added six Firestore Rules tests covering a valid paired update, Customer write denial, missing audit, orphan audit, mismatched before-value and an out-of-range rate.
- The demo guardrail is 1–3000 basis points (0.01%–30.00% per year). This is an implementation guardrail for the coursework demo, not an approved real-bank pricing policy.

### Rate behavior and scope

The current account schema points savings accounts to a shared `rateId`. Updating that rate document therefore changes the displayed current rate for every demo savings account that references it. The Customer UI reads the latest rate when the account detail is loaded again.

This is a simplified demo policy. A production bank would normally preserve contractual rate snapshots for existing term deposits and version/effectively-date rate products instead of silently repricing existing contracts.

### Validation and deployment state

**T28 source is committed; full validation is still pending.**

Not yet verified in this session:
- Android Gradle assemble.
- Android unit tests.
- Firestore Rules Emulator test run for the newly added T28 cases.
- Owner device test of Officer edit → Customer sees refreshed rate.
- Audit-log inspection in Firebase.

The T26 Rules deployment does **not** include these new T28 source changes. The T28 Rules currently exist only on the GitHub feature branch and have not been deployed to `ebank-final`.

## 3. Owner validation checklist

From the project root:

```bash
git switch feature/tv1-phase-1
git pull --ff-only origin feature/tv1-phase-1
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Then run Rules tests:

```bash
cd firestore-tests
npm install
npm test
```

Only after the Rules Emulator suite passes, review the rule diff and deploy only Firestore Rules when ready:

```bash
cd ..
firebase deploy --only firestore:rules --project ebank-final
```

Do not deploy Functions, Storage Rules or Hosting for this task.

### Device acceptance

1. Sign in with an active demo Officer.
2. Open Lãi suất and edit one existing savings term.
3. Enter a valid rate between 0.01% and 30.00%, a reason of 5–200 characters, and confirm.
4. Verify the new percentage appears on the Officer screen.
5. Verify one matching `UPDATE_SAVING_RATE` record exists in `audit_logs`, with correct actor, target, before and after values.
6. Sign in with a demo Customer whose savings account points to the updated `rateId`; reopen that savings detail and confirm the new rate and recalculated monthly estimate appear.
7. Confirm a Customer cannot change rates or create audit logs.

Keep the test within fabricated demo data. Do not run seed `--apply`, reset account balances, or make any unrelated live Firebase changes.
