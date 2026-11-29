# TV1 – Engineering Progress & Handoff

> Tài liệu bàn giao liên tục cho thành viên TV1 và người tiếp quản. Mỗi phiên làm việc phải bổ sung một mục mới trong **Work log**, cập nhật trạng thái và ghi rõ bước tiếp theo. Không xóa lịch sử cũ.

## 1. Project context

- Repository: [nguyenvantai-imfine/final_mobile](https://github.com/nguyenvantai-imfine/final_mobile)
- Working branch: `feature/tv1-phase-1`
- Android stack: Java 17, XML layouts, ViewBinding, Firebase Authentication, Cloud Firestore.
- User-confirmed Firestore direction: **root-level collections**.
- User-confirmed current app state: UI and sample data already exist; Firebase rules and sample data are present.
- Backend status: **unknown / not yet verified**. Do not assume a Cloud Functions or other trusted API backend exists.
- This document is the durable handoff log for TV1. Append after every work session.

## 2. Working agreements

1. Preserve the existing Android UI and working flows unless a change is required and explained.
2. Do not rewrite the app from scratch.
3. Do not merge another member's branch wholesale. Inspect and cherry-pick/port only reviewed changes.
4. Treat Firestore rules and the approved root-level schema as the source of truth for client data access.
5. Android clients must not write financial balances, ledger transactions, OTP verifier state, KYC review state, or audit logs.
6. Never commit Firebase service-account keys, local secrets, real customer data, signing keys, or API keys.
7. Do not deploy Firebase rules, seed production data, change live Firebase configuration, or alter another branch without explicit review.
8. After each work session, append date, files inspected/changed, tests, findings, unresolved questions, and next action here.

## 3. Current architecture and confirmed facts

### Android project

- Package / namespace: `com.example.ck_mobile`.
- App Gradle file: `app/build.gradle.kts`.
- Java compatibility: Java 17.
- ViewBinding: enabled.
- Firebase BoM: 35.2.0.
- Firebase Authentication and Firestore dependencies are present.
- Lifecycle ViewModel and LiveData dependencies are present.
- Existing source includes account models, `AccountRepository`, login/logout, customer account screens, officer screen, session helpers, and financial calculator.
- The `viewmodel` package was not visible in the inspected source tree as a populated implementation package; verify before adding classes.

### Firestore schema

The checked-in `firestore.rules` explicitly describes root-level collections, including:

- `users/{uid}`
- `accounts/{accountId}`
- `transactions/{txId}`
- `orders/{orderId}`
- `kyc/{uid}`
- `otp/{otpId}`
- `loan_installments/{installmentId}`
- `rates/{rateId}`
- `service_catalog/{serviceId}`
- `branches/{branchId}`
- `banks/{bankCode}`
- `config/{configId}`
- `audit_logs/{logId}`
- `login_lookup/{lookupId}`
- `account_lookup/{accountNumber}`
- `users/{uid}/chat_messages/{messageId}`

The Firestore rules currently deny client create/update/delete for root-level financial accounts and transactions. OTP documents are entirely inaccessible to clients. The rules describe backend/Admin SDK as the trusted writer for financial mutations and immutable ledger entries.

### Firebase seed

The checked-in `firebase-seed/README.md` and `firebase-seed/seed.js` describe a demo-only Admin SDK seed process. The documented dry-run is default; `--apply` writes data. The script expects project `ebank-final` by default and a local Service Account key. The README explicitly says never commit that key and that the data is fabricated demo data.

Do not run `node seed.js --apply` as part of routine Android work. The user says Firebase already has sample data; preserve it.

## 4. Initial audit – confirmed integration risks

### P0 – Android AccountRepository does not match the root schema

Inspected file:
`app/src/main/java/com/example/ck_mobile/repository/AccountRepository.java`

The current repository reads nested paths such as:

- `users/{uid}/accounts/{accountId}`
- `users/{uid}/accounts/{accountId}/transactions/{txId}`

But the checked-in rules and Firebase handoff describe root-level:

- `accounts/{accountId}` with `ownerUid`
- `transactions/{txId}` with `ownerUid` and account references/ledger fields

This is a confirmed schema mismatch. A seeded root-level account will not be returned by the current nested query.

The current repository also contains methods that:
- seed demo accounts from the Android client when the nested account query is empty;
- update account settings directly from Android;
- use Firestore `WriteBatch` for balance-changing flows such as saving top-up and mortgage installment payment.

Those client-side balance mutations conflict with the checked-in Firestore rules, which deny client writes to root-level accounts and transactions. A batch write is not a substitute for trusted authorization, server-side validation, or transaction-safe ledger processing.

**Required direction:** migrate read/query methods to the approved root-level schema; remove client-side automatic financial seeding; route balance-changing actions through a trusted backend endpoint. Keep non-financial client updates only if the schema and rules explicitly permit them.

### P0 – Backend presence is unverified

The Android Gradle dependencies inspected contain Firebase Auth and Firestore but no evidence of an Android-to-backend API integration. The inspected root tree contains a demo Admin SDK seed utility, which is a developer seeding tool, not a transaction backend.

No Cloud Functions/backend implementation has yet been confirmed. Before implementing transfer/top-up/payment, inspect all branches and repository paths for Functions, API server, callable functions, Cloud Run, or an existing endpoint. If none exists, propose a minimal trusted backend design and obtain agreement before implementation.

### P1 – Demo login lookup has a deliberate pre-auth exception

The checked-in rules permit direct `get` on `login_lookup/{lookupId}` only for fabricated demo records with a `@tdtbank.demo` email and ACTIVE/LOCKED status. This supports the current pre-auth identifier resolution flow. Do not expand this pattern to real phone numbers, email addresses, or customer account numbers.

### P1 – Existing ViewModel dependencies need actual usage review

Lifecycle dependencies exist, but the initial tree review did not establish a complete ViewModel layer. Inspect Activities and repositories before introducing ViewModels to avoid duplicating existing state handling.

## 5. TV1 task register

Task IDs below are from the user's work plan. Statuses here must be updated based on source evidence and tests, not merely copied from the spreadsheet.

| ID | Work item | Initial status | Dependency / note |
|---|---|---|---|
| T02 | Android architecture and Gradle foundation | In progress / audit needed | Existing Java/XML app and ViewBinding |
| T03 | Shared Material theme and reusable UI states | Audit needed | Preserve current visual design |
| T09 | Login/logout and Firebase Auth profile/role | Existing implementation; verify | Inspect LoginActivity and profile schema |
| T10 | Customer/Officer authorization and Firestore rules | Rules exist; runtime tests needed | Client navigation is not authorization |
| T16 | Checking/Saving/Mortgage models and repository | Needs migration | Root-level schema mismatch confirmed |
| T17 | Mortgage repayment calculations/schedule | Audit needed | Verify calculator and UI formula consistency |
| T18 | JUnit tests for savings and annuity | Audit needed | Add tests after formula is agreed |
| T23 | OTP 2FA | Not verified | Requires trusted verifier/backend |
| T24 | Atomic transaction processing | Not safe to implement in client | Requires trusted backend transaction |
| T29 | CameraX + ML Kit face/liveness flow | Not verified | Face detection is not identity verification |
| T30 | High-value transaction face check | Not verified | Enforce threshold on trusted backend |
| T35 | Stripe/VNPay sandbox top-up | Not verified | Requires backend and verified callbacks |
| T36 | OTP and history for utilities | Not verified | Reuse trusted transaction/OTP services |
| T37 | First AAB / Internal Testing | Not verified | Build/release validation |
| T42 | Location permission and Maps | Not verified | Keep API keys out of Git |
| T43 | Walking directions/polyline | Not verified | Depends on T42 and Directions service |
| T48 | Security review | Partial foundation exists | Rules checked in; emulator tests pending |
| T49 | Bug fixes/loading/offline/network errors | Audit needed | Record reproducible issues |
| T55 | Signed release APK/AAB | Not verified | Signing secrets must remain local |
| T56 | Security test cases | Not verified | Include rules and backend tests |
| T57 | Implementation report | Not verified | Maintain as implementation evolves |
| T65 | Google Play release route | Not verified | Depends on Play Console eligibility |
| T66 | Signed APK/GitHub Release fallback | Not verified | Must test clean-device install |
| T67 | Final QA/demo stabilization | Not verified | Depends on QA results |
| T68 | Clean install and demo login check | Not verified | Test on a clean device |

## 6. Agreed implementation sequence

1. **Repository and branch audit:** inspect all branches and identify backend ownership/implementation, Firebase ERD, seed schema, and branch deltas. Do not merge branches.
2. **Schema contract:** document exact field names/types and query patterns for users, accounts, transactions, installments, KYC, OTP, and service collections using the checked-in ERD/rules/seed as evidence.
3. **Account read migration (T16):** update model mapping and read-only repository queries to root-level collections; remove automatic client-side account seeding. Do not implement financial writes yet.
4. **Build and data validation:** build Android app, test account queries against existing demo data, and verify customer ownership filtering.
5. **Backend decision:** establish whether a trusted backend already exists. If not, propose a minimal option (e.g. Firebase callable/HTTP Functions) and agree on API contracts before writing transaction code.
6. **Financial services:** implement server-authoritative transaction processing, idempotency, OTP, and high-value verification.
7. **Remaining TV1 features:** eKYC, payment sandbox, utilities, maps, security QA, release and report.

## 7. Open questions / blockers

- Is there an existing backend in a teammate's branch or deployed Firebase project? Not yet confirmed.
- Which branch/file contains the canonical ERD? The Firebase handoff refers to `ERD_TDT_BANK_COMPLETE.mmd`, but it was not found at the repository root on the TV1 branch during the initial lookup.
- Does the deployed Firebase project match the checked-in `.firebaserc` alias `ebank-final`? Not verified in Firebase Console.
- The exact live Firestore document fields cannot be inspected from GitHub alone. The repository seed and rules are source evidence, but live database state remains user-reported.

## 8. Work log

### 2026-11-29 – Session 1: initial alignment and source audit

**User decisions**
- Firestore schema: root-level collections.
- Backend: unknown; inspect before deciding.
- App status: existing UI and sample data.
- Firebase rules and sample data already exist.

**Inspected**
- Repository and branch list.
- `feature/tv1-phase-1` source tree.
- `app/build.gradle.kts`.
- `firestore.rules`.
- `firebase.json`.
- `AccountRepository.java`.
- `docs/FIREBASE_PHASE_2_HANDOFF.md`.
- `firebase-seed/README.md` and beginning of `firebase-seed/seed.js`.

**Findings**
- Root-level schema is explicitly described in Firestore Rules and Firebase handoff.
- Existing Android AccountRepository still queries nested account/transaction collections.
- Repository has client-side demo seeding and balance-changing WriteBatch flows that conflict with server-only financial write rules.
- Firebase seed tool is a local Admin SDK data seeder, not proof of a live backend.
- No live deployment, Firebase data mutation, branch merge, or Android source edit was performed in this session.

**Completed this session**
- Confirmed root-level schema direction.
- Recorded the first integration risks and TV1 task register.
- Created this handoff document.

**Next session – exact actions**
1. Inspect all branches, especially `feature/firebase-phase-2`, `tai`, `main`, and the other member branches, for ERD, backend functions/API, and schema differences.
2. Read the complete `AccountRepository.java`, `BankAccount.java`, `AccountTransaction.java`, `MortgageInstallment.java`, `FinancialCalculator.java`, login/profile classes, and the seed code that creates account/transaction documents.
3. Produce a root-schema field mapping table (Android model field → Firestore field → type → collection/document path).
4. Only after the mapping is confirmed, implement the read-only AccountRepository migration on `feature/tv1-phase-1` and run an Android build/test.


### 2026-11-29 – Session 1 (continued): cross-branch comparison

**Branch comparison results**
- Repository branch list currently includes `main`, `feature/tv1-phase-1`, `feature/firebase-phase-2`, `tai`, `duc`, `huy`, and `layout`.
- `feature/firebase-phase-2` is diverged from TV1. Its compared changes are Firebase configuration, Firestore/Storage rules, indexes, seed utility, workflow, and handoff documentation. This is a focused Firebase setup change; it should be reviewed/ported selectively, not merged wholesale.
- `huy` is diverged and contains a large set of additional app features: chat, KYC screens/repositories, service orders, rates, transaction history, officer customer/KYC workflows, and several ViewModels/tests. The comparison does not establish that these changes are already integrated into TV1.
- `duc` is diverged and contains an older/different UI feature set (deposit/withdraw, transfer, nearby branches, utilities, profile) plus different model/repository classes. Avoid wholesale merge because package-level architecture and models differ.
- `tai`, `main`, and `layout` compare as ancestors/behind relative to the current TV1 head in the compare response; no unique file patch was returned for those comparisons.
- No branch merge, cherry-pick, or source-code mutation was performed.

**Integration decisions**
- Firebase Phase 2 handoff and rules support root-level schema. Keep that as the chosen schema.
- `firebase-seed/README.md` documents the seed as Admin SDK demo-data setup only, not a runtime backend.
- The compared Firebase branch changes do not include a Functions/server source directory in the changed-file list. Backend remains **unverified**, not confirmed absent.
- The `huy` branch has useful feature implementations, but before porting any files inspect their dependencies, schema assumptions, rules compatibility, and overlap with TV1 files.

**Next action refined**
1. Inspect `huy` implementations for Account/Transaction/KYC/Service/Rate/ViewModel and identify candidates worth porting.
2. Inspect full seed document construction to derive exact root-level fields for `users`, `accounts`, `transactions`, and `loan_installments`.
3. Inspect all current TV1 model/calculator/repository classes and create a field mapping contract before modifying Java code.
4. Verify whether any backend exists outside this repository (deployed Functions, Cloud Run, or teammate-managed API). Until verified, do not implement balance mutation in Android.


### 2026-11-29 – Session 1 (continued): model and feature-branch compatibility audit

**Root-level seed field evidence**
- Seeded account documents include `accountId`, `ownerUid`, `type`, `number`, and account-type-specific properties (plus balances and metadata).
- Seeded transaction documents include `ownerUid`, `accountId`, `accountNumber`, `counterpartyAccountId`, `balanceBefore`, `balanceAfter`, transaction type/amount/credit/description and timestamps.
- Loan installment documents are stored in root collection `loan_installments` and include `accountId`, `ownerUid`, and `installmentNumber` (plus schedule values).
- These field names are grounded in `firebase-seed/seed.js`; inspect the complete object builders before finalizing the field mapping.

**Additional confirmed model mismatch**
- TV1 `BankAccount.java` currently uses fields such as `userId`, `accountType`, and `accountNumber`.
- Seed documents use `ownerUid`, `type`, and `number`.
- Without explicit Firestore mapping/DTO conversion or matching property names, direct `DocumentSnapshot.toObject(BankAccount.class)` will not populate those differently named fields. This is a second concrete cause of incomplete account display, even after changing the collection path.
- TV1 `AccountTransaction.java` uses presentation-oriented fields such as `title`, `dateTimeLabel`, `groupHeader`, `amount`, `status`, `category`, and millisecond `timestamp`; the seed ledger uses a different transaction shape. Introduce a persistence DTO or explicit mapper instead of assuming the existing UI model matches the ledger schema.

**Mortgage calculation**
- TV1 `FinancialCalculator.generateAmortizationSchedule()` currently calculates equal principal per period and interest on opening balance (declining-balance/equal-principal method).
- The work plan wording mentions an annuity formula. These are different repayment methods. Do not silently replace the current formula; confirm the intended method from the assignment/marking and mortgage seed fields, then test against expected examples.
- Existing saving interest functions use simple annual-rate prorating. Their assumptions (simple interest, day-count, rounding, early withdrawal) should be documented and tested.

**Huy branch compatibility**
- Huy contains reusable feature candidates (CustomerRepository, TransactionRepository, KycRepository, RateRepository, ServiceOrderRepository, ViewModels, and related screens).
- The Huy `TransactionRepository` reads root `transactions` filtered by `ownerUid`, which aligns with the root collection direction for read-only history.
- Huy `ServiceOrderRepository` performs a client-side Firestore transaction that updates account balance and writes transaction/order documents. Its own comment says the implementation avoids Cloud Functions due to Blaze plan concerns. This is **not compatible** with current TV1 Firestore rules, which deny client writes to root `accounts`, `transactions`, and `orders`. Do not port this payment implementation as-is.
- Huy `CustomerRepository` creates Auth users through a secondary Firebase app and then writes user/account/lookup/audit documents from the client. This also conflicts with current rules that deny client creation of users/accounts/audit logs. Do not port the creation flow as-is.
- Huy `KycRepository` directly creates/reviews KYC records and updates user KYC status from Android; current rules deny those writes. Its Storage upload path and file-size checks may be useful design references, but KYC state transitions must be performed by a trusted service under the chosen security model.
- Huy `RateRepository` writes rates and audit logs from the client; current rules deny those writes. Its read mapping may be a candidate after field verification.

**No code implementation yet**
- No Java/XML source file was changed in this session.
- No Firebase documents/rules were deployed or mutated.
- No branch was merged.

**Next session – implementation readiness**
1. Finish reading seed object builders and compare every persisted field with Android models.
2. Inspect the remaining `BankAccount` UI consumers and `AccountRepository` methods to identify the smallest compatible read-only migration.
3. Decide whether to add Firestore DTOs/mappers or rename model persistence fields without breaking Activity/Adapter APIs. Prefer a DTO/mapper boundary to preserve UI model compatibility.
4. Verify backend availability with the project owner/team. If none exists, agree on a trusted backend approach before financial mutations.
