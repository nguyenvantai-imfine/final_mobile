# Face-only KYC — Firestore Base64 implementation

## Scope and current architecture

The Customer face enrollment flow is intentionally self-contained on Android and Cloud Firestore:

1. The Customer signs in and accepts the face-data processing consent.
2. CameraX captures one still image from the front camera. The flow does not record or upload a video.
3. `FaceImageProcessor` reads EXIF orientation, applies the rotation, detects the largest face with ML Kit, crops it with bounded padding, resizes it to at most 200 × 200 pixels and compresses it as JPEG.
4. JPEG bytes are encoded with `Base64.NO_WRAP`. The processor/repository enforce a Base64 limit of 409,600 characters and a JPEG limit of 307,200 bytes before Firestore write.
5. The Customer creates or resubmits `biometric_faces/{uid}` with `kycStatus: PENDING_REVIEW`.
6. An Officer reads the face image from that same Firestore document, inspects it and updates only the review fields to `APPROVED` or `REJECTED`.
7. Customer home/profile screens read KYC state from `biometric_faces/{uid}.kycStatus`. High-value transaction rules (amount `>= config/limits.highValueThreshold`, currently seeded as 10,000,000 VND) additionally require that the authenticated customer's biometric document is `APPROVED`.

The eKYC flow does **not** call FPT AI, Firebase Storage or a Cloud Function. It uses direct authenticated Firestore client writes governed by `firestore.rules`.

## Important biometric capability boundary

The current implementation performs **face detection and image cropping only**. ML Kit Face Detection locates a face; it does not identify a person, create a face embedding, compare two faces or prove liveness.

The existing high-value camera screen still runs a local blink/head-turn interaction challenge. It now first checks that the Customer has an Officer-approved `biometric_faces/{uid}` record. That check plus the local challenge is a demo gate; it is **not** a comparison between the new camera image and the stored enrollment image.

There is currently no MobileFaceNet/TFLite model asset in the repository. Do not claim face-template matching works until a model with verified redistribution rights, known preprocessing/input dimensions and test thresholds is selected, integrated and tested. Do not add arbitrary model weights of unclear origin.

## Firestore document schema

Path: `biometric_faces/{uid}`

| Field | Type | Purpose |
|---|---|---|
| `userId` | string | Must equal the document UID |
| `faceBase64` | string | Cropped JPEG encoded as Base64 without line breaks |
| `width`, `height` | integer | Actual output dimensions, each 1–200 |
| `jpegSizeBytes` | integer | Size of compressed JPEG bytes |
| `sha256` | string | SHA-256 digest of the JPEG bytes |
| `mimeType` | string | `image/jpeg` |
| `schemaVersion` | integer | Current schema version `1` |
| `consentAccepted` | boolean | Must be `true` |
| `consentVersion` | string | Version of the consent text |
| `kycStatus` | string | `PENDING_REVIEW`, `APPROVED`, `REJECTED` |
| `submittedAt`, `updatedAt` | timestamp | Server timestamps |
| `reviewedBy` | string/null | Officer UID after review |
| `reviewedAt` | timestamp/null | Server timestamp after review |
| `reviewNote` | string | Officer note; required (at least 5 chars) on rejection |

The Base64 string is not encryption. Treat the image as sensitive biometric data. Do not put face images or Base64 values in logs, analytics, crash reports or issue descriptions.

## Firestore Rules behavior

- Customer may create only their own valid document with `PENDING_REVIEW`.
- Customer may resubmit only after the prior record was `REJECTED`; resubmission resets review fields.
- Customer cannot read another customer's biometric record, list the collection, or set an approval state.
- Active Officer may list/read biometric documents and may update only `kycStatus`, `reviewedBy`, `reviewedAt` and `reviewNote` while a record is pending.
- Officer cannot modify `faceBase64`, image metadata or consent values through the review update.
- High-value ledger rules require an existing `biometric_faces/{request.auth.uid}` document with `kycStatus == APPROVED` whenever `faceVerified == true`; the threshold is inclusive.
- The legacy `kyc/{uid}` collection remains read-only for compatibility with old records/screens. New submissions and Officer decisions use `biometric_faces/{uid}`.

These client-side Officer writes are suitable for the current demonstration scope, but they are not equivalent to a trusted server-side approval workflow. A modified client can still attempt to forge an on-device challenge result.

## Firebase Spark configuration

Normal debug builds are configured to use the Firebase project endpoints:

```properties
# gradle.properties
useFirebaseEmulators=false
```

No Firebase Emulator needs to run for the new eKYC flow. To use a local Emulator intentionally, pass `-PuseFirebaseEmulators=true` at build time and run the required local services.

Cloud Firestore still enforces its per-document maximum size of 1 MiB. The implementation's 409,600-character Base64 ceiling plus the metadata fields is deliberately below that document limit. Keep images compact; do not store video or multiple historical selfies in the same document.

The Firebase Functions SDK remains in the Android project because separate Officer customer-management operations still call their own functions. The new face-enrollment/review flow does not invoke those functions. Other pre-existing features that call Cloud Functions may have separate plan/billing requirements and are outside this eKYC change.

## Validation checklist

1. Build Android: `./gradlew --no-configuration-cache :app:assembleDebug`.
2. Run Android unit tests: `./gradlew :app:testDebugUnitTest`.
3. Run Firestore Rules Emulator tests from `firestore-tests/`: `npm ci && npm test`.
4. On a test Customer account, submit an image and confirm a compact `biometric_faces/{uid}` record with `PENDING_REVIEW`.
5. Confirm the Customer app reads the saved status and cannot resubmit while pending/approved.
6. Sign in as an Officer, inspect the decoded Firestore image, approve/reject, and verify only review fields change.
7. Confirm a Customer with a pending/rejected/missing face record cannot pass the high-value Firestore Rules gate; confirm an approved record is required.
8. Test amount below, exactly equal to and above the configured threshold for each relevant transaction type.

**Source status:** the changes in this branch have not yet been proven by an Android build, Firestore Emulator test run or device acceptance. Do not deploy Firestore Rules or use real customer biometric data until those checks, consent and retention requirements are reviewed by the Project Owner.
