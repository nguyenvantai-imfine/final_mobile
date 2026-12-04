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
  increment,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch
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
      port: 8081,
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
      ["users/charlie", {
        role: "CUSTOMER", status: "ACTIVE", fullName: "Charlie Customer",
        email: "charlie@tdtbank.demo", phone: "0900000005", address: "5 Charlie Street",
        accountNumber: "100000000005", kycStatus: "NONE"
      }],
      ["biometric_faces/alice", { kycStatus: "APPROVED" }],
      ["biometric_faces/bob", { kycStatus: "PENDING_REVIEW" }],

      ["accounts/alice-checking", {
        accountId: "alice-checking", number: "100000000001",
        ownerUid: "alice", type: "CHECKING", status: "ACTIVE", isDemo: true,
        balance: 1000000, availableBalance: 900000, holdAmount: 100000
      }],
      ["accounts/alice-mortgage", {
        accountId: "alice-mortgage", ownerUid: "alice", type: "MORTGAGE", outstandingPrincipal: 50000000
      }],
      ["accounts/bob-checking", {
        accountId: "bob-checking", number: "100000000002",
        ownerUid: "bob", type: "CHECKING", status: "ACTIVE", isDemo: true,
        balance: 2000000, availableBalance: 2000000, holdAmount: 0
      }],

      ["transactions/tx-alice", {
        ownerUid: "alice", accountId: "alice-checking", amount: 100000, status: "SUCCESS"
      }],
      ["transactions/tx-bob", {
        ownerUid: "bob", accountId: "bob-checking", amount: 200000, status: "SUCCESS"
      }],

      ["orders/order-alice", { ownerUid: "alice", status: "PENDING" }],
      ["orders/order-bob", { ownerUid: "bob", status: "PENDING" }],
      ["orders/t38-electric-alice", {
        ownerUid: "alice", type: "BILL", isDemo: true,
        serviceId: "ELEC_EVNHCMC", itemId: "ELEC_EVNHCMC",
        itemTitle: "Hóa đơn tiền điện", providerName: "Điện lực TP. Hồ Chí Minh",
        customerCode: "DEMO-ELECTRIC-001", period: "12/2026",
        total: 200000, unitPrice: 200000, quantity: 1,
        status: "UNPAID", transactionId: null,
        dueDate: new Date("2026-12-20T00:00:00.000Z"),
        details: { demo: true, customerName: "Alice Customer" }
      }],
      ["orders/t38-electric-bob", {
        ownerUid: "bob", type: "BILL", isDemo: true,
        serviceId: "ELEC_EVNHCMC", itemId: "ELEC_EVNHCMC",
        itemTitle: "Hóa đơn tiền điện", providerName: "Điện lực TP. Hồ Chí Minh",
        customerCode: "DEMO-ELECTRIC-001", period: "12/2026",
        total: 200000, unitPrice: 200000, quantity: 1,
        status: "UNPAID", transactionId: null,
        dueDate: new Date("2026-12-20T00:00:00.000Z"),
        details: { demo: true, customerName: "Bob Customer" }
      }],
      ["orders/t38-water-alice", {
        ownerUid: "alice", type: "BILL", isDemo: true,
        serviceId: "WATER_SAWACO", itemId: "WATER_SAWACO",
        itemTitle: "Hóa đơn tiền nước", providerName: "Sawaco",
        customerCode: "DEMO-WATER-001", period: "12/2026",
        total: 140000, unitPrice: 140000, quantity: 1,
        status: "UNPAID", transactionId: null,
        dueDate: new Date("2026-12-22T00:00:00.000Z"),
        details: { demo: true, customerName: "Alice Customer", meterCode: "SAW-METER-001" }
      }],
      ["orders/t38-internet-alice", {
        ownerUid: "alice", type: "BILL", isDemo: true,
        serviceId: "BILL_INTERNET", itemId: "BILL_INTERNET",
        itemTitle: "Hóa đơn Internet", providerName: "TDT Net",
        customerCode: "DEMO-INTERNET-001", period: "12/2026",
        total: 220000, unitPrice: 220000, quantity: 1,
        status: "UNPAID", transactionId: null,
        dueDate: new Date("2026-12-25T00:00:00.000Z"),
        details: { demo: true, customerName: "Alice Customer", serviceAddress: "25 Nguyễn Huệ", packageName: "300 Mbps" }
      }],
      ["orders/t38-tuition-alice", {
        ownerUid: "alice", type: "BILL", isDemo: true,
        serviceId: "BILL_TUITION", itemId: "BILL_TUITION",
        itemTitle: "Hóa đơn học phí", providerName: "Đại học TDT",
        customerCode: "DEMO-TUITION-001", period: "HK1/2026-2027",
        total: 2500000, unitPrice: 2500000, quantity: 1,
        status: "UNPAID", transactionId: null,
        dueDate: new Date("2026-12-22T00:00:00.000Z"),
        details: {
          demo: true, customerName: "Alice Customer",
          studentCode: "DEMO-STUDENT-001",
          semester: "Học kỳ I năm học 2026–2027",
          consumption: "Học phí và lệ phí học kỳ I"
        }
      }],
      ["orders/t38-tv-alice", {
        ownerUid: "alice", type: "BILL", isDemo: true,
        serviceId: "BILL_TV", itemId: "BILL_TV",
        itemTitle: "Hóa đơn truyền hình", providerName: "TDT Television",
        customerCode: "DEMO-TV-001", period: "12/2026",
        total: 180000, unitPrice: 180000, quantity: 1,
        status: "UNPAID", transactionId: null,
        dueDate: new Date("2026-12-25T00:00:00.000Z"),
        details: {
          demo: true, customerName: "Alice Customer",
          serviceAddress: "25 Nguyễn Huệ",
          meterCode: "TV-001",
          packageName: "Truyền hình số Premium Demo"
        }
      }],
      ["kyc/alice", { status: "PENDING" }],
      ["kyc/bob", { status: "APPROVED" }],
      ["otp/otp-alice", { codeHash: "not-for-client" }],
      ["rates/rate-12", {
        rateId: "rate-12", productType: "SAVING", termMonths: 12,
        active: true, isDemo: true, annualRateBps: 580,
        effectiveFrom: new Date("2026-11-01T00:00:00.000Z"),
        updatedAt: new Date("2026-11-01T00:00:00.000Z"), updatedBy: "officer"
      }],
      ["service_catalog/electricity", { active: true, displayOrder: 1 }],
      ["service_catalog/BILL_INTERNET", {
        serviceId: "BILL_INTERNET", category: "BILL", providerCode: "TDT_NET",
        providerName: "TDT Net", active: true, isDemo: true
      }],
      ["service_catalog/MOBILE_VIETTEL", {
        serviceId: "MOBILE_VIETTEL", category: "TOPUP", providerCode: "VIETTEL",
        providerName: "Viettel", active: true, isDemo: true
      }],
      ["service_catalog/FLIGHT_VNA", {
        serviceId: "FLIGHT_VNA", category: "FLIGHT", providerCode: "VNA",
        providerName: "Vietnam Airlines", active: true, isDemo: true
      }],
      ["service_catalog/HOTEL_DEMO", {
        serviceId: "HOTEL_DEMO", category: "HOTEL", providerCode: "TDT_STAY",
        providerName: "TDT Stay", active: true, isDemo: true
      }],
      ["service_catalog/MOVIE_CGV", {
        serviceId: "MOVIE_CGV", category: "MOVIE", providerCode: "CGV",
        providerName: "CGV Cinemas", active: true, isDemo: true
      }],
      ["service_catalog/SHOP_DEMO", {
        serviceId: "SHOP_DEMO", category: "SHOP", providerCode: "TDT_MART",
        providerName: "TDT Mart", active: true, isDemo: true
      }],
      ["service_catalog/GIFT_DEMO", {
        serviceId: "GIFT_DEMO", category: "GIFT", providerCode: "TDT_GIFT",
        providerName: "TDT Gift", active: true, isDemo: true
      }],
      ["service_catalog/INSURANCE_DEMO", {
        serviceId: "INSURANCE_DEMO", category: "INSURANCE", providerCode: "TDT_INSURANCE",
        providerName: "TDT Insurance", active: true, isDemo: true
      }],
      ["service_catalog/BILL_TUITION", {
        serviceId: "BILL_TUITION", category: "BILL", providerCode: "TDT_TUITION",
        providerName: "Đại học TDT", active: true, isDemo: true
      }],
      ["service_catalog/BILL_TV", {
        serviceId: "BILL_TV", category: "BILL", providerCode: "TDT_TV",
        providerName: "TDT Television", active: true, isDemo: true
      }],
      ["utility_catalog/TOPUP_VIETTEL_100000", {
        category: "TOPUP", serviceId: "MOBILE_VIETTEL", providerCode: "VIETTEL",
        providerName: "Viettel", title: "Nạp Viettel 100.000 đ",
        description: "Nạp điện thoại demo", priceVnd: 100000,
        displayOrder: 1, details: { denominationVnd: 100000 },
        active: true, isDemo: true
      }],
      ["utility_catalog/FLIGHT_VNA_TEST", {
        category: "FLIGHT", serviceId: "FLIGHT_VNA", providerCode: "VNA",
        providerName: "Vietnam Airlines", title: "TP. Hồ Chí Minh → Hà Nội",
        description: "Vé máy bay demo", priceVnd: 250000,
        displayOrder: 1, details: {
          scheduleVersion: 1, flightCode: "VN210",
          originCity: "TP. Hồ Chí Minh", destinationCity: "Hà Nội",
          availableDates: ["2027-01-15"],
          departureTimes: ["06:30"],
          arrivalByDeparture: { "06:30": "08:40" },
          fareClasses: ["ECONOMY", "BUSINESS"],
          farePrices: { ECONOMY: 250000, BUSINESS: 500000 },
          seatLayout: ["A1", "A2", "A3"],
          availableSeats: ["A1", "A2", "A3"], blockedSeats: []
        },
        active: true, isDemo: true
      }],
      ["utility_catalog/HOTEL_TDT_TEST", {
        category: "HOTEL", serviceId: "HOTEL_DEMO", providerCode: "TDT_STAY",
        providerName: "TDT Stay", title: "TDT Central Hotel",
        description: "Phòng Deluxe", priceVnd: 150000,
        displayOrder: 1, details: {
          hotelName: "TDT Central Hotel", city: "TP. Hồ Chí Minh",
          roomType: "DELUXE", maxGuests: 3
        },
        active: true, isDemo: true
      }],
      ["utility_catalog/MOVIE_CGV_TEST", {
        category: "MOVIE", serviceId: "MOVIE_CGV", providerCode: "CGV",
        providerName: "CGV Cinemas", title: "Hành Tinh Xanh",
        description: "Vé 2D", priceVnd: 100000,
        displayOrder: 1, details: {
          movieTitle: "Hành Tinh Xanh", cinemaName: "CGV Vincom",
          showtimes: ["10:00", "19:30"],
          seatLayout: ["A2", "A3", "A4"],
          availableSeats: ["A2", "A3"], blockedSeats: ["A4"]
        },
        active: true, isDemo: true
      }],
      ["utility_catalog/SHOP_MART_TEST", {
        category: "SHOP", serviceId: "SHOP_DEMO", providerCode: "TDT_MART",
        providerName: "TDT Mart", title: "Nồi cơm điện",
        description: "Sản phẩm gia dụng demo", priceVnd: 100000,
        displayOrder: 1, details: { productName: "Nồi cơm điện", sku: "SHOP_MART_TEST" },
        active: true, isDemo: true
      }],
      ["utility_catalog/SHOP_TECH_TEST", {
        category: "SHOP", serviceId: "SHOP_DEMO", providerCode: "TDT_MART",
        providerName: "TDT Mart", title: "Tai nghe không dây",
        description: "Phụ kiện công nghệ demo", priceVnd: 200000,
        displayOrder: 2, details: { productName: "Tai nghe không dây", sku: "SHOP_TECH_TEST" },
        active: true, isDemo: true
      }],
      ["utility_catalog/GIFT_VOUCHER_TEST", {
        category: "GIFT", serviceId: "GIFT_DEMO", providerCode: "TDT_GIFT",
        providerName: "TDT Gift", title: "Voucher mua sắm 100.000 đ",
        description: "E-voucher quà tặng demo", priceVnd: 100000,
        displayOrder: 1, details: { voucherName: "Voucher mua sắm 100.000 đ", voucherValue: 100000 },
        active: true, isDemo: true
      }],
      ["utility_catalog/INSURANCE_PLAN_TEST", {
        category: "INSURANCE", serviceId: "INSURANCE_DEMO", providerCode: "TDT_INSURANCE",
        providerName: "TDT Insurance", title: "An tâm cá nhân 12 tháng",
        description: "Gói bảo hiểm tai nạn cá nhân mô phỏng", priceVnd: 350000,
        displayOrder: 1, details: { planName: "An tâm cá nhân 12 tháng", coverageType: "PERSONAL_ACCIDENT" },
        active: true, isDemo: true
      }],
      ["branches/branch-01", { active: true, branchName: "Demo Branch" }],
      ["banks/TDT", { active: true }],
      ["config/demo", { active: true }],
      ["config/limits", { highValueThreshold: 10000000, isDemo: true }],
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
      ["account_lookup/012345678901", { isDemo: true, ownerUid: "alice" }],
      ["account_lookup/100000000002", {
        accountNumber: "100000000002", accountId: "bob-checking",
        ownerUid: "bob", ownerNameMasked: "B*** C***", status: "ACTIVE", isDemo: true
      }]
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

describe("Officer customer provisioning batch", () => {
  function customerProvisionBatch(db, options = {}) {
    const uid = options.uid || "new-customer";
    const number = options.number || "123456789012";
    const email = options.email || "newcustomer@tdtbank.demo";
    const phone = options.phone || "0900000099";
    const isDemo = options.isDemo !== false;
    const accountId = "acc_" + number;
    const batch = writeBatch(db);

    batch.set(doc(db, "users/" + uid), {
      fullName: "New Demo Customer",
      email,
      phone,
      address: "99 New Customer Street",
      accountNumber: number,
      role: "CUSTOMER",
      status: "ACTIVE",
      kycStatus: "NONE",
      createdBy: "officer",
      isDemo,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    batch.set(doc(db, "accounts/" + accountId), {
      ownerUid: uid,
      number,
      type: "CHECKING",
      status: "ACTIVE",
      isDemo,
      balance: 0,
      availableBalance: 0,
      holdAmount: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    if (isDemo) {
      batch.set(doc(db, "login_lookup/phone_" + phone), {
        uid,
        email,
        role: "CUSTOMER",
        status: "ACTIVE",
        identifierType: "PHONE",
        normalizedValue: phone,
        isDemo: true
      });
      batch.set(doc(db, "login_lookup/acc_" + number), {
        uid,
        email,
        role: "CUSTOMER",
        status: "ACTIVE",
        identifierType: "ACCOUNT",
        normalizedValue: number,
        isDemo: true
      });
      batch.set(doc(db, "account_lookup/" + number), {
        accountNumber: number,
        accountId,
        ownerUid: uid,
        ownerNameMasked: "N*** D***",
        status: "ACTIVE",
        isDemo: true
      });
    }

    const auditId = "audit-create-" + uid;
    batch.set(doc(db, "audit_logs/" + auditId), {
      logId: auditId,
      actorUid: "officer",
      actorRole: "OFFICER",
      action: "CREATE_CUSTOMER",
      targetType: "USER",
      targetId: uid,
      detail: "Officer created customer and default checking account.",
      before: {},
      after: {
        fullName: "New Demo Customer",
        email,
        phone,
        accountNumber: number,
        status: "ACTIVE"
      },
      createdAt: serverTimestamp()
    });

    return { batch, uid, number, accountId };
  }

  it("allows the full demo customer + Checking + login lookup + audit batch", async () => {
    const db = officerDb();
    const { batch, uid, number, accountId } = customerProvisionBatch(db);

    await assertSucceeds(batch.commit());

    const customer = await assertSucceeds(getDoc(doc(db, "users/" + uid)));
    const account = await assertSucceeds(getDoc(doc(db, "accounts/" + accountId)));
    const phoneLookup = await assertSucceeds(
      getDoc(doc(db, "login_lookup/phone_0900000099"))
    );
    const accountLookup = await assertSucceeds(
      getDoc(doc(db, "login_lookup/acc_" + number))
    );
    const recipientLookup = await assertSucceeds(
      getDoc(doc(db, "account_lookup/" + number))
    );

    assert.equal(customer.get("isDemo"), true);
    assert.equal(account.get("isDemo"), true);
    assert.equal(phoneLookup.get("uid"), uid);
    assert.equal(accountLookup.get("uid"), uid);
    assert.equal(recipientLookup.get("accountId"), accountId);
  });

  it("allows email-only non-demo provisioning without demo login aliases", async () => {
    const db = officerDb();
    const { batch, uid, accountId } = customerProvisionBatch(db, {
      uid: "email-only-customer",
      number: "123456789013",
      email: "customer@example.com",
      phone: "0900000098",
      isDemo: false
    });

    await assertSucceeds(batch.commit());

    const customer = await assertSucceeds(getDoc(doc(db, "users/" + uid)));
    const account = await assertSucceeds(getDoc(doc(db, "accounts/" + accountId)));
    assert.equal(customer.get("isDemo"), false);
    assert.equal(account.get("isDemo"), false);
    await assertFails(getDoc(doc(db, "login_lookup/phone_0900000098")));
  });
});

describe("T26 demo internal transfer", () => {
  it("allows one atomic paired debit, credit and immutable ledger write", async () => {
    const db = customerDb("alice");
    const transferId = "t26_demo_transfer_0001";
    const outId = transferId + "_OUT";
    const inId = transferId + "_IN";
    const amount = 100000;
    const batch = writeBatch(db);

    batch.update(doc(db, "accounts/alice-checking"), {
      balance: 900000,
      availableBalance: 800000,
      lastTransactionId: outId,
      updatedAt: serverTimestamp()
    });
    batch.update(doc(db, "accounts/bob-checking"), {
      balance: increment(amount),
      availableBalance: increment(amount),
      lastTransactionId: inId,
      updatedAt: serverTimestamp()
    });

    batch.set(doc(db, "transactions/" + outId), {
      txId: outId,
      transferId,
      pairedTxId: inId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "alice-checking",
      accountNumber: "100000000001",
      counterpartyUid: "bob",
      counterpartyAccountId: "bob-checking",
      counterpartyAccountNumber: "100000000002",
      counterpartyNameMasked: "B*** C***",
      idempotencyKey: transferId,
      type: "TRANSFER_OUT",
      credit: false,
      amount,
      fee: 0,
      balanceBefore: 1000000,
      balanceAfter: 900000,
      availableBalanceBefore: 900000,
      availableBalanceAfter: 800000,
      description: "Demo transfer",
      status: "SUCCESS",
      otpVerified: true,
      faceVerified: false,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });

    batch.set(doc(db, "transactions/" + inId), {
      txId: inId,
      transferId,
      pairedTxId: outId,
      ownerUid: "bob",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "bob-checking",
      accountNumber: "100000000002",
      counterpartyUid: "alice",
      counterpartyAccountId: "alice-checking",
      counterpartyAccountNumber: "100000000001",
      idempotencyKey: transferId,
      type: "TRANSFER_IN",
      credit: true,
      amount,
      fee: 0,
      description: "Demo transfer",
      status: "SUCCESS",
      otpVerified: true,
      faceVerified: false,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });

    await assertSucceeds(batch.commit());

    const source = await assertSucceeds(getDoc(doc(db, "accounts/alice-checking")));
    const bobDb = customerDb("bob");
    const destination = await assertSucceeds(getDoc(doc(bobDb, "accounts/bob-checking")));
    assert.equal(source.get("balance"), 900000);
    assert.equal(source.get("availableBalance"), 800000);
    assert.equal(destination.get("balance"), 2100000);
    assert.equal(destination.get("availableBalance"), 2100000);
  });

  it("denies a transfer if the sender omits the paired recipient ledger and credit", async () => {
    const db = customerDb("alice");
    const transferId = "t26_demo_transfer_0002";
    const outId = transferId + "_OUT";
    const batch = writeBatch(db);

    batch.update(doc(db, "accounts/alice-checking"), {
      balance: 900000,
      availableBalance: 800000,
      lastTransactionId: outId,
      updatedAt: serverTimestamp()
    });
    batch.set(doc(db, "transactions/" + outId), {
      txId: outId,
      transferId,
      pairedTxId: transferId + "_IN",
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "alice-checking",
      accountNumber: "100000000001",
      counterpartyUid: "bob",
      counterpartyAccountId: "bob-checking",
      counterpartyAccountNumber: "100000000002",
      idempotencyKey: transferId,
      type: "TRANSFER_OUT",
      credit: false,
      amount: 100000,
      fee: 0,
      balanceBefore: 1000000,
      balanceAfter: 900000,
      availableBalanceBefore: 900000,
      availableBalanceAfter: 800000,
      description: "Incomplete transfer",
      status: "SUCCESS",
      otpVerified: true,
      faceVerified: false,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });

    await assertFails(batch.commit());
  });

  it("allows safe recipient lookup but does not expose another customer's account balance", async () => {
    const db = customerDb("alice");
    const lookup = await assertSucceeds(getDoc(doc(db, "account_lookup/100000000002")));
    assert.equal(lookup.get("ownerNameMasked"), "B*** C***");
    assert.equal(lookup.get("accountId"), "bob-checking");
    await assertFails(getDoc(doc(db, "accounts/bob-checking")));
  });
});

describe("T31 demo interbank transfer", () => {
  it("allows an atomic sender debit including fee and creates one immutable ledger row", async () => {
    const db = customerDb("alice");
    const transactionId = "IBK_demo_transfer_0001";
    const amount = 100000;
    const fee = 7000;
    const totalDebit = amount + fee;
    const batch = writeBatch(db);

    batch.update(doc(db, "accounts/alice-checking"), {
      balance: 1000000 - totalDebit,
      availableBalance: 900000 - totalDebit,
      lastTransactionId: transactionId,
      updatedAt: serverTimestamp()
    });
    batch.set(doc(db, "transactions/" + transactionId), {
      txId: transactionId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "alice-checking",
      accountNumber: "100000000001",
      idempotencyKey: transactionId,
      type: "INTERBANK_TRANSFER",
      credit: false,
      toBankCode: "TCB",
      toBankName: "Techcombank",
      toAccountNumber: "1900123456789",
      amount,
      fee,
      balanceBefore: 1000000,
      balanceAfter: 1000000 - totalDebit,
      availableBalanceBefore: 900000,
      availableBalanceAfter: 900000 - totalDebit,
      description: "T31 demo payment",
      status: "SUCCESS",
      otpVerified: true,
      faceVerified: false,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });

    await assertSucceeds(batch.commit());

    const source = await assertSucceeds(getDoc(doc(db, "accounts/alice-checking")));
    const ledger = await assertSucceeds(getDoc(doc(db, "transactions/" + transactionId)));
    assert.equal(source.get("balance"), 893000);
    assert.equal(source.get("availableBalance"), 793000);
    assert.equal(source.get("lastTransactionId"), transactionId);
    assert.equal(ledger.get("type"), "INTERBANK_TRANSFER");
    assert.equal(ledger.get("amount"), amount);
    assert.equal(ledger.get("fee"), fee);
    assert.equal(ledger.get("toAccountNumber"), "1900123456789");
    assert.equal(ledger.get("status"), "SUCCESS");
  });

  it("denies an interbank debit when the available balance cannot cover amount plus fee", async () => {
    const db = customerDb("alice");
    const transactionId = "IBK_demo_transfer_0002";
    const amount = 950000;
    const fee = 7000;
    const totalDebit = amount + fee;
    const batch = writeBatch(db);

    batch.update(doc(db, "accounts/alice-checking"), {
      balance: 1000000 - totalDebit,
      availableBalance: 900000 - totalDebit,
      lastTransactionId: transactionId,
      updatedAt: serverTimestamp()
    });
    batch.set(doc(db, "transactions/" + transactionId), {
      txId: transactionId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "alice-checking",
      accountNumber: "100000000001",
      idempotencyKey: transactionId,
      type: "INTERBANK_TRANSFER",
      credit: false,
      toBankCode: "TCB",
      toBankName: "Techcombank",
      toAccountNumber: "1900123456789",
      amount,
      fee,
      balanceBefore: 1000000,
      balanceAfter: 1000000 - totalDebit,
      availableBalanceBefore: 900000,
      availableBalanceAfter: 900000 - totalDebit,
      description: "Insufficient funds",
      status: "SUCCESS",
      otpVerified: true,
      faceVerified: false,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });

    let failure = null;
    try {
      await batch.commit();
    } catch (error) {
      failure = error;
    }
    assert.ok(failure, "Expected insufficient-balance transfer to be rejected.");
    assert.doesNotMatch(
      String(failure.message || failure),
      /maximum of 1000 expressions to evaluate/i,
      "The transfer must be denied by its business rules, not by Rules evaluator complexity."
    );

    const unchangedSource = await assertSucceeds(getDoc(doc(db, "accounts/alice-checking")));
    let absentLedgerExists = true;
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const ledger = await getDoc(doc(context.firestore(), "transactions/" + transactionId));
      absentLedgerExists = ledger.exists();
    });
    assert.equal(unchangedSource.get("balance"), 1000000);
    assert.equal(unchangedSource.get("availableBalance"), 900000);
    assert.equal(absentLedgerExists, false);
  });

  it("denies a ledger row when the source balance is not changed in the same write", async () => {
    const db = customerDb("alice");
    const transactionId = "IBK_demo_transfer_0003";

    await assertFails(setDoc(doc(db, "transactions/" + transactionId), {
      txId: transactionId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "alice-checking",
      accountNumber: "100000000001",
      idempotencyKey: transactionId,
      type: "INTERBANK_TRANSFER",
      credit: false,
      toBankCode: "TCB",
      toBankName: "Techcombank",
      toAccountNumber: "1900123456789",
      amount: 100000,
      fee: 7000,
      balanceBefore: 1000000,
      balanceAfter: 893000,
      availableBalanceBefore: 900000,
      availableBalanceAfter: 793000,
      description: "Orphan ledger row",
      status: "SUCCESS",
      otpVerified: true,
      faceVerified: false,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    }));
  });

  it("requires face verification when interbank amount plus fee reaches the configured threshold", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await updateDoc(doc(context.firestore(), "accounts/alice-checking"), {
        balance: 20000000,
        availableBalance: 19900000
      });
    });

    const db = customerDb("alice");
    const transactionId = "IBK_demo_transfer_high_value";
    const amount = 9500000;
    const fee = 500000;
    const totalDebit = amount + fee;
    const batch = writeBatch(db);
    batch.update(doc(db, "accounts/alice-checking"), {
      balance: 20000000 - totalDebit,
      availableBalance: 19900000 - totalDebit,
      lastTransactionId: transactionId,
      updatedAt: serverTimestamp()
    });
    batch.set(doc(db, "transactions/" + transactionId), {
      txId: transactionId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "alice-checking",
      accountNumber: "100000000001",
      idempotencyKey: transactionId,
      type: "INTERBANK_TRANSFER",
      credit: false,
      toBankCode: "TCB",
      toBankName: "Techcombank",
      toAccountNumber: "1900123456789",
      amount,
      fee,
      balanceBefore: 20000000,
      balanceAfter: 20000000 - totalDebit,
      availableBalanceBefore: 19900000,
      availableBalanceAfter: 19900000 - totalDebit,
      description: "High-value interbank transfer",
      status: "SUCCESS",
      otpVerified: false,
      faceVerified: true,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });

    await assertSucceeds(batch.commit());
  });

  it("denies a high-value interbank transfer when the enrollment is not approved, even if the client flag is true", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const db = context.firestore();
      await updateDoc(doc(db, "accounts/alice-checking"), {
        balance: 20000000,
        availableBalance: 19900000
      });
      await updateDoc(doc(db, "biometric_faces/alice"), {
        kycStatus: "PENDING_REVIEW"
      });
    });

    const db = customerDb("alice");
    const transactionId = "IBK_demo_transfer_pending_face";
    const amount = 9500000;
    const fee = 500000;
    const totalDebit = amount + fee;
    const batch = writeBatch(db);
    batch.update(doc(db, "accounts/alice-checking"), {
      balance: 20000000 - totalDebit,
      availableBalance: 19900000 - totalDebit,
      lastTransactionId: transactionId,
      updatedAt: serverTimestamp()
    });
    batch.set(doc(db, "transactions/" + transactionId), {
      txId: transactionId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "alice-checking",
      accountNumber: "100000000001",
      idempotencyKey: transactionId,
      type: "INTERBANK_TRANSFER",
      credit: false,
      toBankCode: "TCB",
      toBankName: "Techcombank",
      toAccountNumber: "1900123456789",
      amount,
      fee,
      balanceBefore: 20000000,
      balanceAfter: 20000000 - totalDebit,
      availableBalanceBefore: 19900000,
      availableBalanceAfter: 19900000 - totalDebit,
      description: "High-value interbank transfer without approved KYC",
      status: "SUCCESS",
      otpVerified: false,
      faceVerified: true,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });

    await assertFails(batch.commit());
  });
});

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
    await assertFails(updateDoc(doc(db, "orders/order-alice"), {
      status: "PAID", transactionId: "not-paired", paidAt: serverTimestamp()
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


describe("T28 Officer saving-rate change and audit pairing", () => {
  function rateUpdateBatch(db, options = {}) {
    const logId = options.logId || "t28-rate-audit-0001";
    const newBps = options.newBps ?? 625;
    const beforeBps = options.beforeBps ?? 580;
    const batch = writeBatch(db);

    batch.update(doc(db, "rates/rate-12"), {
      annualRateBps: newBps,
      effectiveFrom: serverTimestamp(),
      updatedAt: serverTimestamp(),
      updatedBy: "officer",
      lastAuditLogId: logId
    });
    batch.set(doc(db, "audit_logs/" + logId), {
      logId,
      actorUid: "officer",
      actorRole: "OFFICER",
      action: "UPDATE_SAVING_RATE",
      targetType: "RATE",
      targetId: "rate-12",
      detail: "Điều chỉnh theo chính sách demo",
      before: { annualRateBps: beforeBps },
      after: { annualRateBps: newBps },
      createdAt: serverTimestamp(),
      isDemo: true
    });
    return batch;
  }

  it("allows an active Officer to atomically change a demo saving rate and append its immutable audit log", async () => {
    const db = officerDb();
    const logId = "t28-rate-audit-valid";
    await assertSucceeds(rateUpdateBatch(db, { logId, newBps: 625 }).commit());

    const rate = await assertSucceeds(getDoc(doc(db, "rates/rate-12")));
    const audit = await assertSucceeds(getDoc(doc(db, "audit_logs/" + logId)));
    assert.equal(rate.get("annualRateBps"), 625);
    assert.equal(rate.get("lastAuditLogId"), logId);
    assert.equal(rate.get("updatedBy"), "officer");
    assert.equal(audit.get("action"), "UPDATE_SAVING_RATE");
    assert.equal(audit.get("targetId"), "rate-12");
    assert.equal(audit.get("before.annualRateBps"), 580);
    assert.equal(audit.get("after.annualRateBps"), 625);
  });

  it("denies Customer changes to rates and audit logs", async () => {
    const db = customerDb();
    await assertFails(updateDoc(doc(db, "rates/rate-12"), {
      annualRateBps: 700
    }));
    await assertFails(setDoc(doc(db, "audit_logs/customer-forged-rate-audit"), {
      logId: "customer-forged-rate-audit",
      actorUid: "alice",
      actorRole: "OFFICER",
      action: "UPDATE_SAVING_RATE",
      targetType: "RATE",
      targetId: "rate-12",
      detail: "Forged customer audit",
      before: { annualRateBps: 580 },
      after: { annualRateBps: 700 },
      createdAt: serverTimestamp(),
      isDemo: true
    }));
  });

  it("denies an Officer rate update without the matching audit record", async () => {
    const db = officerDb();
    await assertFails(updateDoc(doc(db, "rates/rate-12"), {
      annualRateBps: 625,
      effectiveFrom: serverTimestamp(),
      updatedAt: serverTimestamp(),
      updatedBy: "officer",
      lastAuditLogId: "missing-audit-record"
    }));
  });

  it("denies an audit record that is not paired with a rate update", async () => {
    const db = officerDb();
    await assertFails(setDoc(doc(db, "audit_logs/orphan-rate-audit"), {
      logId: "orphan-rate-audit",
      actorUid: "officer",
      actorRole: "OFFICER",
      action: "UPDATE_SAVING_RATE",
      targetType: "RATE",
      targetId: "rate-12",
      detail: "Orphan rate audit",
      before: { annualRateBps: 580 },
      after: { annualRateBps: 625 },
      createdAt: serverTimestamp(),
      isDemo: true
    }));
  });

  it("denies a mismatched before-value in the audit record", async () => {
    const db = officerDb();
    await assertFails(rateUpdateBatch(db, {
      logId: "t28-rate-audit-mismatch",
      newBps: 625,
      beforeBps: 500
    }).commit());
  });

  it("denies a rate above the demo guardrail even when a matching audit is supplied", async () => {
    const db = officerDb();
    await assertFails(rateUpdateBatch(db, {
      logId: "t28-rate-audit-too-high",
      newBps: 3001
    }).commit());
  });
});



describe("T38 demo utility bill payment", () => {
  function billPaymentBatch(db, txId, amount = 200000, orderId = "t38-electric-alice", balanceBefore = 1000000, availableBefore = 900000, otpVerified = true) {
    const batch = writeBatch(db);
    const accountId = "alice-checking";
    const balanceAfter = balanceBefore - amount;
    const availableAfter = availableBefore - amount;

    batch.update(doc(db, "accounts/" + accountId), {
      balance: balanceAfter,
      availableBalance: availableAfter,
      lastTransactionId: txId,
      updatedAt: serverTimestamp()
    });
    batch.update(doc(db, "orders/" + orderId), {
      status: "PAID",
      transactionId: txId,
      paidAt: serverTimestamp()
    });
    batch.set(doc(db, "transactions/" + txId), {
      txId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId,
      accountNumber: "100000000001",
      idempotencyKey: txId,
      type: "BILL",
      credit: false,
      amount,
      fee: 0,
      balanceBefore,
      balanceAfter,
      availableBalanceBefore: availableBefore,
      availableBalanceAfter: availableAfter,
      description: "Thanh toán hóa đơn điện demo",
      status: "SUCCESS",
      otpVerified,
      faceVerified: false,
      channel: "TDT_DEMO",
      orderId,
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });
    return batch;
  }

  it("T38 allows one atomic demo bill payment with account debit and immutable BILL ledger", async () => {
    const db = customerDb("alice");
    await assertSucceeds(billPaymentBatch(db, "t38-bill-tx-001").commit());
  });

  it("T38 allows an atomic water bill payment for the seeded SAWACO demo service", async () => {
    const db = customerDb("alice");
    await assertSucceeds(billPaymentBatch(
      db, "t38-water-tx-001", 140000, "t38-water-alice"
    ).commit());
  });

  it("T38 allows an atomic Internet bill payment for the seeded TDT Net demo service", async () => {
    const db = customerDb("alice");
    await assertSucceeds(billPaymentBatch(
      db, "t38-internet-tx-001", 220000, "t38-internet-alice"
    ).commit());
  });

  it("T38 allows an atomic tuition bill payment for the demo university", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await updateDoc(doc(context.firestore(), "accounts/alice-checking"), {
        balance: 5000000,
        availableBalance: 4900000
      });
    });
    const db = customerDb("alice");
    await assertSucceeds(billPaymentBatch(
      db, "t38-tuition-tx-001", 2500000, "t38-tuition-alice", 5000000, 4900000
    ).commit());
  });

  it("T38 allows an atomic television bill payment for the demo subscriber", async () => {
    const db = customerDb("alice");
    await assertSucceeds(billPaymentBatch(
      db, "t38-tv-tx-001", 180000, "t38-tv-alice"
    ).commit());
  });

  it("T38 denies bill payment when the demo OTP has not been verified", async () => {
    const db = customerDb("alice");
    await assertFails(billPaymentBatch(
      db, "t38-bill-tx-no-otp", 200000, "t38-electric-alice", 1000000, 900000, false
    ).commit());
  });

  it("T38 denies bill payment when the billed amount does not match the order total", async () => {
    const db = customerDb("alice");
    await assertFails(billPaymentBatch(db, "t38-bill-tx-wrong-amount", 150000).commit());
  });

  it("T38 denies paying another customer's bill", async () => {
    const db = customerDb("alice");
    await assertFails(billPaymentBatch(db, "t38-bill-tx-other-owner", 200000, "t38-electric-bob").commit());
  });

  it("T38 denies a second payment after the bill has already been marked PAID", async () => {
    const db = customerDb("alice");
    await assertSucceeds(billPaymentBatch(db, "t38-bill-tx-first").commit());
    await assertFails(billPaymentBatch(db, "t38-bill-tx-second", 200000, "t38-electric-alice", 800000, 700000).commit());
  });
});

describe("T39 utility service purchases", () => {
  const catalogCases = [
    {
      category: "TOPUP", serviceId: "MOBILE_VIETTEL", providerCode: "VIETTEL",
      itemId: "TOPUP_VIETTEL_100000", title: "Nạp Viettel 100.000 đ",
      providerName: "Viettel", unitPrice: 100000, quantity: 1,
      details: { phoneNumber: "0900000001" }
    },
    {
      category: "FLIGHT", serviceId: "FLIGHT_VNA", providerCode: "VNA",
      itemId: "FLIGHT_VNA_TEST", title: "TP. Hồ Chí Minh → Hà Nội",
      providerName: "Vietnam Airlines", unitPrice: 250000, quantity: 2,
      details: {
        originCity: "TP. Hồ Chí Minh", destinationCity: "Hà Nội",
        travelDate: "2027-01-15", passengerCount: 2,
        flightCode: "VN210", departureTime: "06:30", arrivalTime: "08:40",
        fareClass: "ECONOMY", farePriceVnd: 250000, seats: ["A1", "A2"]
      }
    },
    {
      category: "HOTEL", serviceId: "HOTEL_DEMO", providerCode: "TDT_STAY",
      itemId: "HOTEL_TDT_TEST", title: "TDT Central Hotel",
      providerName: "TDT Stay", unitPrice: 150000, quantity: 2,
      details: {
        hotelName: "TDT Central Hotel", city: "TP. Hồ Chí Minh",
        roomType: "DELUXE",
        checkInDate: "2027-01-15", checkOutDate: "2027-01-17",
        nightCount: 2, guestCount: 2
      }
    },
    {
      category: "MOVIE", serviceId: "MOVIE_CGV", providerCode: "CGV",
      itemId: "MOVIE_CGV_TEST", title: "Hành Tinh Xanh",
      providerName: "CGV Cinemas", unitPrice: 100000, quantity: 2,
      details: {
        movieTitle: "Hành Tinh Xanh", cinemaName: "CGV Vincom",
        showDate: "2027-01-15", showTime: "19:30", seats: ["A2", "A3"]
      }
    },
    {
      category: "SHOP", serviceId: "SHOP_DEMO", providerCode: "TDT_MART",
      itemId: "SHOP_MART_TEST", title: "Nồi cơm điện",
      providerName: "TDT Mart", unitPrice: 100000, quantity: 1,
      details: {
        deliveryAddress: "25 Nguyễn Huệ, Quận 1, TP. Hồ Chí Minh",
        cartItems: [{
          itemId: "SHOP_MART_TEST", title: "Nồi cơm điện",
          serviceId: "SHOP_DEMO", providerCode: "TDT_MART",
          providerName: "TDT Mart", quantity: 2, unitPrice: 100000, lineTotal: 200000
        }]
      }
    },
    {
      category: "GIFT", serviceId: "GIFT_DEMO", providerCode: "TDT_GIFT",
      itemId: "GIFT_VOUCHER_TEST", title: "Voucher mua sắm 100.000 đ",
      providerName: "TDT Gift", unitPrice: 100000, quantity: 1,
      details: {
        recipientName: "Alice Recipient", recipientPhone: "0900000001",
        voucherName: "Voucher mua sắm 100.000 đ", voucherValue: 100000
      }
    },
    {
      category: "INSURANCE", serviceId: "INSURANCE_DEMO", providerCode: "TDT_INSURANCE",
      itemId: "INSURANCE_PLAN_TEST", title: "An tâm cá nhân 12 tháng",
      providerName: "TDT Insurance", unitPrice: 350000, quantity: 1,
      details: {
        insuredName: "Alice Customer", coverageStartDate: "2027-01-01",
        planName: "An tâm cá nhân 12 tháng", coverageType: "PERSONAL_ACCIDENT"
      }
    }
  ];

  function utilityPurchaseBatch(db, item, txId, orderId, override = {}) {
    const batch = writeBatch(db);
    const details = override.details ?? item.details;
    const amount = item.category === "SHOP"
      ? details.cartItems.reduce((sum, line) => sum + line.lineTotal, 0)
      : item.unitPrice * item.quantity;
    const balanceBefore = override.balanceBefore ?? 1000000;
    const availableBefore = override.availableBefore ?? 900000;
    const balanceAfter = balanceBefore - amount;
    const availableAfter = availableBefore - amount;
    const unitPrice = override.unitPrice ?? item.unitPrice;
    const total = override.total ?? amount;

    batch.update(doc(db, "accounts/alice-checking"), {
      balance: balanceAfter,
      availableBalance: availableAfter,
      lastTransactionId: txId,
      updatedAt: serverTimestamp()
    });
    batch.set(doc(db, "orders/" + orderId), {
      ownerUid: "alice",
      serviceId: item.serviceId,
      providerCode: item.providerCode,
      type: item.category,
      itemId: item.itemId,
      itemTitle: item.title,
      providerName: item.providerName,
      quantity: item.quantity,
      unitPrice,
      total,
      status: "PAID",
      transactionId: txId,
      details,
      createdAt: serverTimestamp(),
      paidAt: serverTimestamp(),
      isDemo: true
    });
    batch.set(doc(db, "transactions/" + txId), {
      txId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "alice-checking",
      accountNumber: "100000000001",
      idempotencyKey: txId,
      type: item.category,
      utilityCategory: item.category,
      credit: false,
      amount,
      fee: 0,
      balanceBefore,
      balanceAfter,
      availableBalanceBefore: availableBefore,
      availableBalanceAfter: availableAfter,
      description: "Thanh toán " + item.title,
      status: "SUCCESS",
      otpVerified: override.otpVerified ?? ["TOPUP", "FLIGHT", "HOTEL", "MOVIE", "SHOP", "GIFT", "INSURANCE"].includes(item.category),
      faceVerified: false,
      channel: "TDT_DEMO",
      orderId,
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });
    return batch;
  }

  for (const item of catalogCases) {
    it("T39 allows an atomic " + item.category + " purchase, Checking debit and immutable ledger", async () => {
      const db = customerDb("alice");
      const txId = "t39-" + item.category.toLowerCase() + "-tx";
      const orderId = "t39-" + item.category.toLowerCase() + "-order";
      await assertSucceeds(utilityPurchaseBatch(db, item, txId, orderId).commit());

      const account = await assertSucceeds(getDoc(doc(db, "accounts/alice-checking")));
      const order = await assertSucceeds(getDoc(doc(db, "orders/" + orderId)));
      const ledger = await assertSucceeds(getDoc(doc(db, "transactions/" + txId)));
      const amount = item.category === "SHOP"
        ? item.details.cartItems.reduce((sum, line) => sum + line.lineTotal, 0)
        : item.unitPrice * item.quantity;
      assert.equal(account.get("balance"), 1000000 - amount);
      assert.equal(account.get("availableBalance"), 900000 - amount);
      assert.equal(order.get("status"), "PAID");
      assert.equal(order.get("transactionId"), txId);
      assert.equal(ledger.get("type"), item.category);
      assert.equal(ledger.get("amount"), amount);
      assert.equal(ledger.get("credit"), false);
    });
  }

  it("T39 denies TOPUP, FLIGHT, HOTEL, MOVIE and SHOP purchases when OTP is missing", async () => {
    const db = customerDb("alice");
    for (const category of ["TOPUP", "FLIGHT", "HOTEL", "MOVIE", "SHOP"]) {
      const item = catalogCases.find(candidate => candidate.category === category);
      await assertFails(utilityPurchaseBatch(
        db, item, "t39-" + category.toLowerCase() + "-no-otp-tx",
        "t39-" + category.toLowerCase() + "-no-otp-order",
        { otpVerified: false }
      ).commit());
    }

    const account = await assertSucceeds(getDoc(doc(db, "accounts/alice-checking")));
    assert.equal(account.get("balance"), 1000000);
    assert.equal(account.get("availableBalance"), 900000);
  });

  it("T39 denies flight selections outside the seeded schedule, fare or available seats", async () => {
    const db = customerDb("alice");
    const item = catalogCases.find(candidate => candidate.category === "FLIGHT");

    await assertFails(utilityPurchaseBatch(
      db, item, "t39-flight-date-tx", "t39-flight-date-order",
      { details: { ...item.details, travelDate: "2027-01-16" } }
    ).commit());

    await assertFails(utilityPurchaseBatch(
      db, item, "t39-flight-time-tx", "t39-flight-time-order",
      { details: { ...item.details, departureTime: "23:50" } }
    ).commit());

    await assertFails(utilityPurchaseBatch(
      db, item, "t39-flight-fare-tx", "t39-flight-fare-order",
      { details: { ...item.details, fareClass: "BUSINESS", farePriceVnd: 250000 } }
    ).commit());

    await assertFails(utilityPurchaseBatch(
      db, item, "t39-flight-seat-tx", "t39-flight-seat-order",
      { details: { ...item.details, seats: ["A1", "Z99"] } }
    ).commit());

    const account = await assertSucceeds(getDoc(doc(db, "accounts/alice-checking")));
    assert.equal(account.get("balance"), 1000000);
    assert.equal(account.get("availableBalance"), 900000);
  });

  it("T39 denies movie bookings with an unavailable seat or unlisted showtime", async () => {
    const db = customerDb("alice");
    const item = catalogCases.find(candidate => candidate.category === "MOVIE");

    await assertFails(utilityPurchaseBatch(
      db, item, "t39-movie-seat-tx", "t39-movie-seat-order",
      { details: { ...item.details, seats: ["A2", "Z99"] } }
    ).commit());

    await assertFails(utilityPurchaseBatch(
      db, item, "t39-movie-time-tx", "t39-movie-time-order",
      { details: { ...item.details, showTime: "23:50" } }
    ).commit());

    await assertFails(utilityPurchaseBatch(
      db, item, "t39-movie-duplicate-seat-tx", "t39-movie-duplicate-seat-order",
      { details: { ...item.details, seats: ["A2", "A2"] } }
    ).commit());

    const account = await assertSucceeds(getDoc(doc(db, "accounts/alice-checking")));
    assert.equal(account.get("balance"), 1000000);
    assert.equal(account.get("availableBalance"), 900000);
  });

  it("T39 denies an order when the client tampers with the Firestore catalog price", async () => {
    const db = customerDb("alice");
    const item = catalogCases[0];
    await assertFails(utilityPurchaseBatch(
      db, item, "t39-price-tx", "t39-price-order", { unitPrice: 90000 }
    ).commit());
  });

  it("T39 denies a purchase when the Checking available balance is insufficient", async () => {
    const db = customerDb("alice");
    const item = catalogCases[0];
    await assertFails(utilityPurchaseBatch(
      db, item, "t39-insufficient-tx", "t39-insufficient-order",
      { balanceBefore: 1000000, availableBefore: 50000 }
    ).commit());

    const account = await assertSucceeds(getDoc(doc(db, "accounts/alice-checking")));
    assert.equal(account.get("balance"), 1000000);
    assert.equal(account.get("availableBalance"), 900000);
  });

  it("T39 denies flight details that do not match the selected Firestore route", async () => {
    const db = customerDb("alice");
    const item = catalogCases[1];
    await assertFails(utilityPurchaseBatch(
      db, item, "t39-route-tamper-tx", "t39-route-tamper-order",
      { details: {
        ...item.details,
        originCity: "Hà Nội",
        destinationCity: "TP. Hồ Chí Minh"
      } }
    ).commit());
  });

  it("T39 accepts a multi-item SHOP cart with one OTP-gated debit", async () => {
    const db = customerDb("alice");
    const base = catalogCases.find(candidate => candidate.category === "SHOP");
    const item = {
      ...base,
      quantity: 2,
      details: {
        deliveryAddress: "25 Nguyễn Huệ, Quận 1, TP. Hồ Chí Minh",
        cartItems: [
          base.details.cartItems[0],
          {
            itemId: "SHOP_TECH_TEST", title: "Tai nghe không dây",
            serviceId: "SHOP_DEMO", providerCode: "TDT_MART",
            providerName: "TDT Mart", quantity: 1, unitPrice: 200000, lineTotal: 200000
          }
        ]
      }
    };
    const txId = "t39-shop-cart-multi-tx";
    const orderId = "t39-shop-cart-multi-order";
    await assertSucceeds(utilityPurchaseBatch(db, item, txId, orderId).commit());
    const account = await assertSucceeds(getDoc(doc(db, "accounts/alice-checking")));
    const order = await assertSucceeds(getDoc(doc(db, "orders/" + orderId)));
    const ledger = await assertSucceeds(getDoc(doc(db, "transactions/" + txId)));
    assert.equal(account.get("balance"), 600000);
    assert.equal(account.get("availableBalance"), 500000);
    assert.equal(order.get("quantity"), 2);
    assert.equal(order.get("total"), 400000);
    assert.equal(order.get("details.cartItems").length, 2);
    assert.equal(ledger.get("amount"), 400000);
    assert.equal(ledger.get("otpVerified"), true);
  });

  it("T39 denies SHOP carts with duplicate products or tampered line totals", async () => {
    const db = customerDb("alice");
    const item = catalogCases.find(candidate => candidate.category === "SHOP");
    const line = item.details.cartItems[0];
    await assertFails(utilityPurchaseBatch(
      db, item, "t39-shop-duplicate-line-tx", "t39-shop-duplicate-line-order",
      { details: { ...item.details, cartItems: [line, line] } }
    ).commit());
    await assertFails(utilityPurchaseBatch(
      db, item, "t39-shop-price-line-tx", "t39-shop-price-line-order",
      { details: { ...item.details, cartItems: [{ ...line, lineTotal: 1 }] } }
    ).commit());
  });

  it("T39 denies an order without the paired debit and transaction ledger", async () => {
    const db = customerDb("alice");
    const item = catalogCases[0];
    await assertFails(setDoc(doc(db, "orders/t39-unpaired-order"), {
      ownerUid: "alice",
      serviceId: item.serviceId,
      providerCode: item.providerCode,
      type: item.category,
      itemId: item.itemId,
      itemTitle: item.title,
      providerName: item.providerName,
      quantity: item.quantity,
      unitPrice: item.unitPrice,
      total: item.unitPrice * item.quantity,
      status: "PAID",
      transactionId: "missing-ledger",
      details: item.details,
      createdAt: serverTimestamp(),
      paidAt: serverTimestamp(),
      isDemo: true
    }));
  });

  it("T39 denies a utility purchase that debits another customer's Checking account", async () => {
    const db = customerDb("alice");
    const item = catalogCases[0];
    const batch = utilityPurchaseBatch(db, item, "t39-other-account-tx", "t39-other-account-order");
    batch.update(doc(db, "accounts/bob-checking"), {
      balance: 1900000,
      availableBalance: 1900000,
      lastTransactionId: "t39-other-account-tx",
      updatedAt: serverTimestamp()
    });
    await assertFails(batch.commit());
  });
});

describe("T30 high-value transaction face-check gate", () => {
  function cashDepositBatch(db, faceVerified, txId, amount = 12000000, otpVerified = !faceVerified) {
    const batch = writeBatch(db);
    const balanceBefore = 1000000;
    const availableBefore = 900000;
    const accountId = "alice-checking";
    batch.update(doc(db, "accounts/" + accountId), {
      balance: balanceBefore + amount,
      availableBalance: availableBefore + amount,
      lastTransactionId: txId,
      updatedAt: serverTimestamp()
    });
    batch.set(doc(db, "transactions/" + txId), {
      txId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId,
      accountNumber: "100000000001",
      idempotencyKey: txId,
      type: "DEPOSIT",
      credit: true,
      amount,
      fee: 0,
      balanceBefore,
      balanceAfter: balanceBefore + amount,
      availableBalanceBefore: availableBefore,
      availableBalanceAfter: availableBefore + amount,
      description: "Demo high-value deposit",
      status: "SUCCESS",
      otpVerified,
      faceVerified,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });
    return batch;
  }

  async function seedLargeTransferBalances() {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const db = context.firestore();
      await updateDoc(doc(db, "accounts/alice-checking"), {
        balance: 20000000,
        availableBalance: 19900000
      });
      await updateDoc(doc(db, "accounts/bob-checking"), {
        balance: 2000000,
        availableBalance: 2000000
      });
    });
  }

  function highValueTransferBatch(db, faceVerified, transferId, otpVerified = !faceVerified) {
    const amount = 12000000;
    const outId = transferId + "_OUT";
    const inId = transferId + "_IN";
    const batch = writeBatch(db);
    batch.update(doc(db, "accounts/alice-checking"), {
      balance: 8000000,
      availableBalance: 7900000,
      lastTransactionId: outId,
      updatedAt: serverTimestamp()
    });
    batch.update(doc(db, "accounts/bob-checking"), {
      balance: increment(amount),
      availableBalance: increment(amount),
      lastTransactionId: inId,
      updatedAt: serverTimestamp()
    });
    batch.set(doc(db, "transactions/" + outId), {
      txId: outId,
      transferId,
      pairedTxId: inId,
      ownerUid: "alice",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "alice-checking",
      accountNumber: "100000000001",
      counterpartyUid: "bob",
      counterpartyAccountId: "bob-checking",
      counterpartyAccountNumber: "100000000002",
      counterpartyNameMasked: "B*** C***",
      idempotencyKey: transferId,
      type: "TRANSFER_OUT",
      credit: false,
      amount,
      fee: 0,
      balanceBefore: 20000000,
      balanceAfter: 8000000,
      availableBalanceBefore: 19900000,
      availableBalanceAfter: 7900000,
      description: "High-value demo transfer",
      status: "SUCCESS",
      otpVerified,
      faceVerified,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });
    batch.set(doc(db, "transactions/" + inId), {
      txId: inId,
      transferId,
      pairedTxId: outId,
      ownerUid: "bob",
      actorUid: "alice",
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: "bob-checking",
      accountNumber: "100000000002",
      counterpartyUid: "alice",
      counterpartyAccountId: "alice-checking",
      counterpartyAccountNumber: "100000000001",
      idempotencyKey: transferId,
      type: "TRANSFER_IN",
      credit: true,
      amount,
      fee: 0,
      description: "High-value demo transfer",
      status: "SUCCESS",
      otpVerified,
      faceVerified,
      channel: "TDT_DEMO",
      createdAt: serverTimestamp(),
      completedAt: serverTimestamp(),
      isDemo: true
    });
    return batch;
  }

  it("denies a high-value cash transaction without face verification", async () => {
    const db = customerDb("alice");
    await assertFails(cashDepositBatch(db, false, "t30-cash-face-missing").commit());
  });

  it("allows a high-value cash transaction only with the approved enrollment fixture and face-check flag", async () => {
    const db = customerDb("alice");
    await assertSucceeds(cashDepositBatch(db, true, "t30-cash-face-ok").commit());
  });

  it("denies a high-value cash transaction if OTP is incorrectly marked as required after face verification", async () => {
    const db = customerDb("alice");
    await assertFails(cashDepositBatch(db, true, "t30-cash-face-otp-conflict", 12000000, true).commit());
  });

  it("requires face verification and an approved enrollment at the exact configured threshold (inclusive)", async () => {
    const db = customerDb("alice");
    await assertSucceeds(cashDepositBatch(db, true, "t30-cash-face-exact", 10000000).commit());
  });

  it("denies a low-value cash transaction if it is mislabeled as face verified", async () => {
    const db = customerDb("alice");
    await assertFails(cashDepositBatch(db, true, "t30-cash-face-unneeded", 100000).commit());
  });

  it("keeps the low-value cash path available without a face check", async () => {
    const db = customerDb("alice");
    await assertSucceeds(cashDepositBatch(db, false, "t30-cash-low-value-no-face", 100000).commit());
  });

  it("allows a demo cash deposit on a legacy Checking account without the account-level isDemo field", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await setDoc(doc(context.firestore(), "accounts/alice-checking"), {
        accountId: "alice-checking",
        number: "100000000001",
        ownerUid: "alice",
        type: "CHECKING",
        status: "ACTIVE",
        balance: 1000000,
        availableBalance: 900000,
        holdAmount: 100000
      });
    });

    const db = customerDb("alice");
    await assertSucceeds(
      cashDepositBatch(db, false, "t30-cash-legacy-account-no-demo-flag", 100000).commit()
    );
  });

  it("denies a high-value internal transfer without the face-check result on both ledger rows", async () => {
    await seedLargeTransferBalances();
    const db = customerDb("alice");
    await assertFails(highValueTransferBatch(db, false, "t30_face_gate_transfer_0001").commit());
  });

  it("denies a high-value transfer if OTP is incorrectly marked as required after face verification", async () => {
    await seedLargeTransferBalances();
    const db = customerDb("alice");
    await assertFails(highValueTransferBatch(db, true, "t30_face_gate_transfer_otp_conflict", true).commit());
  });

  it("allows a high-value internal transfer only when both paired ledger rows record face verification and the enrollment is approved", async () => {
    await seedLargeTransferBalances();
    const db = customerDb("alice");
    await assertSucceeds(highValueTransferBatch(db, true, "t30_face_gate_transfer_0002").commit());
  });

  it("denies a high-value cash transaction when no face enrollment exists", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await deleteDoc(doc(context.firestore(), "biometric_faces/alice"));
    });
    const db = customerDb("alice");
    await assertFails(cashDepositBatch(db, true, "t30-cash-no-face-profile").commit());
  });

  it("denies a high-value cash transaction while face enrollment is pending review", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await updateDoc(doc(context.firestore(), "biometric_faces/alice"), {
        kycStatus: "PENDING_REVIEW"
      });
    });
    const db = customerDb("alice");
    await assertFails(cashDepositBatch(db, true, "t30-cash-pending-face-profile").commit());
  });

  it("denies a high-value cash transaction when the face enrollment was rejected", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await updateDoc(doc(context.firestore(), "biometric_faces/alice"), {
        kycStatus: "REJECTED"
      });
    });
    const db = customerDb("alice");
    await assertFails(cashDepositBatch(db, true, "t30-cash-rejected-face-profile").commit());
  });
});


describe("T41 face enrollment and Officer review rules", () => {
  function faceProfile(uid, overrides = {}) {
    return {
      userId: uid,
      faceBase64: "/9j/2Q==",
      width: 200,
      height: 200,
      jpegSizeBytes: 300,
      sha256: "a".repeat(64),
      mimeType: "image/jpeg",
      schemaVersion: 1,
      kycStatus: "PENDING_REVIEW",
      consentAccepted: true,
      consentVersion: "FACE_ONLY_V3_2026-12",
      consentAcceptedAt: serverTimestamp(),
      submittedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
      reviewedBy: null,
      reviewedAt: null,
      reviewNote: null,
      ...overrides
    };
  }

  it("allows a Customer to read only their own face profile and denies Customer list access", async () => {
    const customer = customerDb("alice");
    await assertSucceeds(getDoc(doc(customer, "biometric_faces/alice")));
    await assertFails(getDoc(doc(customer, "biometric_faces/bob")));
    await assertFails(getDocs(collection(customer, "biometric_faces")));

    const unauthenticated = testEnv.unauthenticatedContext().firestore();
    await assertFails(getDoc(doc(unauthenticated, "biometric_faces/alice")));
  });

  it("allows an active Officer to list and read pending face profiles", async () => {
    const officer = officerDb();
    await assertSucceeds(getDoc(doc(officer, "biometric_faces/bob")));
    await assertSucceeds(getDocs(collection(officer, "biometric_faces")));
  });

  it("allows only an Officer to approve a pending face profile with an atomic user-status mirror", async () => {
    const customer = customerDb("bob");
    await assertFails(updateDoc(doc(customer, "biometric_faces/bob"), {
      kycStatus: "APPROVED",
      reviewedBy: "bob",
      reviewedAt: serverTimestamp(),
      reviewNote: "",
      updatedAt: serverTimestamp()
    }));

    const officer = officerDb();
    await assertFails(updateDoc(doc(officer, "biometric_faces/bob"), {
      kycStatus: "APPROVED",
      reviewedBy: "officer",
      reviewedAt: serverTimestamp(),
      reviewNote: "",
      updatedAt: serverTimestamp()
    }));

    const tamperBatch = writeBatch(officer);
    tamperBatch.update(doc(officer, "biometric_faces/bob"), {
      kycStatus: "APPROVED",
      reviewedBy: "officer",
      reviewedAt: serverTimestamp(),
      reviewNote: "",
      updatedAt: serverTimestamp(),
      faceBase64: "officer-must-not-change-customer-image"
    });
    tamperBatch.update(doc(officer, "users/bob"), {
      kycStatus: "APPROVED",
      updatedAt: serverTimestamp()
    });
    await assertFails(tamperBatch.commit());

    const reviewBatch = writeBatch(officer);
    reviewBatch.update(doc(officer, "biometric_faces/bob"), {
      kycStatus: "APPROVED",
      reviewedBy: "officer",
      reviewedAt: serverTimestamp(),
      reviewNote: "",
      updatedAt: serverTimestamp()
    });
    reviewBatch.update(doc(officer, "users/bob"), {
      kycStatus: "APPROVED",
      updatedAt: serverTimestamp()
    });
    await assertSucceeds(reviewBatch.commit());
  });

  it("allows a Customer to create their own pending profile only with paired PENDING user status", async () => {
    const customer = customerDb("charlie");
    const profile = faceProfile("charlie");

    await assertFails(updateDoc(doc(customer, "users/charlie"), {
      kycStatus: "PENDING",
      updatedAt: serverTimestamp()
    }));

    const batch = writeBatch(customer);
    batch.set(doc(customer, "biometric_faces/charlie"), profile);
    batch.update(doc(customer, "users/charlie"), {
      kycStatus: "PENDING",
      updatedAt: serverTimestamp()
    });
    await assertSucceeds(batch.commit());

    await assertFails(updateDoc(doc(customer, "biometric_faces/charlie"), {
      faceBase64: "tampered"
    }));
    await assertFails(updateDoc(doc(customer, "biometric_faces/charlie"), {
      kycStatus: "APPROVED",
      reviewedBy: "charlie",
      reviewedAt: serverTimestamp(),
      reviewNote: "",
      updatedAt: serverTimestamp()
    }));
  });

  it("allows a Customer to resubmit only after the previous face profile was rejected", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const db = context.firestore();
      await setDoc(doc(db, "users/charlie"), {
        role: "CUSTOMER",
        status: "ACTIVE",
        fullName: "Charlie Customer",
        email: "charlie@tdtbank.demo",
        phone: "0900000005",
        address: "5 Charlie Street",
        accountNumber: "100000000005",
        kycStatus: "REJECTED"
      });
      await setDoc(doc(db, "biometric_faces/charlie"), faceProfile("charlie", {
        kycStatus: "REJECTED",
        reviewedBy: "officer",
        reviewedAt: new Date("2026-12-01T00:00:00.000Z"),
        reviewNote: "Ảnh lần trước chưa đủ rõ."
      }));
    });

    const customer = customerDb("charlie");
    const batch = writeBatch(customer);
    batch.set(doc(customer, "biometric_faces/charlie"), faceProfile("charlie"));
    batch.update(doc(customer, "users/charlie"), {
      kycStatus: "PENDING",
      updatedAt: serverTimestamp()
    });
    await assertSucceeds(batch.commit());
  });

  it("denies creating a face profile for another Customer or without valid consent metadata", async () => {
    const customer = customerDb("charlie");
    await assertFails(setDoc(doc(customer, "biometric_faces/alice"), faceProfile("alice")));
    await assertFails(setDoc(doc(customer, "biometric_faces/charlie"), faceProfile("charlie", {
      consentAccepted: false
    })));
    await assertFails(setDoc(doc(customer, "biometric_faces/charlie"), faceProfile("charlie", {
      consentVersion: "FACE_ONLY_V2_2026-12"
    })));
  });
});
