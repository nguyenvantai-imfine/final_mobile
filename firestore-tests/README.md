# Firestore Rules test harness — archived

> **Owner decision (2026-12-03): Do not use Firestore Emulator for this project workflow.**
> The active app dataset is stored in the real Firebase project `ebank-final`. The Emulator has an isolated empty dataset and must not be treated as a substitute for the live Cloud Firestore data.

This directory is retained only as historical source for earlier isolated Rules test cases. It is not part of Android app execution or live Firebase verification.

## Current validation policy

- Android app: connect to the real Firebase project configured by `app/google-services.json`.
- Live data source: Cloud Firestore in project `ebank-final`.
- Do not run `firebase emulators:start`, `firebase emulators:exec`, `npm test` or the old utility test command for this project.
- The automated Emulator workflow has been removed and the package no longer exposes Emulator test scripts.
- Never point automated test fixtures at the live Firestore database. Existing user/account/ledger records must not be altered by test setup.

## Live Firestore rules

The checked-in `../firestore.rules` file is source code only. It does not become active in Firebase until explicitly deployed to project `ebank-final`. Before deployment, review the complete Rules file and confirm every existing app flow remains allowed.

From the repository root, after authenticating the Firebase CLI and confirming the selected project:

```bash
firebase projects:list
firebase deploy --only firestore:rules --project ebank-final
```

This command changes the live project's Firestore Security Rules. Do not execute it without reviewing the Rules diff and confirming that the deployment is intended.

## Login data contract

The current Android login flow supports:
- Email + password: Firebase Authentication sign-in, followed by a direct read of `users/{uid}` from live Cloud Firestore.
- Phone/account number + password: first reads `login_lookup/{phone_<normalizedPhone>}` or `login_lookup/{acc_<normalizedAccount>}`, then signs in using the mapped email.

The repository's current `login_lookup` Rules exception and seed schema are **demo-only**: a lookup document must have `isDemo=true`, a status of `ACTIVE` or `LOCKED`, and an email in the `@tdtbank.demo` domain. Do not weaken this rule to expose real customer email/phone/account mappings publicly. Supporting real customer identifiers requires a trusted server-side resolver or a different secure authentication design.

