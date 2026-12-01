# T33 / T34 — Execution Handoff

**Project:** TDT Bank Mobile Banking  
**Repository:** `nguyenvantai-imfine/final_mobile`  
**Active branch:** `feature/tv1-phase-1`  
**Package:** `com.example.ck_mobile`  
**Last updated:** 2026-12-02  
**Execution status:** T33 Phase 1 — Owner device acceptance passed 7/7. T33 Phase 2 — source implemented; Owner-reported Functions Node 22 build/tests and dependency audit passed, lockfile committed, and opt-in Android Emulator routing added. Re-run Android build/JUnit after the Emulator bootstrap change; Emulator integration/device acceptance and live deployment remain pending.

> This is the active handoff for Project Owner, ChatGPT Coordinator and IDE/Coding Agents. Read it before changing eKYC, face capture, Firebase Storage, Cloud Functions or KYC Firestore code.

## 1. Requirement and dependency

Source: `docs/Ke_hoach_Mobile_Banking_18-28_11.xlsx`, sheet `Lộ trình`.

| Task | Requirement | Dependency | Acceptance target |
|---|---|---|---|
| T33 | Officer helps register Customer biometrics: capture a face image, upload it to Firebase Storage and persist a KYC profile | T29, T22 | Customer has a canonical KYC profile |
| T34 | Officer approves/rejects a KYC submission and Customer sees the resulting status | T33 | Trusted review workflow works end to end |

The workbook assigns T33 to TV3, High priority; T34 to TV3, Medium priority. Existing Activity/XML files alone do not establish task completion.

## 2. T33 Phase 1 — capture handoff: OWNER ACCEPTED

**Goal:** an authenticated Officer selects an active Customer, opens the shared CameraX/ML Kit interaction challenge, captures a JPEG into app-private cache, and returns a validated temporary file reference to the Officer registration screen.

**Owner-reported device acceptance on 2026-12-02: all 7 supplied steps passed.** The tested flow was Officer sign-in → dashboard Hỗ trợ eKYC → active Customer → Hỗ trợ đăng ký eKYC → camera permission → complete face challenge and capture → return with temporary image received → Submit remains disabled.

Phase 1 source files:
- `CustomerEkycFaceActivity.java`: explicit Officer registration purpose and role gate; returns captured file path and challenge result.
- `OfficerEkycRegistrationActivity.java`: validates selected active Customer and temporary cache file; Phase 1 originally kept Submit disabled.
- `OfficerCustomerManagementActivity.java`, `OfficerMainActivity.java`, `activity_officer_dashboard.xml`: Officer dashboard entry and Customer selection.
- Camera Activity remains non-exported.

### Security boundary

The blink/head-turn sequence is a local interaction challenge only. It is **not** identity matching, an independent liveness attestation, or production biometric authentication. Do not describe `livenessPassed` as trusted proof.

## 3. T33 Phase 2 — Storage upload + canonical KYC registration

### 3.1 Implemented source flow

1. Officer captures the JPEG using the accepted Phase 1 flow.
2. Android uploads the local file with Firebase Storage SDK to a private object path:
   `kyc/{customerUid}/capture-{uuid}.jpg`.
3. Android calls the trusted callable `registerCustomerKyc` in region `asia-southeast1` with only `customerUid`, `photoPath` and the demo challenge flag.
4. Cloud Function authenticates the caller, checks Firebase Auth is not disabled, verifies the caller's Firestore profile is an ACTIVE OFFICER, and verifies the target is an ACTIVE CUSTOMER.
5. The Function verifies the exact Customer-scoped JPEG object exists, has MIME type `image/jpeg`, and is smaller than 5 MiB.
6. In one Firestore transaction, the Function creates/re-submits `kyc/{customerUid}`, mirrors `users/{customerUid}.kycStatus = PENDING`, and creates an immutable `audit_logs/{logId}` event.
7. Android displays the pending-review result only after the callable reports success.

Canonical KYC fields written:
- `uid`: Customer UID and document ID.
- `customerName`: read from the canonical Customer profile, not trusted from the client.
- `status`: `PENDING`.
- `photoPath`: private Storage object path, **not a public/download URL**.
- `livenessPassed`: client-reported local demo interaction flag only.
- `registeredBy`: authenticated Officer UID.
- `createdAt`: server timestamp.

The existing CCCD input is not included in the callable payload or KYC document. The authoritative ERD does not define a CCCD field for KYC. Do not persist or add one without a separately approved schema change.

### 3.2 Backend state and idempotency

- Only an ACTIVE OFFICER may call the operation.
- Target Customer must exist, have role CUSTOMER and be ACTIVE.
- A current `PENDING` profile blocks a second submission. Repeating the exact same path from the same Officer is idempotent and returns success without another audit row.
- An `APPROVED` profile cannot be overwritten by registration.
- A `REJECTED` profile may be submitted again; the canonical record returns to `PENDING`.
- The user's denormalized `kycStatus` is updated inside the same transaction as the KYC profile and audit event.
- Deterministic conflict/state failures attempt to delete the newly uploaded object only if no canonical KYC profile references that path. Transient/internal errors leave the object available for retry.
- Client Firestore Rules remain unchanged: KYC create/update/delete and audit-log create remain denied to Android clients. Admin SDK writes from the callable bypass client Rules.

### 3.3 Source files changed for Phase 2

| File | Change |
|---|---|
| `app/build.gradle.kts` | Firebase SDK dependencies plus opt-in Emulator build flag and conditional debug cleartext permission |
| `app/src/main/java/com/example/ck_mobile/ui/officer/OfficerEkycRegistrationActivity.java` | Uploads captured JPEG; calls `registerCustomerKyc`; handles progress, retries, permanent failures and temporary-file cleanup |
| `app/src/main/java/com/example/ck_mobile/TdtBankApplication.java` | Routes Auth, Firestore, Functions and Storage to local emulators before Activity initialization when explicitly enabled |
| `functions/src/kyc-validation.ts` | Strict callable-payload validator and Storage path constraints |
| `functions/src/kyc.ts` | Trusted Officer/Customer validation, Storage object metadata checks, KYC + user status + audit transaction |
| `functions/src/index.ts` | Exports `registerCustomerKyc` |
| `functions/test/kyc-validation.test.js` | Node built-in unit tests for payload validation |
| `functions/package.json` | Emulator script includes Storage; deploy target lists the new callable |

### 3.4 Rules, billing and deployment state

- `storage.rules` already defines private `/kyc/{uid}/{fileName}` access: ACTIVE owner or Officer, image MIME type, under 5 MiB. It was **not changed or deployed** in this task.
- `firestore.rules` still denies client KYC and audit mutations. It was **not changed or deployed** in this task.
- Cloud Functions source is committed but **not deployed**. Previous Firebase handoff records no Functions deployment.
- Firebase's current documentation states that **both Cloud Storage for Firebase and Cloud Functions for Firebase require the Blaze plan**. The Storage requirement has applied since 2026-02-03. On Spark, Storage API calls can return 402/403 and a default bucket cannot be used. Do not link billing, upgrade the project, deploy Functions/Storage Rules or change Firebase settings without separate explicit Project Owner approval. See [Firebase Storage billing requirements](https://firebase.google.com/docs/storage/faqs-storage-changes-announced-sept-2024), [Firebase pricing plans](https://firebase.google.com/docs/projects/billing/firebase-pricing-plans) and [Cloud Functions FAQ](https://firebase.google.com/docs/functions/faq-and-troubleshooting).
- Storage availability/default bucket and live Storage Rules deployment must be verified before attempting the live upload flow. Do not infer they are active merely because the source file exists.

## 4. Validation status — Phase 2

**Implemented in source:** yes.  
**Owner Phase 1 device acceptance:** passed 7/7 (Owner-reported, 2026-12-02).  
**Android `:app:testDebugUnitTest`:** Owner-reported `BUILD SUCCESSFUL` on 2026-12-02 (25 actionable tasks; the supplied Gradle output does not show the number of executed test cases).  
**Functions `npm test`:** Owner-reported success on Node `v22.23.5` after a clean dependency install. TypeScript `tsc` build succeeded and Node test runner reported **18 passed / 0 failed** (T25 6, T33 KYC validator 7, T12 profile 5).
**Dependency audit:** Owner reported `npm ls uuid --all` resolves the dependency tree to `uuid@11.1.1` only; `npm audit` returned **0 vulnerabilities**. The `uuid` override remains `^11.1.1`; no Firebase Admin major upgrade or `npm audit fix --force` was used. The generated `functions/package-lock.json` was committed with commit `9a7d954` on `feature/tv1-phase-1`.
**Android `:app:assembleDebug` and `:app:testDebugUnitTest`:** Owner-reported `BUILD SUCCESSFUL` before the later opt-in Emulator bootstrap change. Re-run both after pulling the latest commits (`c74e3a2`, `f929b30`, `2bbfdc8`) before marking this Android change verified.
**Functions/Firestore/Storage Emulator integration:** pending.
**Live Firebase Storage upload / callable invocation:** not run.
**Functions or Storage Rules deployment:** none.

Remaining local verification commands after pulling the latest Emulator bootstrap commits:

```bash
# Confirm Node.js 22.23.5, then restore the exact committed dependency tree.
cd functions
node -v
npm ci
npm test
npm audit

cd ..
./gradlew :app:assembleDebug :app:testDebugUnitTest -PuseFirebaseEmulators=true
```

The opt-in Android Emulator switch is now implemented. It is disabled by default and only activates when the Gradle build receives `-PuseFirebaseEmulators=true`; the Application class routes Auth, Firestore, Functions (`asia-southeast1`) and Storage to `10.0.2.2` before Activities initialize those SDKs. Android cleartext HTTP is permitted only for that opted-in Debug build; ordinary Debug and Release builds keep it disabled. This host address is for an Android Studio AVD, not a physical handset.

Before starting, check `firebase --version` and `java -version` in Git Bash. Firebase CLI 15.0.0 and later no longer supports running emulators with Java versions below 21; use JDK 21 or later for the Emulator Suite. Start the suite locally from `functions/` with `npm run serve -- --project ebank-final`. The configured ports are Auth 9099, Firestore 8080, Functions 5001, Storage 9199 and Emulator UI 4000. The Android app's `google-services.json` project ID is `ebank-final`, so the local Emulator Suite must use the same project ID. This starts local emulator processes only; it does not deploy or change live Firebase resources.

## 5. Phase 2 device / backend acceptance checklist

Local Emulator acceptance may proceed now with synthetic Auth users and Firestore profiles; it does not require live deployment or billing changes. Live Firebase acceptance is separate and must wait for explicit Project Owner approval of Storage setup/Rules deployment, callable deployment and any required billing change.

1. Sign in as an ACTIVE Officer and select an ACTIVE Customer.
2. Complete the accepted camera challenge and confirm a local image is received.
3. Tap **Lưu hồ sơ eKYC**; verify upload progress and success/error messaging.
4. Verify one private Storage object exists at `kyc/{customerUid}/capture-{uuid}.jpg`, with JPEG metadata and size under 5 MiB.
5. Verify `kyc/{customerUid}` has the canonical fields above and `status = PENDING`.
6. Verify `users/{customerUid}.kycStatus = PENDING`.
7. Verify exactly one `REGISTER_KYC` audit event exists for the first successful registration.
8. Retry the exact same request; verify it is idempotent and does not create another audit row.
9. Try a different image while KYC is already PENDING or APPROVED; verify backend rejects it and does not overwrite the canonical profile.
10. Rejected profile resubmission should replace the current KYC profile with a new PENDING submission and a new audit event.
11. Open Customer Home and verify it reads `kyc/{uid}.status` as pending-review.
12. Confirm Android cannot directly create/update `kyc/{uid}` or write audit logs.

## 6. T34 — trusted review and Customer status sync (not started)

Only start after T33 Phase 2 has passed build, automated tests, backend integration and Owner acceptance.

1. Officer review screen reads `kyc/{uid}` and retrieves the private Storage object using authenticated access.
2. Approve/reject uses a trusted callable; remove the existing direct client update to `users/{uid}.kycStatus`.
3. Persist reviewer UID, decision, reviewedAt and a required rejection note when REJECTED.
4. Append immutable `audit_logs` event in the same backend operation.
5. Keep `kyc/{uid}.status` authoritative and mirror `users/{uid}.kycStatus` in the same transaction.
6. Customer Home/Profile displays PENDING / APPROVED / REJECTED and the rejection reason.
7. Test unauthorized roles, invalid transitions, missing rejection reason, audit writes and status consistency in Emulators.

## 7. Mandatory agent instructions

- Work only on `feature/tv1-phase-1`; never modify `main`.
- Read `docs/README.md`, `docs/PROJECT_COMPLETION_ROADMAP.md`, `docs/ERD_TDT_BANK_COMPLETE.md`, `docs/FIREBASE_PHASE_2_HANDOFF.md` and `docs/T29_T30_FACE_SECURITY_HANDOFF.md`.
- Never broaden Android client writes to `kyc` or `audit_logs`.
- Do not commit secrets, Service Account JSON, public download tokens or customer biometric images.
- Do not deploy Firestore Rules, Storage Rules, Functions, seed data or change billing without explicit Project Owner approval.
- Do not mark T33 complete until Phase 2 build, unit tests, Emulator/backend and device acceptance have evidence.
- After T33 Phase 2 acceptance, stop and report results before beginning T34.


## T33 Phase 2 — local Emulator routing (2026-12-02)

- The root `firebase.json` already defines Auth (9099), Firestore (8080), Functions (5001), Storage (9199) and Emulator UI (4000).
- Added `TdtBankApplication` to configure all four Android Firebase SDK clients to `10.0.2.2` only when the build is explicitly created with `-PuseFirebaseEmulators=true`.
- The Gradle property defaults to `false`; regular Debug builds and every Release build retain the configured Firebase endpoints. The emulator switch runs during Application startup, before Activities initialize Auth, Firestore, Functions or Storage.
- The Android app's `google-services.json` project ID is `ebank-final`; start the local Emulator Suite with that same project ID so the Android SDK and Emulator agree. All four app-side services used in T33 are routed to local emulators in the opt-in build.
- For an Android Studio AVD, `10.0.2.2` addresses the host computer. This setup is for an Android Emulator/AVD, not a physical handset.

### Owner test sequence

1. From `functions/`, start the local suite with `npm run serve -- --project ebank-final`. This runs the Functions build and starts Auth, Firestore, Functions, Storage and the UI; it does not deploy to Firebase.
2. In a second terminal at the repository root, run `./gradlew :app:assembleDebug :app:testDebugUnitTest -PuseFirebaseEmulators=true`.
3. Install/run the opted-in build on an Android Emulator using `./gradlew :app:installDebug -PuseFirebaseEmulators=true`.
4. Create synthetic Auth users and matching `users/{uid}` documents in Emulator UI (Officer: role `OFFICER`, status `ACTIVE`; target: role `CUSTOMER`, status `ACTIVE`). Do not import real user records or service-account credentials.
5. Test the Officer capture → Storage upload → `registerCustomerKyc` callable → `kyc/{customerUid}`, `users/{customerUid}.kycStatus`, and `audit_logs` flow. Verify the image remains private and that a repeated/rejected/approved submission follows the documented state rules.

- Emulator UI: `http://127.0.0.1:4000` on the development computer.
- The emulator data is local and disposable. No live seed script, `firebase deploy`, billing change or production write is part of this test.
- Stop if any request appears to target a live Firebase endpoint. Do not proceed to T34 until Emulator and device acceptance are recorded and the Project Owner accepts T33 Phase 2.
