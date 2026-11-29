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
