# Face-only KYC — live Cloud Firestore implementation

## Firebase connection target

The Android application connects to the **real Firebase project `ebank-final`**, not a local Emulator.

The repository is configured consistently:

- `app/google-services.json` has `project_id: ebank-final`.
- `.firebaserc` selects `ebank-final` as the default Firebase project.
- `TdtBankApplication` checks the initialized Firebase project's ID at startup and fails fast if it is not `ebank-final`.
- `TdtBankApplication` initializes Firebase Auth and Cloud Firestore using the SDK's default cloud endpoints. There is no `useEmulator()` call or Emulator host in the Android app.
- `app/build.gradle.kts` has no Emulator build flag and keeps cleartext HTTP disabled.
- Root `firebase.json` contains no Emulator or Firebase Storage configuration.

Do not add `useFirebaseEmulators`, `10.0.2.2`, `FIRESTORE_EMULATOR_HOST` or Firebase Emulator endpoints back into normal Android execution.

## Face enrollment and Officer review

1. The Customer signs in with Firebase Authentication and accepts the face-data consent.
2. CameraX captures one still image from the front camera. No video is recorded.
3. `FaceImageProcessor` reads EXIF orientation, rotates the image, detects the largest face with ML Kit, crops it with bounded padding, resizes it to at most 200 × 200 pixels and compresses JPEG.
4. JPEG bytes are encoded with `Base64.NO_WRAP`. The image processor/repository enforce the 409,600-character Base64 ceiling and 307,200-byte JPEG ceiling before writing.
5. The Customer writes `biometric_faces/{uid}` with `kycStatus: PENDING_REVIEW` and mirrors `users/{uid}.kycStatus = PENDING` in the same Firestore batch.
6. An Officer reads the Base64 image from the same Cloud Firestore document, reviews it, and changes only review fields to `APPROVED` or `REJECTED`. The user status mirror is written in the same batch.
7. Customer home/profile screens read the KYC state from `biometric_faces/{uid}` (with the user document retained as a display mirror).
8. High-value transaction rules use the inclusive configured threshold and require the canonical biometric document to be `APPROVED`.

This eKYC flow does not call FPT AI, Firebase Storage or a Cloud Function. It uses direct authenticated Firestore writes governed by `firestore.rules`.

## Firestore document

Path: `biometric_faces/{uid}`.

| Field | Purpose |
|---|---|
| `userId` | Must equal the authenticated Customer UID |
| `faceBase64` | Cropped JPEG represented as Base64 |
| `width`, `height` | Image dimensions, each 1–200 |
| `jpegSizeBytes` | Compressed JPEG size |
| `sha256` | SHA-256 digest of the JPEG bytes |
| `mimeType`, `schemaVersion` | `image/jpeg`, schema `1` |
| `consentAccepted`, `consentVersion`, `consentAcceptedAt` | Consent record |
| `kycStatus` | `PENDING_REVIEW`, `APPROVED`, `REJECTED` |
| `submittedAt`, `updatedAt` | Server timestamps |
| `reviewedBy`, `reviewedAt`, `reviewNote` | Officer review metadata |

The Base64 string is not encryption. Treat the face image as sensitive biometric data. Do not put images or Base64 values into logs, analytics, crash reports or issue descriptions.

## Firestore authorization

- Customer can create only their own valid `PENDING_REVIEW` document.
- Customer can resubmit only after rejection.
- Customer cannot read another Customer's face document, list the collection or approve their own record.
- Active Officers can read/list face records and update only review metadata on a pending record.
- The customer profile status mirror and biometric document must be updated together as an atomic Firestore batch.
- High-value ledger writes require the authenticated Customer's face document to have `kycStatus == APPROVED`.
- The legacy `kyc/{uid}` path is read-only for compatibility.

## Project Owner's live-data validation policy

The active dataset is stored in Cloud Firestore project `ebank-final`. The local Firestore Emulator has an isolated empty dataset and must not be used as a substitute for live data.

- Do not run `firebase emulators:start`, `firebase emulators:exec`, `npm test` or old Firestore utility test commands for this project workflow.
- `firestore-tests/` is retained as historical test source only. Its README/package scripts reflect the archived state.
- Never point automated test fixtures or rules-disabled test setup at live Firestore.
- Android build and JVM unit tests can run without an Emulator. Actual Firestore round-trip validation must use an explicitly designated demo account and a safe test record, never an existing customer record.

### Build locally

From the repository root:

```bash
bash ./gradlew --no-daemon --no-configuration-cache :app:assembleDebug
bash ./gradlew :app:testDebugUnitTest
```

When launching the app, the startup guard confirms that Firebase SDK configuration points to `ebank-final`. A successful build only proves compilation; a live login/read/write still depends on the real Firebase Auth users, Cloud Firestore database and deployed Security Rules.

### Deploying Firestore Rules

The checked-in `firestore.rules` is source code. It is **not automatically deployed** to the live Firebase project. The Project Owner must review the complete Rules diff and confirm that all existing banking flows remain authorized. After that review and explicit deployment approval, the command is:

```bash
firebase projects:list
firebase deploy --only firestore:rules --project ebank-final
```

This changes live Cloud Firestore permissions. No deployment is performed by this implementation branch.

## Biometric capability boundary

ML Kit Face Detection locates and crops a face. It does not identify a person, generate an embedding, compare two faces or prove liveness.

There is no verified MobileFaceNet/TFLite model asset in this repository. The existing high-value camera flow performs a local blink/head-turn interaction challenge after checking Officer approval, but does not compare the live camera face with the enrolled image. This remains coursework/demo functionality, not production-grade biometric authentication.

**Validation status:** Android CI build/unit tests have been run on the feature branch. No live Firestore round-trip, real customer biometric write, Firestore Rules deployment or physical-device camera acceptance is claimed here.
