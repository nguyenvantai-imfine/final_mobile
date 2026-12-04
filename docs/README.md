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

**Status: IN PROGRESS** — T39/T40 utility module: hotel and movie booking, flight booking, product catalogue/cart and unified OTP checkout have been implemented in source. Seed, Rules Emulator, Android build and device acceptance remain pending.

- **Flight:** select airline and flight, choose a future date from the schedule calendar, departure time, fare class and 1–4 available seats; price is based on the selected fare class.
- **Hotel/movie:** native calendar pickers enforce future dates; checkout must be later than hotel check-in; movie seats/showtime are checked against the catalogue.
- **Shopping:** browse SHOP catalogue cards, add products to a per-customer local cart, increment/decrement/remove, enter delivery address and checkout. Cart limit is 3 distinct products, quantity 1–5 each.
- TOPUP, FLIGHT, HOTEL, MOVIE, SHOP, GIFT and INSURANCE utility catalogue checkouts now route through the shared OTP screen. The existing BILL flow retains its OTP gate.
- SHOP checkout revalidates products and writes one account debit, one order and one ledger row atomically after OTP. Firestore Rules validate flight schedule/fare/seats, SHOP cart lines/totals and mandatory OTP flags.
- Flight sample catalogue seeder is dry-run by default: run npm run flight-catalog:dry from firebase-seed/ and inspect before npm run flight-catalog:apply. Hotel/movie catalogue remains handled by the booking catalogue seeder.
- Run npm run test:utilities from firestore-tests/ (not firebase-seed/). No successful Rules Emulator, Gradle build or device result has yet been reported for the current T40 changes.
- OTP remains local demo-only. Flight data and providers are simulated; no live airline/merchant API, real settlement or distributed seat/stock locking exists.

See [T39 Utility Module Handoff](T39_UTILITY_MODULE_HANDOFF.md) for implementation details, seed/test commands, limitations and acceptance gates. See [TV1 Progress Log](TV1_PROGRESS.md) for chronological implementation history.

## Face-only eKYC — current implementation

See [Face-only KYC Implementation](FACE_ONLY_KYC_IMPLEMENTATION.md) for the agreed Customer selfie/video capture flow, FPT AI Liveness v3 backend integration, Firestore Base64 face evidence, private Firebase Storage video, Officer manual review, consent version, local Emulator workflow and future cloud deployment commands.

- Customer submits one selfie image and a 5–6 second front-camera video after consent. The authenticated Firebase UID is the account key; email is stored only as contact information.
- Backend sends only the video to FPT AI Liveness. The result is evidence for Officer review, not automatic identity verification.
- Officer must load the selfie and play the video before Approve/Reject; the decision is written by the trusted callable with an audit log.
- For current no-Billing development, use Auth/Firestore/Functions/Storage Emulators and `functions/.secret.local`; do not deploy to cloud. Android build, emulator integration, real FPT API request and device acceptance remain to be verified.

## Authoritative baselines

- Design and screen references: `docs/android-ui/`
- Canonical Firestore schema: `ERD_TDT_BANK_COMPLETE.md`
- Branch and workflow policy: `PROJECT_COMPLETION_ROADMAP.md`


## SHOP catalogue recovery

See [SHOP Catalogue Diagnostic and Seed Handoff](SHOP_CATALOG_HANDOFF.md). From `firebase-seed/`, run `npm run shop-catalog:check` to inspect the live demo project's SHOP records without writing. Review `npm run shop-catalog:dry`, then run `npm run shop-catalog:apply` to create only missing products. The seed defines twelve demo SHOP products and does not modify account balances or transaction records.
