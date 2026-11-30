"use strict";

// TDT Bank demo Firebase seeder.
// Dry-run is the default. Use --apply only after checking FIREBASE_PROJECT_ID.
// Admin SDK is for a trusted developer machine only; never bundle service-account keys in the APK.

const fs = require("node:fs");
const path = require("node:path");

function loadEnvFile(filePath) {
  if (!fs.existsSync(filePath)) return;
  for (const raw of fs.readFileSync(filePath, "utf8").split(/\r?\n/)) {
    const line = raw.trim();
    if (!line || line.startsWith("#")) continue;
    const pos = line.indexOf("=");
    if (pos < 1) continue;
    const key = line.slice(0, pos).trim();
    let value = line.slice(pos + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    )
      value = value.slice(1, -1);
    if (process.env[key] === undefined) process.env[key] = value;
  }
}
loadEnvFile(path.join(__dirname, ".env"));

const APPLY = process.argv.includes("--apply");
const PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "ebank-final";
const EMAIL_DOMAIN = process.env.DEMO_EMAIL_DOMAIN || "tdtbank.demo";
const PASSWORD = process.env.DEMO_DEFAULT_PASSWORD || "";
const RESET_PASSWORD =
  String(process.env.RESET_DEMO_PASSWORD || "false").toLowerCase() === "true";

const customers = [
  ["Nguyễn Minh Anh", "0905000001", "ACTIVE", "APPROVED"],
  ["Trần Quốc Bảo", "0905000002", "ACTIVE", "APPROVED"],
  ["Lê Hoàng Phúc", "0905000003", "ACTIVE", "PENDING"],
  ["Phạm Ngọc Hà", "0905000004", "ACTIVE", "APPROVED"],
  ["Võ Thành Đạt", "0905000005", "ACTIVE", "REJECTED"],
  ["Đặng Khánh Linh", "0905000006", "ACTIVE", "APPROVED"],
  ["Bùi Gia Huy", "0905000007", "ACTIVE", "PENDING"],
  ["Đỗ Thảo Vy", "0905000008", "ACTIVE", "APPROVED"],
  ["Hoàng Đức Long", "0905000009", "ACTIVE", "APPROVED"],
  ["Ngô Mỹ Duyên", "0905000010", "ACTIVE", "PENDING"],
  ["Phan Nhật Nam", "0905000011", "ACTIVE", "REJECTED"],
  ["Đinh Hải Yến", "0905000012", "LOCKED", "APPROVED"],
];
const officerSpecs = [
  ["Trần Minh Quân", "0888000001"],
  ["Nguyễn Thu Trang", "0888000002"],
];
const banks = [
  ["VCB", "Vietcombank"],
  ["BIDV", "BIDV"],
  ["CTG", "VietinBank"],
  ["TCB", "Techcombank"],
  ["MBB", "MB Bank"],
  ["ACB", "ACB"],
  ["VPB", "VPBank"],
  ["STB", "Sacombank"],
];
const branches = [
  [
    "branch_01",
    "TDT Bank - Chi nhánh Quận 1",
    "12 Nguyễn Huệ, Quận 1, TP. Hồ Chí Minh (địa điểm mô phỏng)",
    10.7743,
    106.703,
  ],
  [
    "branch_02",
    "TDT Bank - Chi nhánh Quận 3",
    "88 Võ Văn Tần, Quận 3, TP. Hồ Chí Minh (địa điểm mô phỏng)",
    10.7786,
    106.6907,
  ],
  [
    "branch_03",
    "TDT Bank - Chi nhánh Quận 7",
    "19 Nguyễn Hữu Thọ, Quận 7, TP. Hồ Chí Minh (địa điểm mô phỏng)",
    10.7295,
    106.7218,
  ],
  [
    "branch_04",
    "TDT Bank - Chi nhánh Bình Thạnh",
    "45 Điện Biên Phủ, Bình Thạnh, TP. Hồ Chí Minh (địa điểm mô phỏng)",
    10.8012,
    106.7109,
  ],
  [
    "branch_05",
    "TDT Bank - Chi nhánh Tân Bình",
    "210 Hoàng Văn Thụ, Tân Bình, TP. Hồ Chí Minh (địa điểm mô phỏng)",
    10.7993,
    106.6615,
  ],
  [
    "branch_06",
    "TDT Bank - Chi nhánh Thủ Đức",
    "1 Võ Văn Ngân, TP. Thủ Đức, TP. Hồ Chí Minh (địa điểm mô phỏng)",
    10.8509,
    106.7717,
  ],
  [
    "branch_07",
    "TDT Bank - Chi nhánh Gò Vấp",
    "72 Quang Trung, Gò Vấp, TP. Hồ Chí Minh (địa điểm mô phỏng)",
    10.8346,
    106.6633,
  ],
  [
    "branch_08",
    "TDT Bank - Chi nhánh Quận 5",
    "301 An Dương Vương, Quận 5, TP. Hồ Chí Minh (địa điểm mô phỏng)",
    10.7599,
    106.6676,
  ],
];
const rates = [
  ["SAVING_01M", 1, 320],
  ["SAVING_03M", 3, 400],
  ["SAVING_06M", 6, 450],
  ["SAVING_12M", 12, 500],
];
const services = [
  [
    "ELEC_EVNHCMC",
    "BILL",
    "EVNHCMC",
    "Điện lực TP. Hồ Chí Minh",
    "Thanh toán tiền điện",
    null,
    { variableAmount: true },
  ],
  [
    "WATER_SAWACO",
    "BILL",
    "SAWACO",
    "Sawaco",
    "Thanh toán tiền nước",
    null,
    { variableAmount: true },
  ],
  [
    "MOBILE_VIETTEL",
    "TOPUP",
    "VIETTEL",
    "Viettel",
    "Nạp điện thoại Viettel",
    100000,
    { denominations: [50000, 100000, 200000, 500000] },
  ],
  [
    "MOBILE_VINAPHONE",
    "TOPUP",
    "VINAPHONE",
    "VinaPhone",
    "Nạp điện thoại VinaPhone",
    100000,
    { denominations: [50000, 100000, 200000, 500000] },
  ],
  [
    "MOVIE_CGV",
    "MOVIE",
    "CGV",
    "CGV Cinemas",
    "Vé xem phim",
    120000,
    { seatType: "STANDARD" },
  ],
  [
    "MOVIE_GALAXY",
    "MOVIE",
    "GALAXY",
    "Galaxy Cinema",
    "Vé xem phim",
    110000,
    { seatType: "STANDARD" },
  ],
  [
    "FLIGHT_VNA",
    "FLIGHT",
    "VNA",
    "Vietnam Airlines",
    "Vé máy bay nội địa",
    1850000,
    { cabin: "ECONOMY" },
  ],
  [
    "FLIGHT_VJ",
    "FLIGHT",
    "VJ",
    "VietJet Air",
    "Vé máy bay nội địa",
    1250000,
    { cabin: "ECONOMY" },
  ],
  [
    "HOTEL_DEMO",
    "HOTEL",
    "TDT_STAY",
    "TDT Stay",
    "Đặt phòng khách sạn demo",
    950000,
    { roomType: "DELUXE" },
  ],
  [
    "SHOP_DEMO",
    "SHOP",
    "TDT_MART",
    "TDT Mart",
    "Mua sắm trực tuyến demo",
    450000,
    { category: "HOUSEHOLD" },
  ],
  [
    "SHOP_TECH",
    "SHOP",
    "TDT_TECH",
    "TDT Tech",
    "Thiết bị công nghệ demo",
    2500000,
    { category: "ELECTRONICS" },
  ],
  [
    "BILL_INTERNET",
    "BILL",
    "TDT_NET",
    "TDT Net",
    "Thanh toán Internet demo",
    220000,
    { variableAmount: true },
  ],
];
const expected = [
  ["users", 14],
  ["accounts", 28],
  ["transactions", 396],
  ["orders", 72],
  ["kyc", 12],
  ["users/{uid}/chat_messages", 96],
  ["loan_installments", 48],
  ["login_lookup", 42],
  ["account_lookup", 24],
  ["service_catalog", 12],
  ["branches", 8],
  ["banks", 8],
  ["rates", 4],
  ["audit_logs", 16],
  ["config", 1],
];

function pad(value, length) {
  return String(value).padStart(length || 3, "0");
}
function money(value) {
  return Math.round(value / 10000) * 10000;
}
function accountNumber(sequence) {
  return String(970000000000 + sequence);
}
function maskName(name) {
  const parts = name.trim().split(/\s+/);
  return parts.length === 1
    ? parts[0].slice(0, 1) + "***"
    : parts[0] + " " + parts[parts.length - 1].slice(0, 1) + "***";
}
function mainPlan() {
  console.log("\nTDT BANK DEMO SEED | project: " + PROJECT_ID);
  console.log("DRY-RUN: script chưa ghi dữ liệu Firebase.");
  console.table(
    expected.map(function (entry) {
      return { collection: entry[0], documents: entry[1] };
    }),
  );
  console.log(
    "Tổng dự kiến: 781 Firestore documents + 14 Firebase Authentication users.",
  );
  console.log(
    "Kiểm tra Service Account/project, sau đó chạy: node seed.js --apply\n",
  );
}
function dateDaysAgo(days, minutes) {
  return new Date(Date.now() - days * 86400000 + (minutes || 0) * 60000);
}
function monthFrom(date, months) {
  const value = new Date(date.getTime());
  const day = value.getUTCDate();
  value.setUTCDate(1);
  value.setUTCMonth(value.getUTCMonth() + months);
  const last = new Date(
    Date.UTC(value.getUTCFullYear(), value.getUTCMonth() + 1, 0),
  ).getUTCDate();
  value.setUTCDate(Math.min(day, last));
  return value;
}

async function loadAdmin() {
  const admin = require("firebase-admin");
  const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
    ? path.resolve(process.env.GOOGLE_APPLICATION_CREDENTIALS)
    : path.join(__dirname, "serviceAccountKey.json");
  if (!fs.existsSync(keyPath))
    throw new Error("Không tìm thấy Service Account JSON: " + keyPath);
  const key = JSON.parse(fs.readFileSync(keyPath, "utf8"));
  if (key.project_id !== PROJECT_ID) {
    throw new Error(
      "Service Account thuộc project " +
        key.project_id +
        ", không phải " +
        PROJECT_ID,
    );
  }
  admin.initializeApp({
    credential: admin.credential.cert(key),
    projectId: PROJECT_ID,
  });
  return admin;
}

async function ensureUser(admin, spec) {
  let user;
  try {
    user = await admin.auth().getUserByEmail(spec.email);
    const update = {
      displayName: spec.fullName,
      emailVerified: true,
      disabled: false,
    };
    if (RESET_PASSWORD) update.password = PASSWORD;
    user = await admin.auth().updateUser(user.uid, update);
  } catch (error) {
    if (error.code !== "auth/user-not-found") throw error;
    user = await admin.auth().createUser({
      email: spec.email,
      password: PASSWORD,
      displayName: spec.fullName,
      emailVerified: true,
      disabled: false,
    });
  }
  return Object.assign({}, spec, { uid: user.uid });
}

async function runSeed(admin) {
  const db = admin.firestore();
  db.settings({ ignoreUndefinedProperties: true });
  const Timestamp = admin.firestore.Timestamp;
  const stamp = function (date) {
    return Timestamp.fromDate(date);
  };
  const now = new Date();
  const allSpecs = [];
  officerSpecs.forEach(function (item, index) {
    allSpecs.push({
      key: "OFF" + pad(index + 1),
      fullName: item[0],
      phone: item[1],
      email: "officer" + pad(index + 1) + "@" + EMAIL_DOMAIN,
      role: "OFFICER",
      status: "ACTIVE",
      kycStatus: "NONE",
    });
  });
  customers.forEach(function (item, index) {
    allSpecs.push({
      key: "C" + pad(index + 1),
      fullName: item[0],
      phone: item[1],
      status: item[2],
      kycStatus: item[3],
      email: "customer" + pad(index + 1) + "@" + EMAIL_DOMAIN,
      role: "CUSTOMER",
    });
  });

  const profiles = [];
  for (const spec of allSpecs) profiles.push(await ensureUser(admin, spec));
  const officers = profiles.filter(function (profile) {
    return profile.role === "OFFICER";
  });
  const customerProfiles = profiles.filter(function (profile) {
    return profile.role === "CUSTOMER";
  });
  const officerUid = officers[0].uid;

  const writes = [];
  function put(collection, id, data) {
    writes.push({ ref: db.collection(collection).doc(id), data: data });
  }
  const accountMap = new Map();

  // USERS documents and alias resolver. All aliases map to one canonical Auth user.
  profiles.forEach(function (profile) {
    const accountsForUser = [];
    if (profile.role === "CUSTOMER") {
      const customerIndex = Number(profile.key.slice(1));
      const base =
        100 + (customerIndex - 1) * 2 + Math.min(customerIndex - 1, 4);
      accountsForUser.push({
        accountId: profile.key + "_CHECKING",
        number: accountNumber(base + 1),
        type: "CHECKING",
      });
      accountsForUser.push({
        accountId: profile.key + "_SAVING",
        number: accountNumber(base + 2),
        type: "SAVING",
      });
      if (customerIndex <= 4) {
        accountsForUser.push({
          accountId: profile.key + "_MORTGAGE",
          number: accountNumber(base + 3),
          type: "MORTGAGE",
        });
      }
      accountMap.set(profile.key, accountsForUser);
    }
    put("users", profile.uid, {
      uid: profile.uid,
      fullName: profile.fullName,
      email: profile.email,
      phone: profile.phone,
      address: "TP. Hồ Chí Minh (dữ liệu mô phỏng)",
      defaultAccountId: accountsForUser.length
        ? accountsForUser[0].accountId
        : null,
      role: profile.role,
      status: profile.status,
      kycStatus: profile.kycStatus,
      createdBy: profile.role === "CUSTOMER" ? officerUid : null,
      createdAt: stamp(dateDaysAgo(profile.role === "OFFICER" ? 500 : 250)),
      updatedAt: stamp(now),
      isDemo: true,
    });
    put("login_lookup", "phone_" + profile.phone, {
      uid: profile.uid,
      email: profile.email,
      identifierType: "PHONE",
      normalizedValue: profile.phone,
      status: profile.status,
      isDemo: true,
      updatedAt: stamp(now),
    });
    accountsForUser.forEach(function (account) {
      put("login_lookup", "acc_" + account.number, {
        uid: profile.uid,
        email: profile.email,
        identifierType: "ACCOUNT",
        normalizedValue: account.number,
        status: profile.status,
        isDemo: true,
        updatedAt: stamp(now),
      });
    });
  });

  banks.forEach(function (item) {
    put("banks", item[0], {
      bankCode: item[0],
      name: item[1],
      fee: 7000,
      active: true,
      isDemo: true,
    });
  });
  branches.forEach(function (item) {
    put("branches", item[0], {
      branchId: item[0],
      name: item[1],
      address: item[2],
      lat: item[3],
      lng: item[4],
      phone: "1900 1234",
      openHours: "08:00 - 17:00",
      active: true,
      isDemo: true,
    });
  });
  rates.forEach(function (item) {
    put("rates", item[0], {
      rateId: item[0],
      productType: "SAVING",
      termMonths: item[1],
      annualRateBps: item[2],
      active: true,
      effectiveFrom: stamp(dateDaysAgo(30)),
      effectiveTo: null,
      updatedBy: officerUid,
      updatedAt: stamp(now),
      isDemo: true,
    });
  });
  services.forEach(function (item, index) {
    put("service_catalog", item[0], {
      serviceId: item[0],
      category: item[1],
      providerCode: item[2],
      providerName: item[3],
      title: item[4],
      basePrice: item[5],
      active: true,
      displayOrder: index + 1,
      details: item[6],
      updatedAt: stamp(now),
      isDemo: true,
    });
  });
  put("config", "limits", {
    configId: "limits",
    highValueThreshold: 10000000,
    dailyLimit: 500000000,
    maxOtpAttempts: 3,
    otpValiditySeconds: 300,
    updatedAt: stamp(now),
    isDemo: true,
  });

  const orderDocs = [];
  const installmentDocs = [];

  // Create a fixed 30-row checking ledger per customer; all balances are integer VND.
  for (let index = 0; index < customerProfiles.length; index += 1) {
    const customer = customerProfiles[index];
    const customerNo = index + 1;
    const list = accountMap.get(customer.key);
    const checking = list.find(function (a) {
      return a.type === "CHECKING";
    });
    const saving = list.find(function (a) {
      return a.type === "SAVING";
    });
    const mortgage = list.find(function (a) {
      return a.type === "MORTGAGE";
    });
    const next = customerProfiles[(index + 1) % customerProfiles.length];
    const previous =
      customerProfiles[
        (index + customerProfiles.length - 1) % customerProfiles.length
      ];
    const nextChecking = accountMap.get(next.key).find(function (a) {
      return a.type === "CHECKING";
    });
    const previousChecking = accountMap.get(previous.key).find(function (a) {
      return a.type === "CHECKING";
    });
    const ops = [];

    const outgoingAmount = 1200000 + ((index * 173000) % 1600000);
    ops.push({
      txId: "TX-" + customer.key + "-RING-OUT",
      type: "TRANSFER_OUT",
      credit: false,
      amount: outgoingAmount,
      fee: 3000,
      groupId: "GRP_RING_" + customer.key,
      counterpartyUid: next.uid,
      counterpartyAccountId: nextChecking.accountId,
      description: "Chuyển khoản demo đến " + next.fullName,
      at: dateDaysAgo(72 + index, 15 + index),
      orderId: null,
    });
    const incomingAmount =
      1200000 +
      ((((index + customerProfiles.length - 1) % customerProfiles.length) *
        173000) %
        1600000);
    ops.push({
      txId: "TX-" + customer.key + "-RING-IN",
      type: "TRANSFER_IN",
      credit: true,
      amount: incomingAmount,
      fee: 0,
      groupId: "GRP_RING_" + previous.key,
      counterpartyUid: previous.uid,
      counterpartyAccountId: previousChecking.accountId,
      description: "Nhận chuyển khoản demo từ " + previous.fullName,
      at: dateDaysAgo(
        72 + ((index + customerProfiles.length - 1) % customerProfiles.length),
        15 + ((index + customerProfiles.length - 1) % customerProfiles.length),
      ),
      orderId: null,
    });

    const orderTemplates = [
      [
        "BILL",
        "ELEC_EVNHCMC",
        "Hóa đơn tiền điện",
        680000 + customerNo * 17000,
      ],
      ["BILL", "WATER_SAWACO", "Hóa đơn tiền nước", 145000 + customerNo * 3000],
      [
        "TOPUP",
        customerNo % 2 ? "MOBILE_VIETTEL" : "MOBILE_VINAPHONE",
        "Nạp tiền điện thoại",
        100000,
      ],
      [
        "MOVIE",
        customerNo % 2 ? "MOVIE_CGV" : "MOVIE_GALAXY",
        "Vé xem phim",
        120000 + (customerNo % 3) * 15000,
      ],
      [
        "FLIGHT",
        customerNo % 2 ? "FLIGHT_VNA" : "FLIGHT_VJ",
        "Vé máy bay nội địa",
        1250000 + customerNo * 25000,
      ],
      [
        "SHOP",
        customerNo % 2 ? "SHOP_DEMO" : "SHOP_TECH",
        "Đơn mua sắm trực tuyến",
        450000 + customerNo * 12000,
      ],
    ];
    orderTemplates.forEach(function (template, orderIndex) {
      const orderId = "ORD-" + customer.key + "-" + pad(orderIndex + 1);
      const txId = "TX-" + customer.key + "-ORD-" + pad(orderIndex + 1);
      const at = dateDaysAgo(4 + orderIndex * 9 + customerNo, 20 + orderIndex);
      const amount = money(template[3]);
      ops.push({
        txId: txId,
        type: template[0],
        credit: false,
        amount: amount,
        fee: 0,
        groupId: null,
        counterpartyUid: null,
        counterpartyAccountId: null,
        description: template[2],
        at: at,
        orderId: orderId,
      });
      const service = services.find(function (s) {
        return s[0] === template[1];
      });
      orderDocs.push({
        orderId: orderId,
        ownerUid: customer.uid,
        serviceId: template[1],
        type: template[0],
        itemId: template[1],
        itemTitle: template[2],
        providerName: service[3],
        customerCode:
          template[0] === "BILL"
            ? "KH-" + pad(customerNo) + "-" + orderIndex
            : null,
        period: template[0] === "BILL" ? "11/2026" : null,
        dueDate:
          template[0] === "BILL" ? stamp(dateDaysAgo(-5 - orderIndex)) : null,
        quantity: 1,
        unitPrice: amount,
        total: amount,
        status: "PAID",
        transactionId: txId,
        details: {
          demo: true,
          reference: "REF-" + customer.key + "-" + pad(orderIndex + 1),
        },
        createdAt: stamp(at),
        paidAt: stamp(at),
        isDemo: true,
      });
    });

    const mortgageCount = mortgage ? 3 : 0;
    if (mortgage) {
      for (let n = 1; n <= 3; n += 1) {
        const at = dateDaysAgo(105 - n * 30, 35 + n);
        ops.push({
          txId: "TX-" + customer.key + "-LOAN-" + pad(n),
          type: "LOAN_REPAYMENT",
          credit: false,
          amount: 2200000,
          fee: 0,
          groupId: "GRP-" + customer.key + "-LOAN-" + pad(n),
          counterpartyUid: null,
          counterpartyAccountId: mortgage.accountId,
          description: "Thanh toán kỳ vay Mortgage " + n,
          at: at,
          orderId: null,
          installmentNumber: n,
        });
      }
    }

    const genericCount = 30 - 2 - orderTemplates.length - mortgageCount;
    const genericTypes = [
      "DEPOSIT",
      "WITHDRAW",
      "INTEREST",
      "PAYMENT_GATEWAY",
      "WITHDRAW",
      "DEPOSIT",
      "BILL",
      "TOPUP",
    ];
    for (let g = 0; g < genericCount; g += 1) {
      const type = genericTypes[(g + customerNo) % genericTypes.length];
      const credit = type === "DEPOSIT" || type === "INTEREST";
      const amount = money(
        180000 + ((customerNo * 131000 + g * 97000) % 1900000),
      );
      const at = dateDaysAgo(2 + g * 2 + customerNo, 100 + g);
      ops.push({
        txId: "TX-" + customer.key + "-GEN-" + pad(g + 1),
        type: type,
        credit: credit,
        amount: amount,
        fee: type === "PAYMENT_GATEWAY" ? 2000 : 0,
        groupId: null,
        counterpartyUid: null,
        counterpartyAccountId: null,
        description:
          type === "DEPOSIT"
            ? "Nạp tiền vào tài khoản demo"
            : type === "INTEREST"
              ? "Cộng lãi demo"
              : type === "WITHDRAW"
                ? "Rút tiền demo"
                : type === "BILL"
                  ? "Thanh toán dịch vụ demo"
                  : type === "TOPUP"
                    ? "Nạp dịch vụ demo"
                    : "Thanh toán trực tuyến demo",
        at: at,
        orderId: null,
      });
    }

    ops.sort(function (a, b) {
      return a.at.getTime() - b.at.getTime();
    });
    let checkingBalance = 65000000 + customerNo * 900000;
    ops.forEach(function (op) {
      const before = checkingBalance;
      const after = op.credit
        ? before + op.amount
        : before - op.amount - op.fee;
      if (after < 0) throw new Error("Ledger balance âm tại " + op.txId);
      checkingBalance = after;
      put("transactions", op.txId, {
        txId: op.txId,
        ownerUid: customer.uid,
        actorUid: op.type === "DEPOSIT" ? officerUid : customer.uid,
        actorRole: op.type === "DEPOSIT" ? "OFFICER" : "CUSTOMER",
        initiatedBy: op.type === "DEPOSIT" ? "OFFICER" : "CUSTOMER",
        accountId: checking.accountId,
        accountNumber: checking.number,
        groupId: op.groupId,
        idempotencyKey: "SEED:" + op.txId,
        type: op.type,
        credit: op.credit,
        counterpartyUid: op.counterpartyUid,
        counterpartyAccountId: op.counterpartyAccountId,
        toBankCode: null,
        toAccountNumber: null,
        amount: op.amount,
        fee: op.fee,
        balanceBefore: before,
        balanceAfter: after,
        description: op.description,
        status: "SUCCESS",
        failureReason: null,
        orderId: op.orderId,
        otpVerified: true,
        faceVerified: false,
        createdAt: stamp(op.at),
        completedAt: stamp(op.at),
        isDemo: true,
      });
    });

    const hold = 50000;
    put("accounts", checking.accountId, {
      accountId: checking.accountId,
      number: checking.number,
      ownerUid: customer.uid,
      type: "CHECKING",
      currency: "VND",
      balance: checkingBalance,
      availableBalance: checkingBalance - hold,
      holdAmount: hold,
      outstandingPrincipal: null,
      status: "ACTIVE",
      rateId: null,
      termMonths: null,
      loanAmount: null,
      annualRateBps: null,
      termYears: null,
      paymentFrequency: null,
      startDate: stamp(dateDaysAgo(420 + customerNo)),
      maturityDate: null,
      createdAt: stamp(dateDaysAgo(420 + customerNo)),
      updatedAt: stamp(now),
      isDemo: true,
    });
    put("account_lookup", checking.number, {
      accountNumber: checking.number,
      accountId: checking.accountId,
      ownerUid: customer.uid,
      ownerNameMasked: maskName(customer.fullName),
      status: "ACTIVE",
      isDemo: true,
    });

    let savingBalance = 32000000 + customerNo * 600000;
    for (let n = 1; n <= 3; n += 1) {
      const amount = 42000 + customerNo * 1800;
      const before = savingBalance;
      savingBalance += amount;
      const txId = "TX-" + customer.key + "-SAV-INT-" + n;
      const at = dateDaysAgo(95 - n * 30, 55 + n);
      put("transactions", txId, {
        txId: txId,
        ownerUid: customer.uid,
        accountId: saving.accountId,
        accountNumber: saving.number,
        groupId: null,
        idempotencyKey: "SEED:" + txId,
        type: "INTEREST",
        credit: true,
        counterpartyUid: null,
        counterpartyAccountId: null,
        toBankCode: null,
        toAccountNumber: null,
        amount: amount,
        fee: 0,
        balanceBefore: before,
        balanceAfter: savingBalance,
        description: "Tiền lãi tiết kiệm demo",
        status: "SUCCESS",
        failureReason: null,
        orderId: null,
        otpVerified: true,
        faceVerified: false,
        createdAt: stamp(at),
        completedAt: stamp(at),
        isDemo: true,
      });
    }
    const rate = rates[(customerNo - 1) % rates.length];
    put("accounts", saving.accountId, {
      accountId: saving.accountId,
      number: saving.number,
      ownerUid: customer.uid,
      type: "SAVING",
      currency: "VND",
      balance: savingBalance,
      availableBalance: savingBalance,
      holdAmount: 0,
      outstandingPrincipal: null,
      status: "ACTIVE",
      rateId: rate[0],
      termMonths: rate[1],
      loanAmount: null,
      annualRateBps: null,
      termYears: null,
      paymentFrequency: null,
      startDate: stamp(dateDaysAgo(120)),
      maturityDate: stamp(monthFrom(now, rate[1])),
      createdAt: stamp(dateDaysAgo(120)),
      updatedAt: stamp(now),
      isDemo: true,
    });
    put("account_lookup", saving.number, {
      accountNumber: saving.number,
      accountId: saving.accountId,
      ownerUid: customer.uid,
      ownerNameMasked: maskName(customer.fullName),
      status: "ACTIVE",
      isDemo: true,
    });

    if (mortgage) {
      const originalLoan = 400000000;
      const paidPrincipal = 3 * 1300000;
      const outstanding = originalLoan - paidPrincipal;
      put("accounts", mortgage.accountId, {
        accountId: mortgage.accountId,
        number: mortgage.number,
        ownerUid: customer.uid,
        type: "MORTGAGE",
        currency: "VND",
        balance: null,
        availableBalance: null,
        holdAmount: 0,
        outstandingPrincipal: outstanding,
        status: "ACTIVE",
        rateId: null,
        termMonths: null,
        loanAmount: originalLoan,
        annualRateBps: 850,
        termYears: 20,
        paymentFrequency: "MONTHLY",
        startDate: stamp(dateDaysAgo(900)),
        maturityDate: stamp(monthFrom(now, 240)),
        createdAt: stamp(dateDaysAgo(900)),
        updatedAt: stamp(now),
        isDemo: true,
      });
      for (let n = 1; n <= 12; n += 1) {
        const installmentId = mortgage.accountId + "_INST_" + pad(n);
        const dueDate = monthFrom(now, n - 4);
        const principal = 1300000;
        const interest = 900000;
        const paid = n <= 3;
        const txId = paid ? "TX-" + customer.key + "-LOAN-" + pad(n) : null;
        const paidAt = paid ? dateDaysAgo(105 - n * 30, 35 + n) : null;
        installmentDocs.push({
          installmentId: installmentId,
          accountId: mortgage.accountId,
          ownerUid: customer.uid,
          installmentNumber: n,
          dueDate: stamp(dueDate),
          principalAmount: principal,
          interestAmount: interest,
          totalDue: principal + interest,
          amountPaid: paid ? principal + interest : 0,
          status: paid
            ? "PAID"
            : dueDate.getTime() < now.getTime()
              ? "OVERDUE"
              : "UPCOMING",
          transactionId: txId,
          paidAt: paidAt ? stamp(paidAt) : null,
          isDemo: true,
        });
      }
    }

    const reviewed =
      customer.kycStatus === "APPROVED" || customer.kycStatus === "REJECTED";
    put("kyc", customer.uid, {
      uid: customer.uid,
      customerName: customer.fullName,
      status: customer.kycStatus,
      photoPath: null,
      livenessPassed: customer.kycStatus === "APPROVED",
      registeredBy: customer.uid,
      reviewedBy: reviewed ? officers[1].uid : null,
      note:
        customer.kycStatus === "REJECTED"
          ? "Ảnh giấy tờ demo chưa đạt chất lượng."
          : null,
      createdAt: stamp(dateDaysAgo(18 + customerNo)),
      reviewedAt: reviewed ? stamp(dateDaysAgo(12 + customerNo)) : null,
      isDemo: true,
    });

    const chat = [
      ["Xin chào, tôi muốn kiểm tra số dư.", true],
      [
        "Bạn có thể mở mục Tài khoản để xem số dư và các loại tài khoản.",
        false,
      ],
      ["Làm sao để chuyển khoản?", true],
      [
        "Chọn Chuyển tiền, nhập thông tin người nhận và xác nhận giao dịch demo.",
        false,
      ],
      ["Tôi muốn xem lịch sử giao dịch.", true],
      ["Bạn có thể lọc lịch sử theo thời gian và loại giao dịch.", false],
      ["Cảm ơn bạn.", true],
      ["Rất vui được hỗ trợ bạn trong bản mô phỏng TDT Bank.", false],
    ];
    chat.forEach(function (message, n) {
      const messageId = "MSG-" + customer.key + "-" + pad(n + 1);
      put("users/" + customer.uid + "/chat_messages", messageId, {
        id: messageId,
        text: message[0],
        fromUser: message[1],
        actionLabel: null,
        actionTarget: null,
        createdAt: stamp(dateDaysAgo(8 - n, 10 + n)),
        isDemo: true,
      });
    });
  }

  orderDocs.forEach(function (doc) {
    put("orders", doc.orderId, doc);
  });
  installmentDocs.forEach(function (doc) {
    put("loan_installments", doc.installmentId, doc);
  });

  for (let n = 0; n < 16; n += 1) {
    const actor = officers[n % officers.length];
    const target = customerProfiles[n % customerProfiles.length];
    const action = [
      "CREATE_CUSTOMER",
      "APPROVE_KYC",
      "REJECT_KYC",
      "UPDATE_RATES",
    ][n % 4];
    const targetType = ["USER", "KYC", "KYC", "RATE"][n % 4];
    const targetId =
      action === "UPDATE_RATES" ? rates[Math.floor(n / 4)][0] : target.uid;
    put("audit_logs", "AUDIT-DEMO-" + pad(n + 1), {
      logId: "AUDIT-DEMO-" + pad(n + 1),
      actorUid: actor.uid,
      actorRole: "OFFICER",
      action: action,
      targetType: targetType,
      targetId: targetId,
      detail: "Bản ghi kiểm toán minh họa phục vụ đồ án.",
      before: null,
      after: { isDemo: true },
      createdAt: stamp(dateDaysAgo(n + 1)),
      isDemo: true,
    });
  }

  if (writes.length !== 781) {
    throw new Error(
      "Số lượng documents không đúng kế hoạch. Expected 781, got " +
        writes.length,
    );
  }

  const writer = db.bulkWriter();
  writer.onWriteError(function (error) {
    return error.failedAttempts < 5;
  });
  const results = await Promise.allSettled(
    writes.map(function (item) {
      return writer.set(item.ref, item.data);
    }),
  );
  await writer.close();
  const failures = results.filter(function (item) {
    return item.status === "rejected";
  });
  if (failures.length) {
    throw new Error(
      failures.length +
        " Firestore writes thất bại. Lỗi đầu tiên: " +
        failures[0].reason,
    );
  }

  console.log("\nSEED COMPLETED for " + PROJECT_ID);
  console.log("Firebase Authentication users: " + profiles.length);
  console.log("Firestore documents: " + writes.length);
  console.log("12 Customers + 2 Officers; 1 password per Auth UID.");
  console.log(
    "Email, phone and every linked bank account number resolve to the same email and UID.",
  );
  console.log("No live OTP and no real KYC images are created.");
  console.log("All seeded documents contain fabricated demo data.");
}

async function main() {
  if (!APPLY) {
    mainPlan();
    return;
  }
  if (PASSWORD.length < 10 || PASSWORD === "ChangeThisDemoPassword_2026!") {
    throw new Error(
      "Hãy đặt DEMO_DEFAULT_PASSWORD riêng trong .env (ít nhất 10 ký tự; không dùng mật khẩu mẫu).",
    );
  }
  if (EMAIL_DOMAIN !== "tdtbank.demo") {
    throw new Error(
      "DEMO_EMAIL_DOMAIN phải là tdtbank.demo để tương thích với Firestore Rules hiện tại.",
    );
  }
  if (PROJECT_ID !== "ebank-final") {
    throw new Error(
      "Project ID không khớp project demo đã duyệt: " + PROJECT_ID,
    );
  }
  const admin = await loadAdmin();
  await runSeed(admin);
}

main().catch(function (error) {
  console.error("\nSEED FAILED: " + error.message);
  process.exitCode = 1;
});
