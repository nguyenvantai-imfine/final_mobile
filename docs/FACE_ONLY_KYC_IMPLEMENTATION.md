# Face-only KYC implementation

## Scope

This flow implements the agreed option B:

- The authenticated Customer records a short selfie video and one selfie image.
- Android processes the selfie on-device: EXIF rotation, ML face detection, largest-face crop, 12% padding, resize and JPEG compression.
- The compact cropped JPEG is stored as Base64 in `biometric_faces/{uid}` in Cloud Firestore. The callable validates the stored JPEG and snapshots it into `kyc/{uid}.faceBase64` at submission time.
- Only the video is stored in private Firebase Storage and sent server-to-server to FPT AI Reader Liveness v3.
- The Firestore face snapshot and provider liveness result are supporting evidence only. An Officer makes the final decision manually.
- No CCCD capture, OCR, NFC, ID-to-face matching, or reference portrait comparison is included.

The Firebase Authentication UID is the canonical customer identifier. The customer's email is displayed as an account contact value only; Gmail is not used as an identity proof.

## Local development without Firebase Billing (recommended for current testing)

Do not run the Cloud deployment commands below while using the Spark/no-billing project. Use the Firebase Local Emulator Suite instead. This keeps Auth, Firestore, Functions and Storage test data on your development machine.

### 1. Check local prerequisites

- Node.js 22 (matches `functions/package.json`)
- Java installed and available on PATH (Firestore Emulator requires a supported Java runtime)
- Firebase CLI installed and logged in
- Android Studio Emulator

From the repository root:

```bash
firebase use
cd functions
npm ci
npm test
cd ..
```

The active project should show `ebank-final`. The Emulator Suite uses the project ID for local namespacing; starting the emulators does not deploy Functions or Rules to the cloud.

### 2. Configure the FPT secret locally

Create this file manually:

`functions/.secret.local`

Contents:

```dotenv
FPT_AI_API_KEY=PASTE_YOUR_FPT_AI_KEY_HERE
```

Replace the placeholder with the key from the FPT AI console. Do not paste the key into chat, Android code, Gradle files or GitHub. The repository root `.gitignore` excludes `functions/.secret.local`.

The secret is read by the local Functions Emulator. It is not uploaded to Firebase Secret Manager. Calls from the local emulator to FPT AI still go over the Internet and may be billable by FPT AI according to that provider's account/plan.

### 3. Start all four local emulators

Open a terminal at the repository root (not inside `functions/`):

```bash
firebase emulators:start --only auth,firestore,functions,storage
```

Expected local ports:

| Service | Port | Emulator UI |
|---|---:|---|
| Authentication | 9099 | http://127.0.0.1:4000/auth |
| Cloud Firestore | 8080 | http://127.0.0.1:4000/firestore |
| Cloud Functions | 5001 | http://127.0.0.1:4000/functions |
| Cloud Storage | 9199 | http://127.0.0.1:4000/storage |
| Emulator Suite UI | 4000 | http://127.0.0.1:4000 |

Keep this terminal running. Stop the emulators with Ctrl+C. Do not use `firebase deploy` for this local workflow.

### 4. Build Android with Emulator mode enabled

Use the Android Studio Emulator (the app's local host is configured as `10.0.2.2`, which maps to the development computer from the Android Emulator).

From Git Bash:

```bash
./gradlew :app:assembleDebug -PuseFirebaseEmulators=true
```

Or from Windows PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug -PuseFirebaseEmulators=true
```

Install/run that debug build while the Emulator Suite is running. The flag is opt-in: normal builds and all release builds continue to use the configured Firebase project endpoints.

### 5. Create a local test Customer

The local Auth and Firestore emulators start empty unless you import emulator data. Do not run the existing `firebase-seed/seed.js` against the real project for this task.

1. Open http://127.0.0.1:4000/auth and create an Email/Password test user. Use a fake test email and a test-only password.
2. Copy the new user's UID from the Auth Emulator.
3. Open http://127.0.0.1:4000/firestore and create collection `users`, document ID exactly equal to that UID.
4. Add at least these fields:

| Field | Type | Value |
|---|---|---|
| `role` | string | `CUSTOMER` |
| `status` | string | `ACTIVE` |
| `email` | string | same test email as Auth Emulator |
| `fullName` | string | `Local Test Customer` |
| `kycStatus` | string | `NOT_SUBMITTED` |

5. Launch the app and sign in with that test email/password. Email login does not require a `login_lookup` document.

For Officer review testing, create a second Auth Emulator user and a matching `users/{uid}` Firestore document with `role: OFFICER` and `status: ACTIVE`.

### 6. Test the KYC flow

1. Sign in as the local Customer.
2. Open the face KYC flow, accept the consent and capture the selfie/video.
3. Confirm both objects appear under the local Storage Emulator and the callable runs in the Functions Emulator logs.
4. Confirm `kyc/{customerUid}`, `users/{customerUid}.kycStatus` and the audit log appear in the local Firestore Emulator.
5. Sign in as the local Officer, open the pending review, load the media and complete the review.
6. Confirm the final KYC state and audit record in the Firestore Emulator.

The FPT request is a real external API request even though Firebase is local. If you do not have an FPT key, you can still run the unit tests and verify app/emulator connectivity, but the liveness submission cannot complete successfully against the provider.

## Cloud deployment (do not use for the current no-Billing workflow)

The following commands are for a future deployment after an active Cloud Billing account is linked to the Firebase project. They are not needed for local emulator testing.

Configure the production secret:

```bash
firebase functions:secrets:set FPT_AI_API_KEY
```

Deploy the two callable functions:

```bash
firebase deploy --only functions:submitCustomerFaceKyc,functions:reviewCustomerKyc
```

Deploy the Storage Rules update:

```bash
firebase deploy --only storage
```

Before any cloud deployment, verify the active project with `firebase use`. Never assume that local emulator testing deploys or updates cloud resources.

## Stored KYC fields

The new `kyc/{uid}` document includes:

- `type`: `FACE_ONLY`
- `provider`, `providerEndpoint`, `providerCode`, `providerMessage`, `providerWarning`
- `livenessStatus`: `PASSED` or `FAILED`
- `isLive`, `spoofProbability`, `isDeepfake`, `needsOfficerReview` when supplied
- `faceBase64`, `faceWidth`, `faceHeight`, `faceMimeType`, `faceJpegSizeBytes`, `faceImageSha256`, `faceEvidenceSource`
- `videoPath` (video remains in private Firebase Storage; new submissions do not write a selfie image to Storage)
- `consent.accepted`, `consent.version`, `consent.purposes`, `consent.acceptedAt`
- `status` / `reviewStatus`, `reviewedBy`, `reviewedAt`, `reviewNote`

The provider's `spoof_prob` is a spoof probability, not an identity-confidence score. It must not be presented as proof that the customer owns the account.

## Important deployment and privacy notes

- New face-image evidence is stored in Firestore as a compact Base64 JPEG; the backend copies a snapshot into the server-managed KYC document so a later profile-image update cannot silently change evidence under review.
- New video evidence remains in private Firebase Storage; Officer access is enforced by Storage Rules. Do not create public download links for KYC media.
- Existing KYC records that contain `selfiePath` continue to use the legacy Storage image path in the Officer screen.
- Customer and Officer clients cannot write KYC documents or approval states directly.
- A failed liveness result does not auto-reject the application; it remains pending for manual Officer review. An Officer who approves a failed result must provide an explicit override reason.
- The current implementation stores consent version/time, but does not define automated media retention/deletion. Before using real customer data, the project owner must approve a retention schedule, deletion workflow, FPT data-processing terms and data-transfer arrangement.
- This is a face-liveness review workflow, not a complete legal identity verification: there is no CCCD or reference-image comparison.
