# TDT Bank — Remaining Firebase Callable Functions

This folder contains only callable functions that are still used by non-eKYC application features.

## Retained functions

- `updateCustomerProfile`: validates editable Customer profile changes and maintains the demo phone login lookup.
- `createCashTransactionChallenge`, `registerCashOtpFailure`, `executeCashTransaction`: retained historical callable exports for compatibility; the current Android demo transaction flow uses its own Firestore path and does not call these.
- `createOfficerCustomerProfile`, `updateOfficerCustomer`, `setOfficerCustomerStatus`: Officer customer-management operations still use these callables.

## Face eKYC has been removed from Functions

The previous eKYC callables (`registerCustomerKyc`, `submitCustomerFaceKyc`, and `reviewCustomerKyc`) and their FPT AI / Firebase Storage implementation have been removed from this source tree and are no longer exported from `src/index.ts`.

The new face enrollment and Officer review flow is Android + Cloud Firestore only:

- CameraX captures a still image.
- Android ML Kit detects/crops the face and encodes a small JPEG as Base64.
- The Customer writes `biometric_faces/{uid}` with `PENDING_REVIEW`.
- Officer directly reviews the Firestore image and updates the constrained decision fields.
- No eKYC callable, FPT AI API, video upload or Firebase Storage object is used.

The remaining callable functions are separate from face eKYC. Firebase Cloud Functions deployment can require Blaze billing. Do not attempt to deploy Functions from a Firebase Spark project; the new eKYC flow does not require Functions deployment.

## Local build and tests

From the repository root:

```bash
cd functions
npm ci
npm test
```

Cloud Functions deployment is a live cloud change and must only be run by the Project Owner after verifying the Firebase project and billing configuration.
