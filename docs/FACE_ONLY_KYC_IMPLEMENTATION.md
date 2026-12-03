# Face-only KYC implementation

## Scope

This flow implements the agreed option B:

- The authenticated Customer records a short selfie video and one selfie image.
- The video is sent server-to-server to FPT AI Reader Liveness v3.
- The selfie and video are stored in private Firebase Storage for Officer review.
- The provider's liveness result is supporting evidence only. An Officer makes the final decision manually.
- No CCCD capture, OCR, NFC, ID-to-face matching, or reference portrait comparison is included.

The Firebase Authentication UID is the canonical customer identifier. The customer's email is displayed as an account contact value only; Gmail is not used as an identity proof.

## Data flow

1. Customer opens **Xác thực khuôn mặt** from the KYC status badge on Customer Home.
2. Customer explicitly accepts consent version `FACE_ONLY_V1_2026-12`.
3. CameraX records a 6-second front-camera video and captures a JPEG selfie.
4. Android uploads:
   - `kyc/{uid}/selfie-{attemptId}.jpg` (`image/jpeg`, under 5 MiB)
   - `kyc/{uid}/video-{attemptId}.mp4` (`video/mp4`, under 10 MiB)
5. Android calls `submitCustomerFaceKyc`. The callable derives the UID from Firebase Auth, validates the user's CUSTOMER/ACTIVE profile and both Storage objects, then sends **only the video** to FPT AI.
6. The function writes `kyc/{uid}` with `type: FACE_ONLY`, the provider result, private Storage paths, consent receipt and `status: PENDING`. It mirrors `users/{uid}.kycStatus = PENDING` and creates an audit log.
7. Officer opens the pending queue, views the private selfie and video, reviews the liveness result, enters a note and calls `reviewCustomerKyc`.
8. The review callable checks the active OFFICER role and pending status, then atomically updates KYC, the user mirror and audit log.

## FPT AI configuration

The backend calls:

`POST https://api.fpt.ai/dmp/liveness/v3`

Only the `video` multipart field is sent. The optional `cmnd` comparison field is intentionally omitted because this project does not collect an ID/reference image.

Configure the secret before deploying:

```powershell
firebase functions:secrets:set FPT_AI_API_KEY
```

Paste the API key from the FPT AI console when prompted. Never add this key to Android resources, Gradle files, source control or an APK.

Deploy the two new callable functions:

```powershell
firebase deploy --only functions:submitCustomerFaceKyc,functions:reviewCustomerKyc
```

Deploy the Storage Rules update:

```powershell
firebase deploy --only storage
```

The Firebase project must be the intended project (the current repository configuration targets `ebank-final`). Confirm the active project with `firebase use` before deploying.

## Build and test

From the repository root:

```powershell
cd functions
npm ci
npm test
cd ..
```

Then sync Gradle and build the Android app from Android Studio, or run:

```powershell
.\gradlew.bat :app:assembleDebug
```

The new test cases cover customer UID/path ownership, required consent, media extensions and Officer review payload validation. The repository change itself does not prove that the FPT secret is configured, the callable is deployed, a real FPT request succeeds, or Android runtime recording works on every camera device.

## Stored KYC fields

The new `kyc/{uid}` document includes:

- `type`: `FACE_ONLY`
- `provider`, `providerEndpoint`, `providerCode`, `providerMessage`, `providerWarning`
- `livenessStatus`: `PASSED` or `FAILED`
- `isLive`, `spoofProbability`, `isDeepfake`, `needsOfficerReview` when supplied
- `selfiePath`, `videoPath`
- `consent.accepted`, `consent.version`, `consent.purposes`, `consent.acceptedAt`
- `status` / `reviewStatus`, `reviewedBy`, `reviewedAt`, `reviewNote`

The provider's `spoof_prob` is a spoof probability, not an identity-confidence score. It must not be presented as proof that the customer owns the account.

## Important deployment and privacy notes

- Firebase Storage objects are private; Officer access is enforced by Storage Rules. Do not create public download links for KYC media.
- Customer and Officer clients cannot write KYC documents or approval states directly.
- A failed liveness result does not auto-reject the application; it remains pending for manual Officer review. An Officer who approves a failed result must provide an explicit override reason.
- The current implementation stores consent version/time, but does not define automated media retention/deletion. Before using real customer data, the project owner must approve a retention schedule, deletion workflow, FPT data-processing terms and data-transfer arrangement.
- This is a face-liveness review workflow, not a complete legal identity verification: there is no CCCD or reference-image comparison.
