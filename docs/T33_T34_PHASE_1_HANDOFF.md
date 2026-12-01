# T33 / T34 — Execution Handoff

**Project:** TDT Bank Mobile Banking  
**Repository:** `nguyenvantai-imfine/final_mobile`  
**Active branch:** `feature/tv1-phase-1`  
**Package:** `com.example.ck_mobile`  
**Last updated:** 2026-12-02  
**Execution status:** T33 Phase 1 source changes committed; local Android build/device acceptance still pending.

> This file is the active handoff for Project Owner, ChatGPT Coordinator and IDE/Coding Agents. Read it before modifying eKYC, face capture, Firebase Storage or KYC Firestore code.

## 1. Requirement source and dependency

Source: `docs/Ke_hoach_Mobile_Banking_18-28_11.xlsx`, sheet `Lộ trình`.

| Task | Requirement | Dependency | Acceptance target |
|---|---|---|---|
| T33 | Officer helps register customer biometrics: capture a face image, upload it to Firebase Storage and persist a KYC profile | T29, T22 | Customer has a KYC profile |
| T34 | Officer approves/rejects a KYC submission and Customer sees the resulting KYC status | T33 | Review workflow works end to end |

The workbook assigns T33 to TV3, 4 effort units, High priority; T34 to TV3, 4 effort units, Medium priority. These two tasks are not complete merely because their Activity/XML files exist.

## 2. Active scope — T33 Phase 1: authorized capture and handoff

**Goal:** allow an authenticated Officer to select a Customer, complete the existing CameraX/ML Kit interaction challenge, capture a JPEG into the app-private cache and return a validated temporary file reference to the Officer registration screen.

### Included

- Officer dashboard eKYC shortcut opens Officer customer management.
- Each Customer card has an explicit **Hỗ trợ đăng ký eKYC** action.
- The Officer registration Activity passes an explicit purpose and target Customer UID/name to the shared face challenge Activity.
- The shared face challenge Activity chooses the required role from the explicit purpose:
  - `OFFICER_KYC_REGISTRATION` with a non-empty target Customer UID → Officer.
  - All other purposes (including `TRANSACTION_AUTH`) → Customer.
- Successful capture returns:
  - app-private cache file path;
  - result flag indicating the existing blink/head-turn interaction challenge reached READY;
  - capture timestamp.
- The Officer Activity validates that the file exists, is readable, is inside this app's cache directory and is smaller than 5 MiB.
- The Officer Activity owns and deletes the temporary file when it is destroyed. Rejected temporary files are best-effort deleted only when they are inside the app cache.
- The registration Submit button remains disabled. The screen clearly states that upload/persistence is a later phase.

### Explicitly excluded

- No Firebase Storage upload.
- No Firestore KYC document creation/update.
- No fake `faceImageUrl`, `demo_face_image_url` or `kyc_records` write.
- No approval/rejection or status update.
- No Firestore Rules or Storage Rules change/deployment.
- No claim that CameraX/ML Kit identifies a person or establishes production-grade liveness.

### Source files changed in Phase 1

| File | Change |
|---|---|
| `app/src/main/java/com/example/ck_mobile/ui/customer/CustomerEkycFaceActivity.java` | Purpose-based role selection; Officer KYC capture purpose; returns temporary image path and challenge result; preserves file only for the calling Officer Activity |
| `app/src/main/java/com/example/ck_mobile/ui/officer/OfficerEkycRegistrationActivity.java` | Uses Activity Result API; validates selected active Customer; validates cache file; takes ownership and cleans temporary image; prevents fake persistence |
| `app/src/main/java/com/example/ck_mobile/ui/officer/OfficerCustomerManagementActivity.java` | Adds per-Customer eKYC registration action |
| `app/src/main/java/com/example/ck_mobile/ui/officer/OfficerMainActivity.java` | Routes Officer biometric/eKYC shortcut to customer selection |
| `app/src/main/res/layout/activity_officer_dashboard.xml` | Adds the dashboard shortcut ID and labels the entry as Officer eKYC support |

### Current implementation safety rules

- The shared camera Activity is still non-exported in `AndroidManifest.xml`; do not make it externally exported.
- A Customer must not be able to invoke the Officer registration purpose successfully. The shared Activity requires Officer role for this purpose.
- The target Customer UID must be supplied by the Officer customer list; the registration Activity re-reads and checks `users/{uid}` role/status before continuing.
- An accepted challenge is only the local eye-blink/head-turn sequence provided by `FaceChallengeState`. It is not identity matching and is not a trusted biometric assertion.
- The JPEG is temporary in app-private cache. It is not uploaded, submitted, or kept as a permanent customer record in Phase 1.

## 3. Phase 1 acceptance checklist

Run on a device/emulator with a signed-in demo Officer and demo Customer.

1. Officer signs in and opens the dashboard.
2. Tap **Hỗ trợ eKYC**; the app opens customer management.
3. Select one active Customer using **Hỗ trợ đăng ký eKYC**.
4. Confirm the registration screen shows the selected Customer's details.
5. Grant camera permission; the front camera opens and the existing face challenge runs.
6. Complete alignment, blink, head-turn and return-forward sequence; capture becomes enabled.
7. Capture the image. The camera Activity returns to the Officer registration screen and shows the temporary capture received state.
8. Confirm the Submit button remains disabled and no Firestore/Storage writes are made.
9. Cancel/back out or deny camera permission: no successful capture result is accepted.
10. Confirm the Customer transaction face-check purpose still requires Customer role and retains its existing result behavior.
11. Verify leaving/destroying the Officer registration screen removes the captured temporary cache file.

## 4. Validation status

**Source changes committed:** yes.  
**Android build:** not run in this execution environment.  
**JUnit:** not run in this execution environment.  
**Device camera acceptance:** pending Project Owner/IDE run.  
**Firebase writes / live deployment:** none performed.

Run from repository root:

```bash
git switch feature/tv1-phase-1
git pull --ff-only origin feature/tv1-phase-1
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Then execute the device acceptance checklist above. Do not start Phase 2 until the build succeeds and the Officer capture handoff is verified on a device.

## 5. Next phase — T33 Phase 2: Storage and canonical KYC registration

Only start after Phase 1 acceptance.

1. Add Firebase Storage SDK to the Android app (current `app/build.gradle.kts` does not yet include it).
2. Upload the captured JPEG to the existing private path convention `kyc/{customerUid}/{fileName}`; honor current `storage.rules` size/type constraints and keep it owner/Officer scoped.
3. Use the uploaded Storage path (not a made-up public URL) in the KYC submission contract.
4. Persist the canonical current KYC profile at `kyc/{customerUid}` according to `docs/ERD_TDT_BANK_COMPLETE.md`.
5. Do not write the KYC document directly from an Officer Android client. Firestore Rules currently deny client KYC mutations. Implement a trusted callable/backend operation that authenticates the Officer, verifies the target Customer, validates allowed fields and writes the KYC document + audit metadata atomically.
6. Ensure failed Firestore persistence cleans up an orphaned Storage object or records a controlled retry state.
7. Add Storage/Functions/Firestore Emulator tests before considering deployment.

## 6. Next phase — T34: trusted review and Customer status sync

Only start after T33 Phase 2 has a persisted `kyc/{uid}` profile.

1. Officer review screen reads the canonical `kyc/{uid}` document and loads private Storage images using authorized access.
2. Approve/reject must use a trusted callable/backend operation; do not use the existing direct client update of `users/{uid}.kycStatus`.
3. Store review decision, reviewer UID, reviewedAt and rejection reason (required for REJECTED) on the canonical KYC profile.
4. Append an immutable `audit_logs` record through the trusted operation.
5. If `users/{uid}.kycStatus` is retained as a denormalized UI field, update it in the same trusted backend operation; `kyc/{uid}.status` remains authoritative.
6. Customer Home/Profile must render the same latest status (PENDING / APPROVED / REJECTED) and show the rejection reason when applicable.
7. Add Rules/Functions Emulator tests for allowed Officer review, unauthorized Customer review, invalid state transitions, missing rejection reason, and status synchronization.

## 7. Files that must be reviewed before Phase 2/3

- `docs/PROJECT_COMPLETION_ROADMAP.md` — project-wide execution and branch policy.
- `docs/ERD_TDT_BANK_COMPLETE.md` — canonical KYC path and field conventions.
- `docs/FIREBASE_PHASE_2_HANDOFF.md` — current Firebase project/security/deployment restrictions.
- `docs/T29_T30_FACE_SECURITY_HANDOFF.md` — existing face challenge and its limitations.
- `firestore.rules` — currently denies client KYC document writes.
- `storage.rules` — already contains private `/kyc/{uid}/{fileName}` image rules.
- `app/src/main/java/com/example/ck_mobile/repository/BankDataRepository.java` — currently reads `kyc/{uid}`.
- `app/src/main/java/com/example/ck_mobile/ui/officer/OfficerEkycReviewActivity.java` — existing review UI still writes `users/{uid}.kycStatus` directly and must be replaced with trusted backend calls in T34.
- `app/src/main/java/com/example/ck_mobile/ui/customer/CustomerMainActivity.java` — reads `kyc/{uid}.status` first, then profile fallback.

## 8. Agent instructions

- Work only on `feature/tv1-phase-1`; do not modify `main`.
- Do not deploy Firestore Rules, Storage Rules, Functions or seed live data without explicit Project Owner approval.
- Do not broaden client write access to `kyc` or `audit_logs`.
- Do not mark T33 or T34 complete until their acceptance criteria and tests are evidenced.
- After Phase 1 device validation, stop and report results before beginning Phase 2.
