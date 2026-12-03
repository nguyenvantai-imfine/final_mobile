# FACE-ONLY KYC IMPLEMENTATION (Firebase Spark)

## Decision and scope

The Customer face-only KYC path uses Android + Firebase Authentication + Cloud Firestore. It does not use FPT AI, Firebase Storage, video upload, or a Firebase Callable Function.

The existing Officer-assisted document/photo registration flow is separate and remains unchanged. Other app features still use Cloud Functions and/or Firebase Storage; their dependencies and exports are retained.

## Customer capture and Firestore storage

1. The Customer explicitly accepts consent version `FACE_ONLY_V3_2026-12`.
2. CameraX captures one JPEG using the front camera.
3. `FaceImageProcessor` uses ML Kit Face Detection to choose the largest face. It applies EXIF rotation, 12% padding and clamped crop bounds, then resizes/compresses to a bounded JPEG and encodes with `Base64.NO_WRAP`.
4. `FaceFirestoreRepository` writes `biometric_faces/{uid}` with the image, dimensions, checksum, consent metadata, and `kycStatus=PENDING_REVIEW`.
5. The app reads the document back and decodes the Base64 JPEG into the preview ImageView to verify round-trip persistence.

Image size limits are 400 KiB Base64 and 300 KiB JPEG, comfortably below Firestore's 1 MiB document limit. Base64 is only an encoding, not encryption.

## Officer review

Officer reads the pending `biometric_faces` record, displays `faceBase64`, and can approve or reject. The review is stored in the same document in `kycStatus`, `reviewedBy`, `reviewedAt`, `reviewNote` and `updatedAt`. Rejection requires a reason of at least five characters. Firestore Rules allow the Officer to alter only review fields while the document is pending. The same atomic batch mirrors users/{uid}.kycStatus as PENDING, APPROVED or REJECTED so existing profile screens stay in sync.

The app does not upload any video or selfie to Storage and does not call FPT AI.

## Transaction face challenge

The transaction screen retains the bank-configured `config/limits.highValueThreshold` and applies the threshold using `>=`. Before opening the local ML Kit challenge, the app requires the authenticated Customer's face document to be `APPROVED`. Firestore Rules also require an approved enrollment for writes that set `faceVerified=true`.

**Important limitation:** the present transaction camera screen performs a local face-detection / blink / head-turn challenge. There is no verified MobileFaceNet/TFLite model in the repository and no comparison of the newly captured face against the enrolled image. A client-supplied `faceVerified` flag is not cryptographic proof and can be forged by a modified client. This is suitable as a course-project/demo control, not production-grade banking biometric authentication.

## Firebase Spark and Emulator setting

`gradle.properties` sets `useFirebaseEmulators=false`, so normal Android debug builds connect to the configured Firebase project instead of a local Firebase Emulator. The new Customer face KYC flow uses Auth and Firestore only, so it does not require Blaze-only Cloud Functions deployment or Firebase Storage.

Other modules still use Functions/Storage, so their Gradle dependencies and unrelated deployed functions are intentionally preserved. Firestore Rules are source-controlled in `firestore.rules` and must be deployed separately to the correct Firebase project after review; this source commit does not deploy the rules or alter live Firebase data.

## Verification checklist

- Sign in as an active Customer and accept the face-data consent.
- Capture one clear face and submit.
- Verify `biometric_faces/{uid}` contains a small Base64 JPEG and `PENDING_REVIEW`.
- Sign in as an active Officer; verify the same image loads directly from Firestore.
- Approve or reject, then verify review metadata and status.
- Try a transaction at or above the threshold with no approved face profile; it must be cancelled before the face camera opens.
- Try a transaction at or above the threshold after approval; complete the local challenge and verify the demo flow.
- Verify below-threshold transactions retain the existing OTP path.
- Run Android assemble/unit tests and Firestore Rules tests before deploying the Rules.

