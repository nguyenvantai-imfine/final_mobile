# TDT Bank – Firebase Phase 2 Handoff

## Scope

Firebase-only setup ported selectively from branch `tai` to a feature branch based on `main`. No UI/business modules from `tai` are merged. **Deployment update (2026-11-30):** the Project Owner later deployed only `firestore.rules` to `ebank-final`; see Deployment status below.

## Files

- `firebase.json`: Firestore/Storage rules references and local Emulator Suite ports.
- `.firebaserc`: default project alias `ebank-final`; always verify before deployment.
- `firestore.rules`: root-level Firestore collections aligned to `ERD_TDT_BANK_COMPLETE.mmd`.
- `firestore.indexes.json`: composite indexes for transaction, order, account, loan-installment and KYC queries.
- `storage.rules`: private KYC image path rules; Storage must be enabled before deployment.
- `firebase-seed/`: Admin SDK seeder, dry-run by default, apply only with `--apply`.
- `.gitignore`: excludes Service Account files, `.env`, and `node_modules`.

## Data model alignment

The seed script writes root collections `accounts/{accountId}` and `transactions/{txId}`, as defined by the approved ERD. This intentionally differs from branch `tai`'s existing Android `AccountRepository`, which currently reads `users/{uid}/accounts/{accountId}/transactions/{txId}`. The Android repository migration is a separate implementation step and must be completed before the app's account screens are expected to consume these root-level records.

The current `main` login flow reads `login_lookup/{lookupId}` and expects fields `email` and `status`; the seed script writes those fields plus `uid`, `identifierType`, `normalizedValue`, and `isDemo`. Email is used directly with Firebase Auth. Phone and each linked account number resolve to the same canonical email, UID and password.

## Security model

- Client writes to financial balances, ledger, orders, KYC review, OTP and audit logs are denied.
- Users read their own profile; active Officers can read administrative data. Active Customers may update only `fullName` and `address` on their own `users/{uid}` document when the stored profile is ACTIVE/CUSTOMER. Client create/delete and edits to phone, email, role, status, account identifiers, KYC, account links and financial fields remain denied.
- Phone remains a login alias and is read-only in the current Spark-compatible Customer profile screen. A phone change requires a trusted uniqueness + `login_lookup` synchronization design; do not edit the user phone field directly.
- Client chat writes are limited to user-authored messages.
- `login_lookup` supports unauthenticated direct document `get` only because the current login implementation resolves an alias before Auth sign-in. It is acceptable only for fabricated `@tdtbank.demo` data. Do not store real person identifiers there.
- KYC image uploads are constrained to the owner's path or an active Officer and image types JPEG/PNG/WebP under 5 MiB. Storage rules reference Firestore and may prompt Firebase to authorize the Storage Rules service agent.
- Firebase Admin SDK bypasses Firestore Security Rules. Keep the Service Account JSON local and never commit it or bundle it in the APK.

## Validation performed locally

- JSON syntax checked for `firebase.json`, `.firebaserc`, `firestore.indexes.json`, and `firebase-seed/package.json`.
- Node syntax checked with `node --check firebase-seed/seed.js`.
- Owner-reported local Firestore Rules Emulator run passed 19/19 tests using isolated project ID `demo-tdt-bank` (2026-11-30).
- Firebase Console provider/database/bucket state has not been verified.

## Deployment status — 2026-11-30

- Target project: `ebank-final` (project number `572197436193`).
- Owner ran `firebase deploy --only firestore:rules --project ebank-final` from `feature/tv1-phase-1`.
- Firebase CLI reported that `firestore.rules` compiled successfully, was released to Cloud Firestore, and `Deploy complete!`.
- **Only Firestore Security Rules were deployed.** Firestore indexes, Cloud Functions, Storage Rules and Hosting were not deployed by this command.
- The 19/19 Emulator result validates the checked-in Rules locally; the CLI deployment output separately confirms that Rules were released to the live project.
- Android profile edit persistence after deployment remains pending Owner device verification. Do not assume the app flow is fixed until name/address edits are saved and reread successfully.

## Deployment safeguards

1. Verify that project `ebank-final` is the intended demo project.
2. Enable Email/Password Authentication and confirm Firestore exists.
3. Review current live Firestore/Storage Rules before replacing them.
4. Run Emulator Suite Rules tests before any future Rules change/deployment.
5. Deploy only the intended component (for example, `firebase deploy --only firestore:rules --project ebank-final`). Deploy Storage rules only after Storage is enabled and billing requirements are understood.
6. Run the seed dry-run, review counts, then run `node seed.js --apply` with a local Service Account key.

## Important compatibility follow-up

The approved ERD uses root-level `accounts` and `transactions`. The current `main` dashboard still displays a hardcoded aggregate balance and the `tai` branch AccountRepository uses nested subcollections. Do not assume account UI is migrated merely because the database seed completes. That code migration belongs to the subsequent app-integration phase.


## T14 sample data status and safe execution handoff (2026-11-30)

The existing firebase-seed folder is the T14 seed deliverable. Source audit on feature/tv1-phase-1 confirms it plans:
- 2 Officer + 12 Customer Firebase Authentication users and matching users documents (11 active Customers, 1 locked Customer).
- 28 root accounts: 12 Checking, 12 Saving and 4 Mortgage accounts.
- 396 sample transactions; 72 demo orders; 12 KYC docs; 96 chat messages; 48 mortgage installments.
- 42 login_lookup records; 24 account_lookup records; 12 service catalog records; 8 simulated HCMC branches; 8 banks; 4 savings rates; 16 demo audit logs; 1 config document.
- Total planned Firestore documents: 781. Total Firebase Auth users: 14.

The eight branch names/addresses/coordinates are illustrative demo records only, not verified TDT Bank offices. Every seeded data family is fabricated and intended for coursework/demo use.

The seed script is dry-run by default. Run node seed.js from this folder to print the plan without writing to Firebase. The script requires node seed.js --apply to perform writes, checks that the Admin Service Account belongs to ebank-final, and refuses an empty/placeholder/short demo password. Existing Auth account passwords are preserved unless RESET_DEMO_PASSWORD=true; leave that setting false unless explicitly approved.

T14 hardening: current Firestore Rules permit unauthenticated login_lookup document get only for demo emails ending @tdtbank.demo. seed.js now enforces DEMO_EMAIL_DOMAIN=tdtbank.demo at apply time to prevent an incompatible domain override. Commit: 2be067df1a9ba111e8545dfde158c4dc8e5067a3.

Validation remains pending after the latest domain-guard patch: run node --check seed.js and node seed.js (dry-run). No --apply was run in this session. Do not run --apply, create Auth users, or write Firestore documents until the Project Owner separately approves the live seed operation and confirms credentials/project target. Keep Service Account JSON and .env local and untracked.


## T25 cash transaction Functions — source-only status (2026-11-30)

Three Callable Functions were added in functions/src/cashTransactions.ts:
- createCashTransactionChallenge: verifies an active Customer, owned active demo Checking account and profile phone; stores a server-only 60-second OTP challenge.
- registerCashOtpFailure: increments incorrect attempts and locks the challenge after three.
- executeCashTransaction: requires a recent Firebase Phone Auth token for the same phone and atomically checks and mutates the account + ledger.

Atomic write set: accounts/{accountId} balance + availableBalance, transactions/{txId}, otp/{challengeId} used status, cash_transaction_requests/{uid_key} idempotency result, transaction_limits/{uid_date} daily counter and audit_logs/{logId}. The latter two server-only collections remain inaccessible to clients under the default-deny Rules. The deployed Firestore Rules have not been modified.

Important scope limitation: all cash mutations are restricted server-side to accounts.isDemo == true. T25 is a demo ledger exercise, not a real bank cash-in/cash-out rail. VNPay/Stripe and external withdrawal settlement remain out of scope pending T35.

Source added; no Functions deployment, Auth provider configuration, data write, Rules change or billing change has been performed. Before deployment, run cd functions && npm install && npm test, test with Auth/Firestore/Functions Emulators, confirm Phone Authentication and test numbers, verify project ebank-final and confirm billing. Cloud Functions deployment may require Blaze.

The T14 seed config otpValiditySeconds was aligned from 300 to 60 seconds for the T23/T25 flow. Existing data is not modified by this source change; rerun only the dry-run to inspect. Do not run seed --apply without separate Owner approval.


### T25 validation addendum — 2026-11-30

First-use phone linking is now preceded by a backend OTP challenge so wrong phone-link codes are counted server-side. Once linked, a second fresh challenge and SMS OTP are required for the financial transaction. maxOtpAttempts comes from config/limits (demo seed value 3). T25 UI labels and server restrictions keep the flow demo-only.

An isolated compile and six Node tests for the pure input/phone/idempotency validator passed 6/6. This does not establish that the full Functions package, Android app or live Firebase flow builds/runs. Full package tests, Auth/Firestore/Functions Emulator verification, Android Gradle tests and device acceptance remain pending. No live deployment or data change occurred.




## T25 simplified flow update — 2026-11-30

The Owner changed T25 to a demo-only in-app OTP flow to avoid phone-number and Blaze/Cloud Functions requirements:
- Android locally generates a six-digit OTP and displays it in the OTP screen's in-app notification panel (60-second expiry, three attempts, resend).
- Android then runs one Firestore transaction to update the owned demo Checking account's `balance` and `availableBalance`, preserve `holdAmount`, and append the matching `transactions` ledger row.
- Firestore Rules source has been updated to allow only the matching atomic account+ledger write for an ACTIVE Customer's own ACTIVE demo Checking account. The paired records are linked by `lastTransactionId` and checked with `getAfter()`.
- The T25 callable exports were removed from `functions/src/index.ts`; T12 `updateCustomerProfile` remains exported. T25 Cloud Functions are no longer needed or called by the app.

**Deployment state:** Rules source is updated but not deployed. No live balances/data, Firebase Authentication phone provider, Cloud Functions, billing or other Firebase settings were changed.

**Security limitation:** This is not real OTP delivery. The code is generated and checked in the Android client, so a modified client can bypass it. Use only fabricated demo accounts; do not use for real money or production banking.

This update supersedes the earlier T25 source-only Callable/Phone Auth handoff above. Android build, Rules Emulator and device tests are pending.


## T25 Firestore Rules deployment confirmation — 2026-11-30

- The Owner reports that the updated repository Firestore Rules were successfully deployed to the live Firebase project `ebank-final`.
- After deployment, the Owner confirmed the Customer demo deposit confirmation succeeds; the earlier `PERMISSION_DENIED: Missing or insufficient permissions` error no longer blocks that tested path.
- This is Owner-reported evidence. No independent Firebase Console inspection or live-document read was performed by the Coordinator in this update.
- Do not infer that all T25 cases have passed. Withdrawal, insufficient available balance, incorrect/expired OTP, resend, concurrent/replayed requests and ledger reconciliation still need separate evidence.
- The deployed client-write exception is strictly demo-only. The OTP is generated and verified in the Android client and is not trusted production 2FA. Do not use for real funds.
- Only Firestore Rules were deployed; this does not imply deployment of Functions, Storage Rules, indexes or Hosting. No seed apply, balance reset, Auth provider change or billing upgrade is reported.

## T26 internal transfer — implementation handoff

- Workbook: `Ke_hoach_Mobile_Banking_18-28_11(1).xlsx`, sheet `Lộ trình`, row 30.
- Requirement: choose an internal recipient account, review/confirm the transfer, and pass the existing demo OTP step. Planned effort 4 hours; dependencies T24 and T23; acceptance: internal transfer works correctly.
- Existing `activity_internal_transfer.xml` is a UI starting point only. Audit its bindings, navigation, recipient lookup, account schema and existing confirmation/OTP/result screens before coding.
- Proposed coursework-only contract: transfer between ACTIVE demo Checking accounts; validate owner/source, recipient, amount, available balance and self-transfer; atomically debit source, credit destination and create reconciled immutable sender/recipient ledger rows sharing a transfer ID.
- Any new Firestore Rules must validate the complete atomic transfer pair and both account deltas, while denying arbitrary client balance or ledger writes. Do not deploy changed Rules without explicit Owner approval.
- Local in-app OTP is demo-only and bypassable. No trusted backend, production 2FA, interbank rail or real-money settlement is implied.


### T26 source audit — 2026-11-30
- Existing transfer form, confirmation, OTP and generic result XML layouts are present, but the TV1 branch has no internal-transfer Activity/repository and no Manifest registration for that flow.
- `account_lookup` exposes the destination account ID, owner UID and masked owner name only; it does not expose destination balance/type. Do not loosen `/accounts` read permissions to reveal another customer's financial data.
- Proposed demo contract: use a sender-owned ACTIVE demo Checking account and a recipient ACTIVE demo Checking account; atomically debit source, increment destination, and create paired immutable TRANSFER_OUT / TRANSFER_IN ledger records. Validate the complete pair with Firestore Rules and Emulator tests.
- Keep the T25 local OTP behavior demo-only. Do not deploy any new Rules until the Owner reviews and explicitly approves.


### T26 implementation source update — 2026-11-30
- Implemented source on `feature/tv1-phase-1`: internal transfer form, account lookup, confirmation, reused local demo OTP, paired transfer repository, and success receipt.
- Transfer transaction reads only the sender's own Checking account. The recipient's account is updated using atomic increments and validated by Rules via `get()` / `getAfter()`; the client does not read the recipient's private account balance.
- Each transfer creates paired `TRANSFER_OUT` and `TRANSFER_IN` ledger records with a shared transfer ID. Rules deny incomplete or mismatched pairs.
- Added Rules Emulator tests, but they have **not yet been executed**. Gradle/JUnit and device tests are also pending.
- Updated Rules are repository source only and have **not been deployed** to `ebank-final`. Do not deploy until Owner reviews the test results and explicitly approves.
- Demo OTP is local/on-device and bypassable. This is not production-grade 2FA and must not be used for real money.


## T28 savings-rate update Rules — source-only update (2026-12-01)

- Added narrow client Rules for an active Officer to update an existing active demo `rates/{rateId}` document where `productType == SAVING`.
- The update must change only `annualRateBps`, `effectiveFrom`, `updatedAt`, `updatedBy` and `lastAuditLogId`; rate is constrained to 1–3000 basis points.
- The same atomic Firestore transaction must create one immutable `audit_logs/{logId}` document with actor, action, target, reason, and matching before/after values. Rules reject an orphan rate update, an orphan audit create, and a mismatched pair.
- Customers may still read active rates but cannot update them or create audit records. Audit update/delete remain denied.
- Android implementation is in `InterestRateRepository.java` and `OfficerInterestRateActivity.java`; six T28 Rules Emulator tests were added.
- Customer savings detail reloads the account and resolves its `rateId` against active `rates`, so reopening a demo saving account that references the edited rate should display the updated rate.
- **Deployment state:** T28 Rules are committed on `feature/tv1-phase-1` only. The Owner previously deployed T26 Rules to `ebank-final`, but that does not include this T28 change. No T28 Rules deployment, Functions deployment, Storage deployment, seed apply, or live data mutation has occurred.
- Run `cd firestore-tests && npm test` and Android Gradle build/unit tests before deploying. After successful tests and Owner approval, deploy only `firebase deploy --only firestore:rules --project ebank-final`.
- Demo limitation: changing a shared rate document affects all demo accounts that reference that rateId. This does not implement production contractual rate versioning.

 
## T30 high-value face-check Rules — source-only update (2026-12-01)

- Added faceVerificationMatchesThreshold(amount, faceVerified), which reads config/limits.highValueThreshold and requires faceVerified=false below the threshold and true at/above it.
- Cash transaction creation and paired internal transfer ledger validation both enforce the configured flag. Both rows of an internal transfer must carry the same face flag.
- The Rules Emulator fixture now seeds config/limits.highValueThreshold = 10000000; seven T30 tests cover missing/valid flags, exact threshold, low-value regression and both transfer cases.
- Android loads the same config before OTP generation. High-value transaction path opens the T29 CameraX/ML Kit challenge and only starts the in-app OTP flow after a successful camera challenge and capture result.
- T29 camera image stays temporarily in app cache and is deleted when the Activity exits. No Storage upload or KYC document write occurs in T29/T30.
- **Deployment state:** T30 Rules are committed to feature/tv1-phase-1 only. Owner deployment of earlier T26 Rules does not include T28/T30. No T30 Rules deployment, Functions/Storage deployment, seed apply or live data mutation occurred.
- Run Android Gradle assemble + JUnit and cd firestore-tests && npm test before deploying. After successful Rules tests and Owner approval, deploy only firebase deploy --only firestore:rules --project ebank-final.
- Security limitation: Rules validate a client-supplied boolean, not proof of trusted ML Kit execution. A modified client can forge the flag. Do not use this as production biometric authentication; a real implementation needs trusted server-side verification/attestation and anti-spoof controls.


## Owner validation update — Android build passed (2026-12-01)

- Owner-reported `./gradlew :app:assembleDebug`: **BUILD SUCCESSFUL**.
- Owner-reported `./gradlew :app:testDebugUnitTest`: **BUILD SUCCESSFUL**.
- Rules Emulator suite and device acceptance are still pending.
- The supplied shell transcript changes directory with `cd ..` from the repository root before invoking `firebase deploy`. No deploy output/result is included, so do not treat T28/T30 Rules as deployed. Return to `final_mobile`, run `cd firestore-tests && npm test`, and only deploy from the repository root after tests pass and the Owner approves.

## T30 face-only completion correction — source-only (2026-12-01)

- High-value demo transaction no longer requires the local OTP after the face challenge. A successful CustomerEkycFaceActivity result now immediately calls the shared transaction execution path; only Firestore success navigates to the receipt.
- Low-value demo transactions continue to use the local OTP.
- Cash and transfer ledger flags now record the actual selected demo path: high-value face-only = faceVerified:true, otpVerified:false; low-value OTP = faceVerified:false, otpVerified:true.
- Rules require otpVerified == !faceVerified and continue to validate face flag against configured threshold. Both paired transfer ledger rows must carry matching flags.
- Two negative Emulator tests were added for high-value transactions that incorrectly mark OTP as verified.
- These Rules changes are source-only until the full Emulator suite passes and the Owner approves deployment. Previous Gradle success predates this correction.
- Never use the client-side face challenge/boolean as trusted biometric proof for real funds or production banking.

## T33 Phase 2 — KYC registration callable source update (2026-12-02)

- Added `functions/src/kyc-validation.ts` and `functions/src/kyc.ts`; exported `registerCustomerKyc` from `functions/src/index.ts`.
- The callable validates an authenticated, non-disabled ACTIVE OFFICER and an ACTIVE CUSTOMER; checks the private Storage object path belongs to that Customer; requires an existing JPEG object smaller than 5 MiB; and atomically writes `kyc/{uid}`, mirrors `users/{uid}.kycStatus = PENDING`, and creates a `REGISTER_KYC` audit event.
- Android now uses the Firebase Storage SDK to upload its temporary capture and then invokes the callable. It does not write KYC or audit documents itself. The callable stores a Storage path, not a public download URL.
- Added Node built-in unit tests under `functions/test/kyc-validation.test.js` for the payload validator. Owner reports the full Functions package build and all 18 Node tests passing under Node `v22.23.5`; the dependency tree now resolves only `uuid@11.1.1`, `npm audit` reports 0 vulnerabilities, and `functions/package-lock.json` is committed. Full Functions/Firestore/Storage Emulator integration is pending.
- `npm run serve` now starts Auth, Firestore, Functions and Storage Emulators.
- `storage.rules` and `firestore.rules` are unchanged in this task. No Firebase Rules or Functions were deployed and no live data was modified.
- The handoff still records only Firestore Rules deployment to `ebank-final`; do not infer that Storage Rules or Functions are deployed.
- Cloud Functions for Firebase requires the Blaze plan. Do not link billing, upgrade the project or deploy Functions without separate explicit Project Owner approval. Refer to the current [Firebase pricing plan documentation](https://firebase.google.com/docs/projects/billing/firebase-pricing-plans).
- Added an opt-in debug Emulator switch: build with `-PuseFirebaseEmulators=true` to route Android Auth, Firestore, Functions and Storage SDKs to the local Emulator Suite; cleartext HTTP is allowed only in that opted-in Debug variant. It is off by default; see `docs/T33_T34_PHASE_1_HANDOFF.md` for ports and the test sequence.
- The authoritative eKYC implementation and test checklist is `docs/T33_T34_PHASE_1_HANDOFF.md`. T34 review remains blocked until T33 Phase 2 is tested and accepted.

### Billing requirement clarification — verified 2026-12-02

- Firebase's current official documentation states that Cloud Storage for Firebase requires the Blaze plan; this became effective on **2026-02-03**. Projects on Spark lose read/write access to Storage buckets, and Storage API calls may return HTTP 402/403.
- Cloud Functions for Firebase also requires Blaze.
- Therefore, if `ebank-final` is still on Spark, the T33 Phase 2 live Firebase Storage + callable flow is blocked until the Project Owner explicitly approves linking Cloud Billing/upgrading. No upgrade or billing linkage was performed.
- Source development and local Emulator work may continue without changing the live project. Emulator integration remains pending.
- References: [Cloud Storage billing requirement](https://firebase.google.com/docs/storage/faqs-storage-changes-announced-sept-2024), [Firebase pricing plans](https://firebase.google.com/docs/projects/billing/firebase-pricing-plans), [Cloud Functions FAQ](https://firebase.google.com/docs/functions/faq-and-troubleshooting).

