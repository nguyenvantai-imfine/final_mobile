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

<badge>Active</badge> **T33 — Phase 1: Officer-assisted face capture handoff**

- Scope: Officer customer selection → authorized CameraX/ML Kit face challenge → capture a temporary private-cache JPEG → return it to the Officer registration Activity.
- Deliberately out of scope for Phase 1: Firebase Storage upload, Firestore KYC persistence, Officer approval/rejection and Customer status synchronization.
- Do not treat a completed blink/head-turn challenge as verified identity or production-grade liveness.
- The current Submit action remains disabled so the incomplete persistence path cannot write fake KYC data.

See [T33/T34 Execution Handoff](T33_T34_PHASE_1_HANDOFF.md) for exact file ownership, acceptance checks and Phase 2/3 design.

## Authoritative baselines

- Design and screen references: `docs/android-ui/`
- Canonical Firestore schema: `ERD_TDT_BANK_COMPLETE.md`
- Branch and workflow policy: `PROJECT_COMPLETION_ROADMAP.md`
