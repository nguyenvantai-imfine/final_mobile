# TDT Bank — Trusted Customer Profile Update

## Callable contract

- Function: `updateCustomerProfile`
- Generation: Cloud Functions for Firebase 2nd gen
- Runtime: Node.js 22
- Region: `asia-southeast1`
- Android SDK: Firebase Functions, initialized with the same region.
- Authentication: required Firebase Auth ID token (provided by the callable SDK).

Request data must contain exactly these keys:

```json
{
  "fullName": "Nguyen Van A",
  "phone": "0901234567",
  "address": "Ho Chi Minh City"
}
```

No client-provided UID is accepted. The UID is taken from `request.auth.uid`.

## Server-side guarantees

1. Only an authenticated, ACTIVE CUSTOMER profile may call the function.
2. Payload keys are allow-listed. Role, status, KYC state, email, account links and other privileged fields are rejected.
3. Vietnamese phone numbers are normalized to the same `0xxxxxxxxx` convention as Android's `AuthSessionHelper.normalizePhone`.
4. The deterministic `login_lookup/phone_<normalized>` alias is checked for ownership/uniqueness.
5. The profile update, new alias write, owned old-alias deletion and audit log append are committed in one Firestore transaction.
6. The old alias is deleted only when its stored UID matches the caller.
7. Audit entries record changed field names, not the previous/new personal values.
8. Passwords are never accepted by this function or written to Firestore.

## Password change

Password change is intentionally separate from the profile callable. Android reauthenticates the current Firebase email/password user and then calls Firebase Authentication `updatePassword`. A recent-login failure is surfaced to the user. Passwords are never logged or stored in Firestore.

## Local validation

From the repository root:

```bash
cd functions
npm install
npm test
```

The current unit suite covers phone normalization, invalid phone rejection, strict field allow-listing, and name/address validation. It does not replace Firestore Emulator transaction/rules integration tests.

## Emulator

From the repository root:

```bash
firebase emulators:start --only auth,firestore,functions
```

For Android emulator testing, configure the Firebase SDK emulator endpoints in a debug-only build before calling the function. Do not ship emulator endpoints in release builds.

## Deploy

Confirm the active Firebase project first:

```bash
firebase use
firebase projects:list
```

The repository's `.firebaserc` currently selects `ebank-final`. After reviewing the selected project and installing dependencies:

```bash
cd functions
npm install
npm run build
cd ..
firebase deploy --only functions:updateCustomerProfile
```

Cloud Functions deployment may require the Firebase project to be on the Blaze plan and the required Google Cloud APIs/billing to be enabled. Deployment is a live cloud change; it must be run only after confirming the intended project and billing configuration.

## Important existing login lookup limitation

The current Firestore Rules intentionally permit unauthenticated direct reads from `login_lookup` only for fabricated `@tdtbank.demo` records marked `isDemo: true`. This callable preserves that demo marker only for those seeded demo accounts. It does not broaden pre-auth access to real phone aliases. A production phone-login resolver requires a separately designed authenticated/abuse-protected resolution endpoint; do not loosen the Rules to expose real customer phone identifiers.


## T25 cash transaction Functions — historical / no longer used

> Historical backend design only. The current Android T25 flow no longer calls these functions, and they are no longer exported from `src/index.ts`. Do not deploy them as part of T25.

- createCashTransactionChallenge: authenticated active Customer requests a 60-second OTP challenge for an owned ACTIVE demo Checking account and positive integer VND amount.
- registerCashOtpFailure: records invalid OTP attempts and locks a transaction challenge after three.
- executeCashTransaction: requires recent Firebase Phone Auth reauthentication with the profile phone and executes the debit/credit atomically.

The execute function checks account ownership/status, demo-only scope, available balance for withdrawals, configured daily amount limit and challenge state. It updates both ledger balance and available balance, writes a transaction record, consumes the OTP challenge, stores an idempotency result, updates a server-only daily counter and appends an audit record in one Firestore transaction.

Android Phone Authentication must be enabled and configured with test phone numbers before device testing. First-use phone linking is followed by a separate OTP for the actual transaction. Functions are source-only and not deployed; deployment may require Blaze billing. The T25 UI intentionally does not claim real VNPay/Stripe settlement or ATM/card payout; those remain deferred to T35.


### Historical first-use phone-linking design (superseded)

If a signed-in Customer's Firebase Auth account has no linked phone provider, Android first creates a server challenge and then links the profile phone using Firebase Phone Auth. Incorrect link OTP entries are counted by the server challenge. After linking succeeds, Android creates a fresh cash-transaction challenge and requires a second SMS OTP before execution. This avoids treating the phone-link OTP itself as the financial transaction approval.

The configured config/limits.maxOtpAttempts is bounded by the server (1–5); the demo seed sets it to 3. The challenge validity is 60 seconds. Configure Firebase Phone Authentication and test numbers before device testing.




## T25 status update — 2026-11-30

The Android T25 demo flow no longer calls Cloud Functions. The three historical callable implementations in `src/cashTransactions.ts` are no longer exported from `src/index.ts`, so they are not part of the deployed Functions API. The T12 `updateCustomerProfile` export remains.

T25 now uses a six-digit OTP generated and displayed inside the Android app, then performs a Firestore transaction that updates an owned demo Checking account and creates the matching ledger entry. The Firestore Rules source constrains the paired writes; Rules deployment and Emulator/device verification are still pending.

The in-app OTP is client-generated and is not production-grade security. This path is only for fabricated coursework/demo accounts. Do not use it for real funds.
