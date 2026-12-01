# TDT Bank — Documentation Index

**Repository:** `nguyenvantai-imfine/final_mobile`  
**Active integration branch:** `feature/tv1-phase-1`  
**Package:** `com.example.ck_mobile`

## Start here (all coding agents / IDE agents)

1. Read [Project Completion Roadmap](PROJECT_COMPLETION_ROADMAP.md) for branch, architecture, security and integration rules.
2. Read [Current T33/T34 Execution Handoff](T33_T34_PHASE_1_HANDOFF.md) before changing eKYC code. It defines the active task, phase boundaries, current source status, acceptance checklist and next steps.
3. Read [T29/T30 Face Security Handoff](T29_T30_FACE_SECURITY_HANDOFF.md) before changing the shared CameraX/ML Kit face challenge or high-value transaction flow.
4. Read [Complete Firestore ERD](ERD_TDT_BANK_COMPLETE.md) before changing collection names, fields or document paths.
5. Read [Firebase Phase 2 Handoff](FIREBASE_PHASE_2_HANDOFF.md) before changing Firebase configuration, Rules, Functions, Storage or seed workflows.
6. Read [TV1 Progress Log](TV1_PROGRESS.md) when you need the detailed implementation history.

## Current work

**Status: IN PROGRESS** — T33 Phase 2: Firebase Storage upload + trusted KYC persistence

- T33 Phase 1 camera capture handoff was device-tested by the Project Owner: all 7 acceptance steps passed on 2026-12-02.
- Current source flow: Officer captures JPEG → Android uploads to the private `kyc/{customerUid}/{fileName}` Storage path → callable `registerCustomerKyc` validates Officer, Customer and image → trusted transaction writes canonical `kyc/{uid}`, mirrors `users/{uid}.kycStatus = PENDING`, and appends audit log.
- Firestore client Rules remain restrictive; Android does not write KYC or audit records directly.
- Owner reports `:app:testDebugUnitTest` BUILD SUCCESSFUL and Functions `npm test` passed 18/18 (TypeScript build included). The Functions test was run under Node v24.14.1 even though the package requires Node 22, so rerun under Node 22; `:app:assembleDebug` after Phase 2, Emulator integration and live backend acceptance remain pending.
- `npm install` reported 8 moderate vulnerabilities; inspect with `npm audit` and do not apply forced upgrades blindly. Both Cloud Storage for Firebase and Cloud Functions require Blaze billing (Storage requirement effective 2026-02-03); do not upgrade or deploy without separate Project Owner approval.
- The blink/head-turn challenge and `livenessPassed` flag remain demo-only and are not proof of identity or production-grade liveness.

See [T33/T34 Execution Handoff](T33_T34_PHASE_1_HANDOFF.md) for exact file ownership, state transitions, validation status and T34 boundary.

## Authoritative baselines

- Design and screen references: `docs/android-ui/`
- Canonical Firestore schema: `ERD_TDT_BANK_COMPLETE.md`
- Branch and workflow policy: `PROJECT_COMPLETION_ROADMAP.md`
