# TDT BANK — COMPLETE DEMO DATABASE ERD

**Document ID:** TDT-FS-ERD-001  
**Status:** PROJECT OWNER AUTHORITATIVE BASELINE  
**Data store:** Cloud Firestore + Firebase Authentication  
**Model:** Logical Firestore document model  
**Collection count:** 16 collections, including the users/{uid}/chat_messages subcollection path  
**Source of truth:** ERD and Mermaid definition supplied directly by the Project Owner on 2026-11-30.  
**Implementation branch:** feature/tv1-phase-1

> All agents and IDE sessions must follow this ERD. Do not introduce a separate bills collection, nested account/transaction collections, or alternate field names unless the Project Owner explicitly approves a versioned change to this document.

---

## 1. Non-negotiable data rules

1. This is a **logical Firestore model**, not a relational SQL schema. PK/UK/FK labels describe document IDs, uniqueness expectations and logical document references; Firestore does not enforce foreign-key constraints automatically.
2. Store each root collection at the document paths defined in Section 3. CHAT_MESSAGES is the one nested collection shown by this ERD: users/{uid}/chat_messages/{messageId}.
3. ACCOUNTS and TRANSACTIONS are root-level collections. Never write users/{uid}/accounts or accounts/{accountId}/transactions as canonical paths.
4. ORDERS is the single order/service-payment collection. Bill-payment documents use type = BILL and the bill-specific fields customerCode, period, and dueDate. **There is no separate bills collection in this ERD.**
5. Firebase Authentication is the credential authority. USERS.email is the canonical Auth email. LOGIN_LOOKUP stores aliases and the same canonical email/UID, never a password, password hash, OTP plaintext or reusable credential.
6. Monetary values are positive integer VND values in Firestore long fields. Direction is represented by credit; do not store signed floating-point money in the canonical ledger. Fees are integer VND. Rates use basis points (annualRateBps), where 480 means 4.80%.
7. OTP verifier/challenge documents are trusted-backend-only. codeHash must never be exposed to the Android client and plaintext OTP must never be stored.
8. Android client writes to balances, accounts, transactions/ledger, orders/payment state, KYC review state, OTP verification state and audit logs must be denied unless a separately approved trusted backend contract explicitly mediates the operation.
9. A referenced document ID is not proof that the referenced document exists or is authorized. Every repository/backend operation must validate ownership, role, status and relationship.
10. Preserve enum spellings and field names in this document. UI-specific labels or legacy Java property names must be mapped at repository/DTO boundaries, not written as alternative Firestore fields.

## 2. Collection inventory

| # | Collection | Canonical document path | Purpose |
|---:|---|---|---|
| 1 | USERS | users/{uid} | Customer and Officer profile; document ID equals Firebase Auth UID |
| 2 | LOGIN_LOOKUP | login_lookup/{key} | Phone/account-number login aliases mapped to canonical UID/email |
| 3 | KYC | kyc/{uid} | Current KYC profile for a Customer |
| 4 | OTP | otp/{otpId} | Server-side OTP challenge/verifier state |
| 5 | CHAT_MESSAGES | users/{uid}/chat_messages/{messageId} | Per-user chatbot conversation |
| 6 | ACCOUNTS | accounts/{accountId} | Checking, Saving and Mortgage accounts |
| 7 | ACCOUNT_LOOKUP | account_lookup/{accountNumber} | Account-number index for recipient lookup |
| 8 | RATES | rates/{rateId} | Saving product interest rates |
| 9 | TRANSACTIONS | transactions/{txId} | Immutable financial ledger rows |
| 10 | LOAN_INSTALLMENTS | loan_installments/{installmentId} | Mortgage repayment schedule |
| 11 | SERVICE_CATALOG | service_catalog/{serviceId} | Supported service/provider catalogue |
| 12 | ORDERS | orders/{orderId} | Bill, top-up, movie, hotel, flight and shop orders |
| 13 | BANKS | banks/{bankCode} | Destination bank catalogue and external transfer fee |
| 14 | AUDIT_LOGS | audit_logs/{logId} | Append-only Officer/system audit events |
| 15 | BRANCHES | branches/{branchId} | Bank branch directory and map coordinates |
| 16 | CONFIG | config/{configId} | Demo/app operating limits and configuration |

## 3. Authoritative ERD

~~~mermaid
erDiagram
    %% TDT BANK - COMPLETE DEMO DATABASE ERD
    %% Logical Firestore model. FK markers represent document references, not SQL constraints.

    USERS ||--o{ ACCOUNTS : owns
    USERS o|--o| ACCOUNTS : default_account
    USERS ||--o{ USERS : creates_users
    USERS ||--o| KYC : has_current_profile
    USERS ||--o{ KYC : registers_kyc
    USERS o|--o{ KYC : reviews_kyc
    USERS ||--o{ OTP : receives
    USERS ||--o{ TRANSACTIONS : performs
    USERS ||--o{ ORDERS : places
    USERS ||--o{ AUDIT_LOGS : acts
    USERS ||--o{ ACCOUNT_LOOKUP : owns_lookup_entries
    USERS ||--o{ RATES : updates_rates
    USERS ||--o{ LOGIN_LOOKUP : has_login_aliases
    USERS ||--o{ CHAT_MESSAGES : has_chat_history

    ACCOUNTS ||--o{ TRANSACTIONS : ledger_entries
    USERS o|--o{ TRANSACTIONS : counterparty
    ACCOUNTS o|--o{ TRANSACTIONS : counterparty_account
    ACCOUNTS ||--|| ACCOUNT_LOOKUP : indexed_by_number
    RATES o|--o{ ACCOUNTS : applies_to_savings
    ACCOUNTS ||--o{ LOAN_INSTALLMENTS : repayment_schedule
    TRANSACTIONS o|--o| LOAN_INSTALLMENTS : pays_installment

    SERVICE_CATALOG ||--o{ ORDERS : selected_for
    ORDERS o|--o| TRANSACTIONS : settled_by
    BANKS o|--o{ TRANSACTIONS : destination_bank

    USERS {
        string uid PK "Document ID = Firebase Auth UID"
        string fullName
        string email UK "Canonical Auth email"
        string phone UK "Normalized phone"
        string address
        string defaultAccountId FK "Optional default account"
        string role "CUSTOMER | OFFICER"
        string status "ACTIVE | LOCKED"
        string kycStatus "NONE | PENDING | APPROVED | REJECTED"
        string createdBy FK "Officer UID; optional"
        timestamp createdAt
        timestamp updatedAt
    }

    LOGIN_LOOKUP {
        string key PK "phone_090... | acc_..."
        string uid FK "Same user UID for each alias"
        string email "Canonical Auth email; no password"
        string identifierType "PHONE | ACCOUNT"
        string normalizedValue
        string status "ACTIVE | LOCKED"
        timestamp updatedAt
    }

    KYC {
        string uid PK "Document ID = customer UID"
        string customerName
        string status "PENDING | APPROVED | REJECTED"
        string photoPath "Firebase Storage path"
        boolean livenessPassed
        string registeredBy FK "Customer or officer UID"
        string reviewedBy FK "Officer UID; optional"
        string note "Review/rejection note"
        timestamp createdAt
        timestamp reviewedAt
    }

    OTP {
        string otpId PK
        string userId FK
        string purpose "TRANSFER | WITHDRAW | BILL | ..."
        long amount "Optional; integer VND"
        string targetAccount "Optional"
        string codeHash "Verifier only; never plaintext"
        string channel "EMAIL | PHONE | MOCK"
        int attempts
        int maxAttempts "Normally 3"
        string status "PENDING | VERIFIED | EXPIRED | BLOCKED"
        timestamp createdAt
        timestamp expiresAt
        timestamp verifiedAt
    }

    CHAT_MESSAGES {
        string id PK
        string text
        boolean fromUser
        string actionLabel
        string actionTarget
        timestamp createdAt
    }

    ACCOUNTS {
        string accountId PK "Stable Firestore document ID"
        string number UK "Customer-facing account number"
        string ownerUid FK
        string type "CHECKING | SAVING | MORTGAGE"
        string currency "VND"
        long balance "Checking/Saving; integer VND"
        long availableBalance "Checking/Saving; integer VND"
        long holdAmount "Checking/Saving; default 0"
        long outstandingPrincipal "Mortgage only; integer VND"
        string status "ACTIVE | LOCKED | CLOSED"
        string rateId FK "Saving only; optional"
        int termMonths "Saving only"
        long loanAmount "Mortgage original principal"
        int annualRateBps "Mortgage; 850 = 8.50%"
        int termYears "Mortgage only"
        string paymentFrequency "MONTHLY | BIWEEKLY"
        timestamp startDate "Mortgage only"
        timestamp maturityDate "When applicable"
        timestamp createdAt
        timestamp updatedAt
    }

    ACCOUNT_LOOKUP {
        string accountNumber PK "Document ID = account number"
        string accountId FK
        string ownerUid FK
        string ownerNameMasked "Transfer confirmation display"
        string status "ACTIVE | LOCKED | CLOSED"
    }

    RATES {
        string rateId PK "e.g. SAVING_12M"
        string productType "SAVING"
        int termMonths
        int annualRateBps "480 = 4.80% per year"
        boolean active
        timestamp effectiveFrom
        timestamp effectiveTo
        string updatedBy FK "Officer UID"
        timestamp updatedAt
    }

    TRANSACTIONS {
        string txId PK
        string ownerUid FK
        string accountId FK "Account for this ledger row"
        string accountNumber
        string groupId "Same ID for paired transfer rows"
        string idempotencyKey UK "Prevents duplicate posting"
        string type "DEPOSIT | WITHDRAW | TRANSFER_OUT | TRANSFER_IN | BILL | TOPUP | MOVIE | HOTEL | FLIGHT | SHOP | PAYMENT_GATEWAY | INTEREST | LOAN_REPAYMENT"
        boolean credit "true = money in; false = money out"
        string counterpartyUid FK "Optional"
        string counterpartyAccountId FK "Optional"
        string toBankCode FK "External transfer only"
        string toAccountNumber "External transfer only"
        long amount "Positive integer VND"
        long fee "Integer VND; default 0"
        long balanceBefore "Integer VND"
        long balanceAfter "Integer VND"
        string description
        string status "PENDING | SUCCESS | FAILED | REVERSED"
        string failureReason "Optional"
        string orderId FK "Optional"
        boolean otpVerified
        boolean faceVerified
        timestamp createdAt
        timestamp completedAt
    }

    LOAN_INSTALLMENTS {
        string installmentId PK
        string accountId FK "Mortgage account"
        int installmentNumber
        timestamp dueDate
        long principalAmount "Integer VND"
        long interestAmount "Integer VND"
        long totalDue "Integer VND"
        long amountPaid "Integer VND; default 0"
        string status "UPCOMING | PAID | OVERDUE"
        string transactionId FK "Optional until paid"
        timestamp paidAt
    }

    SERVICE_CATALOG {
        string serviceId PK
        string category "BILL | TOPUP | MOVIE | HOTEL | FLIGHT | SHOP"
        string providerCode
        string providerName
        string title
        long basePrice "Integer VND; optional for variable bills"
        boolean active
        int displayOrder
        map details "Provider-specific mock options"
        timestamp updatedAt
    }

    ORDERS {
        string orderId PK
        string ownerUid FK
        string serviceId FK
        string type "BILL | TOPUP | MOVIE | HOTEL | FLIGHT | SHOP"
        string itemId "Provider/catalog item ID"
        string itemTitle "Purchase-time snapshot"
        string providerName "Purchase-time snapshot"
        string customerCode "Invoice/account/customer code"
        string period "Bill only"
        timestamp dueDate "Bill only"
        int quantity
        long unitPrice "Integer VND"
        long total "Integer VND"
        string status "UNPAID | PENDING | PAID | FAILED | CANCELLED"
        string transactionId FK "Optional until paid"
        map details "Mock itinerary, room, product, bill data"
        timestamp createdAt
        timestamp paidAt
    }

    BANKS {
        string bankCode PK "VCB | BIDV | ..."
        string name
        long fee "External transfer fee; integer VND"
        boolean active
    }

    AUDIT_LOGS {
        string logId PK
        string actorUid FK
        string actorRole
        string action "CREATE_CUSTOMER | UPDATE_CUSTOMER | LOCK_CUSTOMER | UPDATE_RATES | APPROVE_KYC | REJECT_KYC"
        string targetType "USER | KYC | RATE | ACCOUNT | SYSTEM"
        string targetId
        string detail
        map before "Optional snapshot"
        map after "Optional snapshot"
        timestamp createdAt
    }

    BRANCHES {
        string branchId PK
        string name
        string address
        double lat
        double lng
        string phone
        string openHours
        boolean active
    }

    CONFIG {
        string configId PK "e.g. limits"
        long highValueThreshold "Mock enhanced-verification threshold"
        long dailyLimit "Integer VND"
        int maxOtpAttempts
        int otpValiditySeconds
        timestamp updatedAt
    }
~~~

## 4. Field and relationship interpretation

### 4.1 USERS and authentication

- Document ID is Firebase Auth UID.
- email is the canonical Firebase Authentication email; phone is normalized.
- role is exactly CUSTOMER or OFFICER.
- status is exactly ACTIVE or LOCKED.
- kycStatus is NONE, PENDING, APPROVED, or REJECTED.
- defaultAccountId is optional and must refer to an account owned by this UID.
- createdBy is optional; when present it references the Officer UID responsible for creating the Customer.
- Never store the user's password in Firestore.

### 4.2 LOGIN_LOOKUP

- Document IDs are deterministic aliases such as phone_090... and acc_....
- Each alias points to the same uid and canonical email belonging to one Firebase Auth user.
- identifierType is PHONE or ACCOUNT.
- Use direct document lookup; do not enumerate this collection.
- The ERD does not contain role, password, password hash or OTP data in this collection.

### 4.3 ACCOUNTS and ACCOUNT_LOOKUP

- Account documents are stored at root path accounts/{accountId}.
- ownerUid is the Firebase Auth UID of the owner.
- type is CHECKING, SAVING, or MORTGAGE.
- Checking/Saving use balance, availableBalance, and holdAmount as integer VND.
- Mortgage uses outstandingPrincipal, loanAmount, annualRateBps, termYears, and paymentFrequency; do not treat Mortgage principal as a checking balance.
- rateId is optional and applies to Saving accounts.
- Every account has one matching account_lookup/{accountNumber} document with accountId, ownerUid, masked owner display and status.
- An account number is a string identifier, not a numeric field.

### 4.4 TRANSACTIONS

- Root path: transactions/{txId}.
- Each document is one ledger row for one account, with positive amount and a credit direction.
- balanceBefore and balanceAfter are integer VND ledger snapshots.
- Two sides of a paired internal transfer share groupId; each side has its own transaction document and account owner.
- idempotencyKey must be unique per financial posting to prevent duplicate posting.
- counterpartyUid and counterpartyAccountId are optional references.
- toBankCode references banks/{bankCode} for external transfer only.
- orderId is optional and links a service payment ledger entry to the order.
- The client must not write ledger rows or calculate authoritative balance changes.

### 4.5 LOAN_INSTALLMENTS

- Root path: loan_installments/{installmentId}.
- Each item references a Mortgage account by accountId.
- installmentNumber defines the order within the repayment schedule.
- transactionId is absent/null until a payment has been settled.
- Canonical statuses are UPCOMING, PAID, or OVERDUE; values such as DUE are not part of this ERD.

### 4.6 SERVICE_CATALOG and ORDERS

- service_catalog/{serviceId} defines the available provider/service and optional mock configuration in details.
- orders/{orderId} stores the user's purchase/service request.
- orders.type is BILL, TOPUP, MOVIE, HOTEL, FLIGHT, or SHOP.
- For bill orders, use customerCode, period, and dueDate; these fields are optional for non-bill orders.
- Store itemTitle, providerName, unit price and total as purchase-time snapshots so the order remains understandable if catalogue labels later change.
- transactionId is optional before settlement and linked after trusted payment processing.
- ORDERS is not a financial ledger. The associated settled ledger entry is in TRANSACTIONS.

### 4.7 OTP and security-sensitive data

- otp/{otpId} is created and managed by a trusted backend.
- Only verifier hashes are stored; plaintext OTP must never be persisted.
- The schema supports purpose, amount/target binding, channel, attempt counters, status and expiry/verification timestamps.
- Client Security Rules must deny all reads/writes to OTP verifier documents.
- OTP validity, max attempts, resend and replay protection must be enforced server-side, not trusted to Android UI state.

### 4.8 AUDIT_LOGS, RATES, BANKS, BRANCHES and CONFIG

- audit_logs records actor, role, action, target and optional before/after snapshots. It is append-only from the application perspective; writes must be trusted.
- rates.annualRateBps is basis points, not a percentage decimal; updatedBy references the Officer UID.
- banks is keyed by bankCode, and its fields are bankCode, name, fee, and active.
- branches stores coordinates as lat and lng, plus address, phone, opening hours and active status.
- config stores the agreed settings such as high-value threshold, daily limit, maximum OTP attempts and OTP validity seconds.

## 5. Current repository alignment audit (2026-11-30)

This section distinguishes the target ERD from what was actually found in feature/tv1-phase-1. It is a handoff checklist, not a declaration that all implementation migration is complete.

| Area | Verified current behavior | Alignment / action |
|---|---|---|
| AccountRepository | Reads root accounts, transactions, loan_installments, and rates; queries accounts by ownerUid, transactions by ownerUid + accountId, installments by accountId. It maps Firestore fields such as type, number, balance, rateId, installmentNumber, totalDue, and transactionId into UI models. | Root paths align. Keep canonical Firestore field names; model mapping is an adapter and must be tested. |
| BankDataRepository | Reads root users, kyc, accounts, rates, orders, audit_logs, service_catalog, and branches. | Collection choices align with ERD. Continue auditing exact field names and query/index needs. |
| firestore.rules | Contains root-level matches for users, accounts, transactions, orders, KYC, OTP (deny all), rates, service catalogue, branches, banks, audit logs and config; account reads are owner/Officer scoped. | Security direction broadly matches. Validate every field-level constraint and query shape with Emulator tests before treating as secure. |
| firestore.indexes.json | Defines indexes for transactions, orders, accounts, loan installments, KYC and service catalogue. | Existing indexes are a starting point; compare against every actual compound query. |
| firebase-seed/seed.js | Seeds root collections including users, accounts, transactions, orders, KYC, lookup collections, rates, services, branches, banks, audit logs and config. It deliberately creates fabricated demo data and currently adds isDemo markers. | Root-level design broadly aligns. Treat isDemo as an implementation/demo extension, not a canonical ERD field. Review exact field/enumeration compatibility. |
| FirestoreTestDataSeeder.java | Legacy app-side seeder writes users/{uid}/accounts/{id} and nested transactions, and uses an older banks shape (code, shortName, fullName, swiftCode). | **INCOMPATIBLE / LEGACY. Do not run as a canonical seeder.** Replace or remove only in a separately scoped implementation task after tests and usage audit. |
| UserProfile.java | Java model includes legacy accountNumber and lacks several ERD profile properties (uid, defaultAccountId, kycStatus, createdBy, timestamps). | Keep conversion explicit; add/normalize model fields in a separate model-alignment task, not by changing the Firestore ERD silently. |
| BankAccount.java | UI model uses properties such as userId, accountType, accountNumber, balance (double) and several presentation fields. | Treat as UI model. Repository adapter must map to canonical ownerUid, type, number, integer money and mortgage/saving properties. Do not serialize this class directly as canonical Firestore account data. |
| AccountTransaction.java | UI model uses signed double amount, category, display strings and a timestamp. | Treat as presentation model only. Canonical Firestore ledger uses positive integer amount, credit, balanceBefore, balanceAfter, IDs and timestamps. Do not write the UI model directly to transactions. |
| MortgageInstallment.java | UI model includes DUE, periodNumber, totalPeriods, year and computed presentation values. | Adapt from canonical installmentNumber, dueDate, amount fields and statuses. DUE is not a canonical Firestore enum. |
| LoginActivity | Login uses identifier lookup before Firebase Auth and uses the canonical email for sign-in; the exact lookup behavior must remain synchronized with LOGIN_LOOKUP and Rules. | Keep passwords exclusively in Firebase Auth; verify the lookup fields and aliases against the ERD. |

### 5.1 Known implementation extensions / mismatches

- isDemo appears in the current demo seeder and Rules checks it for the narrowly scoped pre-auth login_lookup access. This is an implementation safety marker not listed in the canonical ERD. Keep it explicitly classified as a demo-only extension; never add real personal identifiers to pre-auth lookup documents.
- FirestoreTestDataSeeder.java is not aligned with root-level ACCOUNTS/TRANSACTIONS and the current BANKS field contract. No new task should invoke it as-is.
- Existing Java UI models are not the Firestore schema. Use explicit repository mappers/DTOs and integer VND (long) at persistence and business boundaries.
- Existing seed.js must be checked against the ERD fields and enum values before any --apply execution. Its dry-run is not evidence that Firebase data has been written.
- The Firestore Rules Emulator suite exists, but the recorded owner run was blocked before test execution by a Firebase CLI Java 21+ prerequisite. Do not claim the Rules tests passed.
- The ERD includes the OTP collection but the current app repository does not provide a trusted OTP backend implementation. Keep OTP runtime operations blocked until a trusted service/API contract exists.
- No claim is made here that these collections are deployed in the live Firebase project.

## 6. Implementation rules for all future agents

1. Before implementing any feature, read this document and docs/FIREBASE_PHASE_2_HANDOFF.md.
2. Read the relevant model and repository code before changing a field or collection.
3. Do not use Java UI model serialization as a shortcut for Firestore writes.
4. Add/update repository mappers and tests when data contracts change.
5. Update firestore.rules, firestore.indexes.json, firebase-seed/seed.js, test fixtures and documentation together when a schema-affecting approved change is made.
6. Never deploy Rules, indexes, seed data or Storage changes to a live Firebase project without separate explicit Project Owner approval.
7. Keep financial writes, OTP verification, KYC review and audit writes server-trusted. If no backend contract exists, mark the runtime capability BLOCKED and implement only safe read/UI states.
8. After each task, update docs/TV1_PROGRESS.md and docs/PROJECT_COMPLETION_ROADMAP.md, include the commit SHA and test evidence, and stop for Project Owner acceptance before beginning another task.

## 7. T07 acceptance boundary

**T07 — ERD / Firestore schema definition: COMPLETE as a design and documentation deliverable** after this file is committed and verified on feature/tv1-phase-1.

This completion means:
- The Project Owner's 16-collection ERD and Mermaid source are recorded as the authoritative schema.
- Collection names, canonical document paths, relationships, field names, types, critical enum values and security boundaries are documented.
- Existing source mismatches are identified and handed off for later code-alignment tasks.

This completion does **not** mean:
- Every Android model or legacy helper has already been migrated.
- All Firestore Rules Emulator tests pass.
- OTP/backend financial writes exist.
- The schema/rules/indexes/seed have been deployed to a live Firebase project.

Any implementation alignment must be tracked as separate code tasks; do not reopen or silently redefine the ERD during those tasks.
