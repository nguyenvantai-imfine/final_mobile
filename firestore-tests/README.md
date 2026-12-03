# TDT Bank Firestore Rules tests

These tests run only against the local Firestore Emulator. They use the isolated project ID `demo-tdt-bank` and do not deploy Rules or connect to the configured Firebase project `ebank-final`.

## Requirements

- Node.js 22 or later
- npm
- Internet access on the first run to install npm packages and let Firebase CLI download the Firestore Emulator if it is not cached

## Run

From Git Bash or a terminal:

```bash
cd firestore-tests
npm install
npm test
```

To run only electricity/water/Internet bills and all five T39 utility checkout categories:

```bash
npm run test:utilities
```

The test commands start the Firestore Emulator, load the repository's `../firestore.rules`, run the Node.js test suite, and stop the emulator when the tests finish.

## Coverage

- Unauthenticated reads and the deliberately narrow demo-only `login_lookup` exception
- Customer self-profile updates limited to fullName/address, with validation and explicit denials for phone, email, accountNumber, role, status, KYC, account links and financial fields
- Root-collection ownership isolation
- Customer reads for accounts, transactions and loan installments
- Locked-customer restrictions
- Customer reference-data reads and chat-message append constraints
- Denial of client writes to accounts, transactions, OTP, KYC, rates and audit logs
- T38's narrow atomic demo BILL payment exception: EVNHCMC, SAWACO, TDT Net Internet, tuition and television invoice ownership, amount matching, paired Checking debit, immutable ledger, and duplicate/other-owner denial
- T39 TOPUP, FLIGHT, HOTEL, MOVIE, SHOP, GIFT and INSURANCE purchases: Firestore catalog price/provider verification, category-specific order details, atomic paid order + Checking debit + immutable ledger, and denial of price tampering, insufficient balance, catalog-detail tampering, unpaired orders and cross-customer account writes
- Officer read permissions and denial of privileged client-side writes
- T41 face enrollment: Customer-only own-document reads, Officer pending-profile reads/listing, consent metadata, Customer self-approval denial, Officer-only review-field updates, atomic users.kycStatus mirroring, rejected-profile resubmission, and high-value transaction denial without an APPROVED face enrollment
- Demo-only account lookup

The tests seed synthetic data into the local Emulator using the test library's rules-disabled setup. No live Firestore records are read, changed or deleted.

A passing suite validates the checked-in Rules against these test cases. It does not prove that the same Rules are deployed to Firebase production, nor does it test a separate backend using Admin SDK credentials (Admin SDK bypasses Firestore client Rules).


## Configuration note

The isolated `firestore-tests/firebase.json` config sets only the local Emulator host/port. The test runner reads the repository-root `../firestore.rules` in `firestore.rules.test.js` and passes its contents to `initializeTestEnvironment`. Do not add `../firestore.rules` or `../firestore.indexes.json` to the nested Firebase CLI config: Firebase CLI rejects project files outside the nested `firestore-tests` project directory.
