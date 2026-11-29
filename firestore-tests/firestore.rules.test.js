import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { after, before, beforeEach, describe, it } from "node:test";

import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment
} from "@firebase/rules-unit-testing";

import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where
} from "firebase/firestore";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const projectId = "demo-tdt-bank";
const rules = readFileSync(path.resolve(__dirname, "../firestore.rules"), "utf8");

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId,
    firestore: {
      host: "127.0.0.1",
      port: 8080,
      rules
    }
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  await testEnv.clearFirestore();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();

    const seedDocuments = [
      ["users/alice", {
        role: "CUSTOMER", status: "ACTIVE", fullName: "Alice Customer",
        email: "alice@tdtbank.demo", phone: "0900000001", address: "1 Alice Street",
        accountNumber: "100000000001", kycStatus: "APPROVED", defaultAccountId: "alice-checking"
      }],
      ["users/bob", {
        role: "CUSTOMER", status: "ACTIVE", fullName: "Bob Customer",
        email: "bob@tdtbank.demo", phone: "0900000002", address: "2 Bob Street",
        accountNumber: "100000000002", kycStatus: "PENDING", defaultAccountId: "bob-checking"
      }],
      ["users/officer", {
        role: "OFFICER", status: "ACTIVE", fullName: "Officer Demo",
        email: "officer@tdtbank.demo", phone: "0900000003", address: "3 Officer Street",
        accountNumber: "100000000003", kycStatus: "APPROVED"
      }],
      ["users/locked", {
        role: "CUSTOMER", status: "LOCKED", fullName: "Locked Customer",
        email: "locked@tdtbank.demo", phone: "0900000004", address: "4 Locked Street",
        accountNumber: "100000000004", kycStatus: "PENDING"
      }],

      ["accounts/alice-checking", {
        accountId: "alice-checking", ownerUid: "alice", type: "CHECKING", balance: 1000000
      }],
      ["accounts/alice-mortgage", {
        accountId: "alice-mortgage", ownerUid: "alice", type: "MORTGAGE", outstandingPrincipal: 50000000
      }],
      ["accounts/bob-checking", {
        accountId: "bob-checking", ownerUid: "bob", type: "CHECKING", balance: 2000000
      }],

      ["transactions/tx-alice", {
        ownerUid: "alice", accountId: "alice-checking", amount: 100000, status: "SUCCESS"
      }],
      ["transactions/tx-bob", {
        ownerUid: "bob", accountId: "bob-checking", amount: 200000, status: "SUCCESS"
      }],

      ["orders/order-alice", { ownerUid: "alice", status: "PENDING" }],
      ["orders/order-bob", { ownerUid: "bob", status: "PENDING" }],
      ["kyc/alice", { status: "PENDING" }],
      ["kyc/bob", { status: "APPROVED" }],
      ["otp/otp-alice", { codeHash: "not-for-client" }],
      ["rates/rate-12", { active: true, annualRateBps: 580 }],
      ["service_catalog/electricity", { active: true, displayOrder: 1 }],
      ["branches/branch-01", { active: true, branchName: "Demo Branch" }],
      ["banks/TDT", { active: true }],
      ["config/demo", { active: true }],
      ["audit_logs/audit-01", { actorUid: "officer", action: "DEMO_EVENT" }],

      ["loan_installments/alice-installment", {
        ownerUid: "alice", accountId: "alice-mortgage", installmentNumber: 1,
        principalAmount: 1000000, interestAmount: 100000
      }],
      ["loan_installments/bob-installment", {
        ownerUid: "bob", accountId: "bob-checking", installmentNumber: 1,
        principalAmount: 1000000, interestAmount: 100000
      }],

      ["login_lookup/valid-demo", {
        isDemo: true, status: "ACTIVE", email: "alice@tdtbank.demo"
      }],
      ["login_lookup/locked-demo", {
        isDemo: true, status: "LOCKED", email: "locked@tdtbank.demo"
      }],
      ["login_lookup/invalid-domain", {
        isDemo: true, status: "ACTIVE", email: "alice@gmail.com"
      }],
      ["account_lookup/012345678901", { isDemo: true, ownerUid: "alice" }]
    ];

    for (const [documentPath, data] of seedDocuments) {
      await setDoc(doc(db, documentPath), data);
    }
  });
});

function customerDb(uid = "alice") {
  return testEnv.authenticatedContext(uid).firestore();
}

function officerDb() {
  return testEnv.authenticatedContext("officer").firestore();
}

describe("TDT Bank Firestore Rules – unauthenticated access", () => {
  it("denies private banking data but permits only valid demo login lookup", async () => {
    const db = testEnv.unauthenticatedContext().firestore();

    await assertFails(getDoc(doc(db, "users/alice")));
    await assertFails(getDoc(doc(db, "accounts/alice-checking")));
    await assertFails(getDocs(collection(db, "transactions")));
    await assertFails(getDocs(collection(db, "orders")));

    await assertSucceeds(getDoc(doc(db, "login_lookup/valid-demo")));
    await assertSucceeds(getDoc(doc(db, "login_lookup/locked-demo")));
    await assertFails(getDoc(doc(db, "login_lookup/invalid-domain")));
    await assertFails(getDocs(collection(db, "login_lookup")));
  });
});


describe("Customer self-service profile updates", () => {
  it("allows an active customer to update only their own full name", async () => {
    const db = customerDb("alice");

    await assertSucceeds(updateDoc(doc(db, "users/alice"), {
      fullName: "Alice Updated"
    }));

    const snapshot = await assertSucceeds(getDoc(doc(db, "users/alice")));
    assert.equal(snapshot.get("fullName"), "Alice Updated");
    assert.equal(snapshot.get("address"), "1 Alice Street");
  });

  it("allows an active customer to update only their own address", async () => {
    const db = customerDb("alice");

    await assertSucceeds(updateDoc(doc(db, "users/alice"), {
      address: "25 New Alice Street"
    }));

    const snapshot = await assertSucceeds(getDoc(doc(db, "users/alice")));
    assert.equal(snapshot.get("address"), "25 New Alice Street");
    assert.equal(snapshot.get("fullName"), "Alice Customer");
  });

  it("allows an active customer to update fullName and address together", async () => {
    const db = customerDb("alice");

    await assertSucceeds(updateDoc(doc(db, "users/alice"), {
      fullName: "Alice New Name",
      address: "88 Updated Alice Avenue"
    }));

    const snapshot = await assertSucceeds(getDoc(doc(db, "users/alice")));
    assert.equal(snapshot.get("fullName"), "Alice New Name");
    assert.equal(snapshot.get("address"), "88 Updated Alice Avenue");
  });

  it("rejects invalid fullName and address values", async () => {
    const db = customerDb("alice");

    await assertFails(updateDoc(doc(db, "users/alice"), { fullName: "A" }));
    await assertFails(updateDoc(doc(db, "users/alice"), { fullName: "   " }));
    await assertFails(updateDoc(doc(db, "users/alice"), { fullName: "N".repeat(81) }));
    await assertFails(updateDoc(doc(db, "users/alice"), { fullName: 123 }));
    await assertFails(updateDoc(doc(db, "users/alice"), { address: "1234" }));
    await assertFails(updateDoc(doc(db, "users/alice"), { address: "     " }));
    await assertFails(updateDoc(doc(db, "users/alice"), { address: "A".repeat(201) }));
    await assertFails(updateDoc(doc(db, "users/alice"), { address: 123 }));
  });

  it("denies changes to phone, email, account identifiers, role, status, KYC and financial fields", async () => {
    const db = customerDb("alice");
    const protectedUpdates = [
      { phone: "0900000099" },
      { email: "attacker@example.com" },
      { accountNumber: "999999999999" },
      { role: "OFFICER" },
      { status: "LOCKED" },
      { kycStatus: "APPROVED" },
      { defaultAccountId: "bob-checking" },
      { balance: 999999999 },
      { fullName: "Malicious Name", role: "OFFICER" }
    ];

    for (const patch of protectedUpdates) {
      await assertFails(updateDoc(doc(db, "users/alice"), patch));
    }
  });

  it("denies updates to another user's profile and updates by locked, officer or unauthenticated users", async () => {
    const activeCustomer = customerDb("alice");
    const lockedCustomer = customerDb("locked");
    const officer = officerDb();
    const unauthenticated = testEnv.unauthenticatedContext().firestore();

    await assertFails(updateDoc(doc(activeCustomer, "users/bob"), {
      fullName: "Changed by Alice"
    }));
    await assertFails(updateDoc(doc(lockedCustomer, "users/locked"), {
      fullName: "Locked Profile Changed"
    }));
    await assertFails(updateDoc(doc(officer, "users/officer"), {
      fullName: "Officer Self Edit"
    }));
    await assertFails(updateDoc(doc(unauthenticated, "users/alice"), {
      fullName: "Anonymous Edit"
    }));
  });

  it("continues to deny customer profile creation and deletion", async () => {
    const db = customerDb("alice");

    const newCustomerDb = customerDb("new-customer");
    await assertFails(setDoc(doc(newCustomerDb, "users/new-customer"), {
      role: "CUSTOMER", status: "ACTIVE", fullName: "New Customer"
    }));
    await assertFails(deleteDoc(doc(db, "users/alice")));
  });
});

describe("Customer ownership and least privilege", () => {
  it("allows a customer to read only their own profile", async () => {
    const db = customerDb("alice");

    await assertSucceeds(getDoc(doc(db, "users/alice")));
    await assertFails(getDoc(doc(db, "users/bob")));
    await assertFails(getDocs(collection(db, "users")));
  });

  it("allows a customer to query only their own root accounts", async () => {
    const db = customerDb("alice");

    const ownAccounts = query(
      collection(db, "accounts"),
      where("ownerUid", "==", "alice")
    );
    const foreignAccounts = query(
      collection(db, "accounts"),
      where("ownerUid", "==", "bob")
    );

    const result = await assertSucceeds(getDocs(ownAccounts));
    assert.equal(result.size, 2);

    await assertFails(getDoc(doc(db, "accounts/bob-checking")));
    await assertFails(getDocs(foreignAccounts));
    await assertFails(getDocs(collection(db, "accounts")));
  });

  it("allows a customer to read only their own transaction ledger", async () => {
    const db = customerDb("alice");

    const ownTransactions = query(
      collection(db, "transactions"),
      where("ownerUid", "==", "alice")
    );
    const foreignTransactions = query(
      collection(db, "transactions"),
      where("ownerUid", "==", "bob")
    );

    const result = await assertSucceeds(getDocs(ownTransactions));
    assert.equal(result.size, 1);
    assert.equal(result.docs[0].id, "tx-alice");

    await assertFails(getDoc(doc(db, "transactions/tx-bob")));
    await assertFails(getDocs(foreignTransactions));
    await assertFails(getDocs(collection(db, "transactions")));
  });

  it("allows installment reads only through an account owned by the customer", async () => {
    const db = customerDb("alice");

    await assertSucceeds(getDoc(doc(db, "loan_installments/alice-installment")));
    await assertFails(getDoc(doc(db, "loan_installments/bob-installment")));

    const ownSchedule = query(
      collection(db, "loan_installments"),
      where("accountId", "==", "alice-mortgage"),
      orderBy("installmentNumber")
    );
    const result = await assertSucceeds(getDocs(ownSchedule));
    assert.equal(result.size, 1);
  });

  it("allows active customers to read reference/catalog data", async () => {
    const db = customerDb("alice");

    await assertSucceeds(getDocs(collection(db, "rates")));
    await assertSucceeds(getDocs(collection(db, "service_catalog")));
    await assertSucceeds(getDocs(collection(db, "branches")));
    await assertSucceeds(getDocs(collection(db, "banks")));
    await assertSucceeds(getDocs(collection(db, "config")));
    await assertSucceeds(getDoc(doc(db, "kyc/alice")));
    await assertFails(getDoc(doc(db, "kyc/bob")));

    await assertSucceeds(getDoc(doc(db, "orders/order-alice")));
    await assertFails(getDoc(doc(db, "orders/order-bob")));
    await assertFails(getDocs(collection(db, "audit_logs")));
  });

  it("allows a customer to append only their own constrained chat messages", async () => {
    const db = customerDb("alice");

    await assertSucceeds(setDoc(doc(db, "users/alice/chat_messages/msg-1"), {
      id: "msg-1",
      text: "Show my latest transactions",
      fromUser: true,
      createdAt: serverTimestamp()
    }));

    await assertFails(setDoc(doc(db, "users/bob/chat_messages/msg-foreign"), {
      id: "msg-foreign",
      text: "Cross-user message",
      fromUser: true
    }));

    await assertFails(setDoc(doc(db, "users/alice/chat_messages/msg-system"), {
      id: "msg-system",
      text: "Pretend to be the system",
      fromUser: false
    }));

    await assertFails(updateDoc(doc(db, "users/alice/chat_messages/msg-1"), {
      text: "Edited after append"
    }));
    await assertFails(deleteDoc(doc(db, "users/alice/chat_messages/msg-1")));
  });

  it("denies all client mutations to financial, KYC, OTP and audit collections", async () => {
    const db = customerDb("alice");

    await assertFails(setDoc(doc(db, "users/new-customer"), {
      role: "CUSTOMER", status: "ACTIVE"
    }));
    await assertFails(updateDoc(doc(db, "users/alice"), { role: "OFFICER" }));
    await assertFails(setDoc(doc(db, "accounts/new-account"), {
      ownerUid: "alice", type: "CHECKING", balance: 999999999
    }));
    await assertFails(updateDoc(doc(db, "accounts/alice-checking"), { balance: 999999999 }));
    await assertFails(setDoc(doc(db, "transactions/fake-tx"), {
      ownerUid: "alice", accountId: "alice-checking", amount: 1
    }));
    await assertFails(setDoc(doc(db, "orders/fake-order"), {
      ownerUid: "alice", status: "SUCCESS"
    }));
    await assertFails(setDoc(doc(db, "kyc/fake-user"), { status: "APPROVED" }));
    await assertFails(setDoc(doc(db, "otp/fake-otp"), { codeHash: "123456" }));
    await assertFails(getDoc(doc(db, "otp/otp-alice")));
    await assertFails(setDoc(doc(db, "audit_logs/fake-audit"), { action: "FAKE" }));
    await assertFails(updateDoc(doc(db, "rates/rate-12"), { annualRateBps: 9900 }));
  });

  it("denies protected operational reads for a locked customer", async () => {
    const db = customerDb("locked");

    // The profile owner can still fetch their own profile to render the locked state.
    await assertSucceeds(getDoc(doc(db, "users/locked")));
    await assertFails(getDoc(doc(db, "accounts/alice-checking")));
    await assertFails(getDocs(query(
      collection(db, "accounts"),
      where("ownerUid", "==", "locked")
    )));
    await assertFails(getDocs(collection(db, "rates")));
    await assertFails(setDoc(doc(db, "users/locked/chat_messages/blocked"), {
      id: "blocked", text: "Must be denied", fromUser: true
    }));
  });
});

describe("Officer permissions", () => {
  it("allows an active officer to read operational collections", async () => {
    const db = officerDb();

    await assertSucceeds(getDocs(collection(db, "users")));
    await assertSucceeds(getDocs(collection(db, "accounts")));
    await assertSucceeds(getDocs(collection(db, "transactions")));
    await assertSucceeds(getDocs(collection(db, "orders")));
    await assertSucceeds(getDocs(collection(db, "kyc")));
    await assertSucceeds(getDocs(collection(db, "audit_logs")));
    await assertSucceeds(getDoc(doc(db, "accounts/bob-checking")));
  });

  it("does not allow an officer to mutate privileged records directly", async () => {
    const db = officerDb();

    await assertFails(updateDoc(doc(db, "users/alice"), { status: "LOCKED" }));
    await assertFails(updateDoc(doc(db, "accounts/alice-checking"), { balance: 0 }));
    await assertFails(updateDoc(doc(db, "kyc/alice"), { status: "APPROVED" }));
    await assertFails(updateDoc(doc(db, "rates/rate-12"), { annualRateBps: 10000 }));
    await assertFails(setDoc(doc(db, "audit_logs/manual"), { actorUid: "officer" }));
  });
});

describe("Pre-auth account lookup", () => {
  it("allows only an active authenticated demo user to read a demo account lookup", async () => {
    const activeDb = customerDb("alice");
    const lockedDb = customerDb("locked");
    const unauthenticatedDb = testEnv.unauthenticatedContext().firestore();

    await assertSucceeds(getDoc(doc(activeDb, "account_lookup/012345678901")));
    await assertFails(getDoc(doc(lockedDb, "account_lookup/012345678901")));
    await assertFails(getDoc(doc(unauthenticatedDb, "account_lookup/012345678901")));
    await assertFails(getDocs(collection(activeDb, "account_lookup")));
  });
});
