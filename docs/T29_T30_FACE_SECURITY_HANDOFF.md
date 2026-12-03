# T29–T30 Face Challenge & High-Value Transaction Handoff

**Project:** TDT Bank Mobile Banking  
**Repository:** `nguyenvantai-imfine/final_mobile`  
**Working branch:** `feature/tv1-phase-1`  
**Package:** `com.example.ck_mobile`  
**Updated:** 2026-12-01

## 1. Workbook requirements

Source: `Ke_hoach_Mobile_Banking_18-28_11(1).xlsx`, sheet `Lộ trình`.

### T29 — Face capture and basic liveness

- Requirement: CameraX + ML Kit Face Detection in Java; detect a face and perform a simple blink/head-turn sequence.
- Planned owner: TV1; effort 5; High priority; dependency T04.
- Acceptance: capture an image and check that the face interaction is valid.

### T30 — Face check for high-value transactions

- Requirement: require face authentication for high-value transactions using a configurable threshold (example: VND 10,000,000 or more).
- Planned owner: TV1; effort 3; High priority; dependencies T29 and T24.
- Acceptance: a large transaction is blocked until the face-check step has passed.

## 2. T29 — Source audit and implemented flow

The branch already contained the core T29 implementation before this update:

- `CustomerEkycFaceActivity.java` with front-camera preview, CameraX Preview/ImageAnalysis/ImageCapture and ML Kit Face Detection.
- `FaceChallengeState.java` state machine:
  1. Center one face in the camera frame.
  2. Observe eyes open for baseline frames.
  3. Detect both eyes closing and reopening.
  4. Detect a head turn (absolute yaw at least 15 degrees).
  5. Detect return to forward-facing position (absolute yaw at most 8 degrees).
  6. Enable capture only when the sequence reaches READY.
- Front-camera permission is declared in the Manifest.
- CameraX and ML Kit face-detection dependencies are already declared in `app/build.gradle.kts` and `gradle/libs.versions.toml`.
- Customer Profile's camera action opens the face-check Activity; the Activity is registered in the Manifest.
- Existing `FaceChallengeStateTest.java` has four unit tests for the full sequence, losing the face, missing eye classification and an insufficient head turn.

### T29 changes in this update

- Extended `CustomerEkycFaceActivity` with a transaction-authorization purpose and an Activity result contract.
- In transaction mode, a successful liveness sequence plus an actual camera image capture returns `EXTRA_FACE_VERIFIED=true` to the waiting transaction Activity.
- The captured JPEG is saved temporarily under the app cache; the existing `onDestroy()` cleanup deletes it. The image is not uploaded to Firebase Storage and is not written to Firestore.
- The screen explicitly states that it does not compare identity/CCCD data.

**Important scope boundary:** this is face detection plus a simple interaction challenge. It is not identity matching, presentation-attack detection, robust liveness certification, or production biometric authentication.

## 3. T30 — High-value transaction gate

### Threshold source

The app reads:

```text
config/limits.highValueThreshold
```

The existing demo seed sets this to **10,000,000 VND**. The app treats the threshold inclusively: `amount >= highValueThreshold`.

If `config/limits` is missing, malformed, non-positive, or cannot be read, the OTP Activity stops the transaction (fail closed) instead of silently skipping the face step.

### Customer transaction flow

The shared `CashTransactionOtpActivity` now controls both T25 cash transactions and T26 internal transfers:

- Below threshold: continue to the existing six-digit demo OTP flow; ledger `faceVerified=false`.
- At or above threshold: disable OTP input, launch `CustomerEkycFaceActivity` in transaction mode, require successful camera challenge and capture, then generate the demo OTP; ledger `faceVerified=true`.
- Cancel, deny camera permission, fail the challenge, or return without a successful capture: close the OTP Activity and do not execute the transaction.

Both the cash and internal transfer repositories accept the face-check result and persist it to their immutable transaction ledger record(s). For a paired internal transfer, both `TRANSFER_OUT` and `TRANSFER_IN` carry the same `faceVerified` value.

### Firestore Rules

Added `faceVerificationMatchesThreshold(amount, faceVerified)` to `firestore.rules`. New T25/T26 demo ledger writes must record a flag consistent with the current threshold in `config/limits`:

- Amount below threshold requires `faceVerified == false`.
- Amount at or above threshold requires `faceVerified == true`.
- Paired internal transfer ledger rows must have matching face flags.

This validates consistency of the stored demo ledger with the configured threshold. **It does not prove that ML Kit ran on an untampered device.** A modified client could forge the boolean flag and call Firestore directly. Production-grade enforcement needs a trusted backend challenge/attestation and a trusted biometric/identity verification service; this coursework implementation must remain demo-only.

## 4. Files changed

- Updated: `app/src/main/java/com/example/ck_mobile/ui/customer/CustomerEkycFaceActivity.java`
- Updated: `app/src/main/java/com/example/ck_mobile/ui/customer/CashTransactionOtpActivity.java`
- Updated: `app/src/main/java/com/example/ck_mobile/repository/CashTransactionRepository.java`
- Updated: `app/src/main/java/com/example/ck_mobile/repository/InternalTransferRepository.java`
- Updated: `firestore.rules`
- Updated: `firestore-tests/firestore.rules.test.js`
- Added this handoff and updated the TV1/Firebase/roadmap docs.

Existing T29 files/dependencies such as `FaceChallengeState.java`, `FaceChallengeStateTest.java`, CameraX and ML Kit dependency declarations, Manifest camera permission and the profile entry point were reused.

## 5. Tests and validation status

### Added/available automated checks

- T29: four existing JUnit tests in `FaceChallengeStateTest.java`.
- T30: seven Firestore Rules Emulator tests covering:
  1. High-value cash transaction is denied without face flag.
  2. High-value cash transaction is allowed with face flag.
  3. Exact threshold (inclusive) requires face flag.
  4. Low-value cash is denied if incorrectly marked face-verified.
  5. Low-value cash continues to work without face check.
  6. High-value internal transfer is denied without face flag.
  7. High-value internal transfer is allowed when both paired ledger rows record the flag.

Static source audit in this session confirmed:

- Java delimiter balances are zero for the modified Java files.
- Rules and test braces are balanced.
- The OTP Activity loads the configured threshold and passes the face flag to both repositories.
- Face challenge Activity returns success only after the capture callback succeeds.
- CameraX/ML Kit dependencies, Manifest declaration and seed threshold are present.

**Not run in this session:** Android Gradle build, JUnit, Firebase Rules Emulator tests, and physical-device camera/transaction acceptance. Static checks are not build/runtime verification.

## 6. Owner validation commands

From the repository root:

```bash
git switch feature/tv1-phase-1
git pull --ff-only origin feature/tv1-phase-1
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Rules Emulator:

```bash
cd firestore-tests
npm install
npm test
```

Only after the Emulator suite passes and the Owner reviews the Rules change, deploy only Firestore Rules:

```bash
cd ..
firebase deploy --only firestore:rules --project ebank-final
```

The Owner previously deployed T26 Rules, but that deployment predates the T28 and T30 source changes. Do not deploy Functions, Storage Rules, Hosting or seed data as part of T29/T30.

## 7. Device acceptance checklist

1. Customer Profile → camera action opens the front-camera screen.
2. Deny camera permission: no success is returned.
3. No face or multiple faces: capture stays disabled / challenge resets.
4. Complete blink-close-open, turn-head, return-forward sequence; capture is then enabled.
5. Capture succeeds; image remains temporary only and is removed when the Activity exits.
6. A transaction below the configured threshold goes to OTP without opening the camera.
7. A transaction exactly at or above the threshold opens the camera challenge before OTP.
8. Cancel/back out or fail the camera step: OTP is not generated and no account/ledger write occurs.
9. Complete the face step and OTP: transaction succeeds; the resulting ledger row(s) contain `faceVerified=true`.
10. Verify low-value ledger writes contain `faceVerified=false`; verify a high-value internal transfer writes the same face flag on both ledger rows.

Use fabricated demo accounts only. This does not authorize real-money use, production biometric claims, Storage upload, or live data seeding.

## 8. Owner validation addendum — 2026-12-01

The Owner subsequently reported these Android commands on branch `feature/tv1-phase-1`:

```text
:app:assembleDebug       BUILD SUCCESSFUL
:app:testDebugUnitTest   BUILD SUCCESSFUL
```

The Gradle output included deprecation notes and an incubating Problems report, but both requested tasks completed successfully.

**Still pending:** Rules Emulator test run and physical-device camera/transaction acceptance. The Owner's subsequent transcript executes `cd ..` from the repository root before the Firebase deploy command; no Firebase CLI deploy completion output was supplied. Treat T28/T30 Rules as not confirmed deployed until a successful deploy log is provided.

## 9. T30 flow correction — face verification completes high-value demo transaction (2026-12-01)

The Owner requested that a high-value transaction complete immediately after a successful face challenge, without entering the local demo OTP.

### Updated flow

- Below configured threshold: existing local demo OTP flow remains unchanged.
- At/above configured threshold: Customer completes T29 face challenge and capture; on RESULT_OK, CashTransactionOtpActivity immediately calls executeDemoTransaction(). It does not generate or request OTP.
- The repository still performs the same atomic Firestore transaction and navigates to the normal success receipt only after Firestore confirms success.
- If face challenge is canceled/fails, no repository call is made.
- For high-value demo ledger entries, otpVerified is recorded as false and faceVerified as true. For low-value OTP flows, otpVerified is true and faceVerified is false.
- Rules require otpVerified to be the logical inverse of faceVerified, in addition to validating the face flag against config/limits.highValueThreshold. Both rows of an internal transfer must carry the same pair of flags.
- Added two negative Rules tests to reject high-value cash/transfer ledger entries that incorrectly claim OTP was used after face-only authorization.

### Files changed in this correction

- app/src/main/java/com/example/ck_mobile/ui/customer/CashTransactionOtpActivity.java
- app/src/main/java/com/example/ck_mobile/repository/CashTransactionRepository.java
- app/src/main/java/com/example/ck_mobile/repository/InternalTransferRepository.java
- firestore.rules
- firestore-tests/firestore.rules.test.js

### Validation still required

Run Gradle assemble + unit tests and the full Rules Emulator suite again after pulling the correction. The earlier successful Gradle output predates this correction. Do not deploy the changed Rules until Emulator tests pass and the Owner approves. The Firestore Rules deployment transcript supplied earlier did not include a completion result; current deployment state is unconfirmed.

**Important:** This is still a demo-only client-side face challenge, not trusted biometric authentication. A modified client can forge the flag. Never use for real funds or production banking.

## 10. T30 10,000,000 VND transaction hang / Rules mismatch fix (2026-12-01)

Owner reported that after face challenge at exactly 10,000,000 VND the UI stayed on processing without a clear outcome.

Source inspection found a concrete T25/T30 Rules regression:

- The transaction-create rule already accepted the mutually exclusive face-only state (otpVerified=false, faceVerified=true) at/above the configured threshold.
- However, the paired account-update helper validCashAccountUpdateAgainstTransaction() still required tx.otpVerified == true.
- Therefore a face-only cash ledger create could satisfy its create rule while the associated account balance update was denied by Rules. The atomic transaction fails as a whole.
- Updated the account-update rule to require tx.otpVerified == !tx.faceVerified, consistent with transaction-create validation and the configured threshold gate.

Also improved both cash and transfer repository error callbacks in CashTransactionOtpActivity:

- For face-authorized failures, the activity now shows a persistent failure message in the screen and a Toast, rather than restoring OTP controls that must remain disabled.
- Low-value OTP error recovery remains unchanged.

Files changed:

- firestore.rules
- app/src/main/java/com/example/ck_mobile/ui/customer/CashTransactionOtpActivity.java

Validation required after pull:

- ./gradlew :app:assembleDebug
- ./gradlew :app:testDebugUnitTest
- cd firestore-tests && npm test
- Device test at exactly 10,000,000 VND, then inspect balance and ledger.
  Do not retry the same transaction blindly before checking account balance and transactions; Firestore atomic batches do not partially apply, but verify there is no successful ledger row first. Do not deploy Rules until Emulator tests pass and Owner approves.

Deployment state: Rules correction is committed to feature/tv1-phase-1; no new Firebase deploy was performed in this session.

## 11. T30 Firebase Rules deployment and validation (2026-12-01)

**Status: OWNER CONFIRMED COMPLETE**

The Owner reported that T30 face verification flow was still failing after the code fix. Investigation revealed that the local firestore.rules had the correct fix (line 209: `tx.otpVerified == !tx.faceVerified`), but the deployed Rules on Firebase project `ebank-final` were still the old T26 version without the T28/T30 changes.

**Action taken:**

- Deployed updated firestore.rules to ebank-final using:
  ```bash
  firebase deploy --only firestore:rules --project ebank-final
  ```
- Deployment output confirmed: "cloud.firestore: released rules firestore.rules to cloud.firestore"

**Result:**

- T30 high-value transaction flow (≥10,000,000 VND) now works correctly:
  - Below threshold: proceeds with local demo OTP (otpVerified=true, faceVerified=false)
  - At/above threshold: requires face verification, then executes immediately without OTP (otpVerified=false, faceVerified=true)
- Firestore Rules now enforce the mutually exclusive verification flags and validate against config/limits.highValueThreshold

**Important reminder:** This remains a demo-only client-side face challenge, not trusted biometric authentication. A modified client can forge the flag. Never use for real funds or production banking.


## 12. Firestore-only face enrollment and approval gate — 2026-12-03

This addendum supersedes the older profile-enrollment entry point described above.

- Customer Profile's camera action now opens `CustomerFaceKycActivity`, the still-image enrollment flow.
- CameraX captures one front-camera JPEG. `FaceImageProcessor` applies EXIF orientation, uses ML Kit to detect/crop the largest face, resizes/compresses the image and encodes it as Base64.
- The Customer stores the evidence directly in `biometric_faces/{uid}` with `kycStatus: PENDING_REVIEW`. No video is recorded or uploaded.
- Officer review reads and decodes `faceBase64` from the same document, then writes only `kycStatus`, `reviewedBy`, `reviewedAt` and `reviewNote`.
- Firestore Rules allow Customer create and rejected-record resubmission, Officer read/list and a one-time decision from `PENDING_REVIEW`. Customers cannot approve themselves and Officers cannot edit the image evidence.
- Customer home/profile status and the Officer dashboard now read from `biometric_faces`; the legacy `kyc/{uid}` collection remains read-only for compatibility.
- The high-value transaction path first requires `biometric_faces/{uid}.kycStatus == APPROVED`. The inclusive configured threshold remains `amount >= config/limits.highValueThreshold`.
- The previous FPT AI KYC callables, FPT validation module/tests, Storage-backed Officer registration screen, Firebase Storage app dependency and Storage project configuration have been removed from this source branch. Other non-eKYC callables remain because existing profile/customer-management features use them.

**Capability boundary:** the stored data is a cropped face image, not a MobileFaceNet embedding. ML Kit detects/crops faces but does not identify a person. The current T30 transaction camera screen still performs the existing local blink/head-turn challenge and now requires Officer approval first, but it does not compare the live capture with the stored enrollment image. This remains a coursework/demo gate, not production biometric authentication.

**Validation status for this addendum:** Java/XML resource IDs were source-checked. Android Gradle build, JUnit, Firestore Rules Emulator tests and physical-device acceptance have not yet been run in this environment. CI jobs were added to run Android build/unit tests and Firestore Rules tests when this branch is opened as a pull request. No Firebase Rules/Functions/Storage deployment or live Firestore write was performed.
