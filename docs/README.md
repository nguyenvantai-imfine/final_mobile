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

**Status: IN PROGRESS** — T39 utility module: hotel reservations and movie tickets have been implemented in source; owner-side seed, Rules Emulator, Android build and device verification are pending.

- Hotel flow: choose hotel and room type, check-in/check-out, guests and nights; validate catalogue room/capacity and calculate nightly total.
- Movie flow: choose cinema/movie, date/showtime and available seats; validate catalogue availability and calculate per-seat total.
- Booking dates use native calendar pickers; all dates must be after today. Hotel checkout must be at least one day after check-in and cannot be selected before check-in.
- Both flows reuse the shared local demo OTP and atomic demo utility checkout path. Result screens explicitly state that no real hotel/cinema reservation or external payment is confirmed.
- Firestore Rules and Emulator test source include OTP enforcement, hotel room/capacity validation, movie showtime/seat availability and duplicate-seat rejection.
- The booking catalogue seeder is dry-run by default and plans 4 hotel room records + 8 cinema/movie records. Review `npm run booking-catalog:dry` from `firebase-seed/` before any apply.
- Run `npm run test:utilities` from `firestore-tests/` (not `firebase-seed/`). The Owner has not yet reported a successful run for this booking extension; do not treat source-level checks as test execution.
- OTP remains local demo-only; providers are simulated, and movie seats do not have transactional shared locking. No real provider booking/payment is integrated.

See [T39 Utility Module Handoff](T39_UTILITY_MODULE_HANDOFF.md) for exact implementation, commands, limitations and acceptance gates. See [TV1 Progress Log](TV1_PROGRESS.md) for chronological implementation history.

## Authoritative baselines

- Design and screen references: `docs/android-ui/`
- Canonical Firestore schema: `ERD_TDT_BANK_COMPLETE.md`
- Branch and workflow policy: `PROJECT_COMPLETION_ROADMAP.md`
