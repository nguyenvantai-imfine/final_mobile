"use strict";

// T35-only seeder. It writes exactly one Firestore config document.
// Dry-run is the default. It never changes Auth users, accounts or transactions.

const fs = require("node:fs");
const path = require("node:path");

function loadEnvFile(filePath) {
  if (!fs.existsSync(filePath)) return;
  for (const raw of fs.readFileSync(filePath, "utf8").split(/\r?\n/)) {
    const line = raw.trim();
    if (!line || line.startsWith("#")) continue;
    const separator = line.indexOf("=");
    if (separator < 1) continue;
    const key = line.slice(0, separator).trim();
    let value = line.slice(separator + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    if (process.env[key] === undefined) process.env[key] = value;
  }
}

loadEnvFile(path.join(__dirname, ".env"));

const APPLY = process.argv.includes("--apply");
const PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "ebank-final";

const providers = [
  {
    providerCode: "TDT_QR_DEMO",
    providerName: "TDT QR Demo",
    providerType: "QR",
    description: "Quét mã QR ngân hàng giả lập trong ứng dụng.",
    feeVnd: 0,
    minAmount: 50000,
    maxAmount: 50000000,
    displayOrder: 1,
    active: true,
    isDemo: true,
    scenarios: [
      {
        scenarioCode: "SUCCESS",
        title: "Thành công",
        outcome: "SUCCESS",
        message: "Nhà cung cấp QR Demo đã trả về kết quả thành công.",
      },
      {
        scenarioCode: "PENDING",
        title: "Đang xử lý",
        outcome: "PENDING",
        message: "Giao dịch demo đang chờ xác nhận. Chưa ghi có vào tài khoản.",
      },
      {
        scenarioCode: "FAILED",
        title: "Thất bại",
        outcome: "FAILED",
        message: "Nhà cung cấp QR Demo mô phỏng một giao dịch thất bại.",
      },
      {
        scenarioCode: "CANCELLED",
        title: "Đã hủy",
        outcome: "CANCELLED",
        message: "Giao dịch QR Demo đã được mô phỏng là đã hủy.",
      },
    ],
  },
  {
    providerCode: "TDT_CARD_DEMO",
    providerName: "TDT Card Demo",
    providerType: "CARD",
    description: "Mô phỏng thanh toán bằng thẻ, không nhập thông tin thẻ thật.",
    feeVnd: 0,
    minAmount: 50000,
    maxAmount: 50000000,
    displayOrder: 2,
    active: true,
    isDemo: true,
    scenarios: [
      {
        scenarioCode: "SUCCESS",
        title: "Thành công",
        outcome: "SUCCESS",
        message: "TDT Card Demo đã trả về kết quả thành công.",
      },
      {
        scenarioCode: "PENDING",
        title: "Đang xử lý",
        outcome: "PENDING",
        message: "Giao dịch thẻ demo đang chờ xác nhận. Chưa ghi có vào tài khoản.",
      },
      {
        scenarioCode: "FAILED",
        title: "Thất bại",
        outcome: "FAILED",
        message: "TDT Card Demo mô phỏng giao dịch bị từ chối.",
      },
      {
        scenarioCode: "CANCELLED",
        title: "Đã hủy",
        outcome: "CANCELLED",
        message: "Giao dịch thẻ demo đã được mô phỏng là đã hủy.",
      },
    ],
  },
  {
    providerCode: "TDT_WALLET_DEMO",
    providerName: "TDT Wallet Demo",
    providerType: "WALLET",
    description: "Mô phỏng ví điện tử nội bộ, không kết nối ví bên ngoài.",
    feeVnd: 0,
    minAmount: 50000,
    maxAmount: 50000000,
    displayOrder: 3,
    active: true,
    isDemo: true,
    scenarios: [
      {
        scenarioCode: "SUCCESS",
        title: "Thành công",
        outcome: "SUCCESS",
        message: "TDT Wallet Demo đã trả về kết quả thành công.",
      },
      {
        scenarioCode: "PENDING",
        title: "Đang xử lý",
        outcome: "PENDING",
        message: "Ví demo đang chờ xác nhận. Chưa ghi có vào tài khoản.",
      },
      {
        scenarioCode: "FAILED",
        title: "Thất bại",
        outcome: "FAILED",
        message: "TDT Wallet Demo mô phỏng giao dịch thất bại.",
      },
      {
        scenarioCode: "CANCELLED",
        title: "Đã hủy",
        outcome: "CANCELLED",
        message: "Giao dịch ví demo đã được mô phỏng là đã hủy.",
      },
    ],
  },
];

function printPlan() {
  console.log("\nTDT BANK T35 PAYMENT PROVIDER SEED");
  console.log("Project: " + PROJECT_ID);
  console.log("Mode: DRY-RUN (chưa ghi dữ liệu Firebase)");
  console.table(
    providers.map((provider) => ({
      document: provider.providerCode,
      name: provider.providerName,
      type: provider.providerType,
      minAmount: provider.minAmount,
      maxAmount: provider.maxAmount,
      scenarios: provider.scenarios.length,
      demoOnly: provider.isDemo,
    })),
  );
  console.log(
    "\nDocument sẽ ghi: config/payment_providers (chỉ 1 document).",
  );
  console.log("Không thay đổi users, Auth, accounts, transactions hoặc số dư.");
  console.log("Sau khi kiểm tra project và Service Account, chạy:");
  console.log("  node seed-payment-providers.js --apply\n");
}

async function loadAdmin() {
  const admin = require("firebase-admin");
  const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
    ? path.resolve(process.env.GOOGLE_APPLICATION_CREDENTIALS)
    : path.join(__dirname, "serviceAccountKey.json");

  if (!fs.existsSync(keyPath)) {
    throw new Error("Không tìm thấy Service Account JSON: " + keyPath);
  }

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

async function main() {
  if (!APPLY) {
    printPlan();
    return;
  }

  if (PROJECT_ID !== "ebank-final") {
    throw new Error(
      "Project ID không khớp project demo đã duyệt: " + PROJECT_ID,
    );
  }

  const admin = await loadAdmin();
  const db = admin.firestore();
  const document = {
    configId: "payment_providers",
    schemaVersion: 1,
    active: true,
    isDemo: true,
    providers: providers,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  };

  await db.collection("config").doc("payment_providers").set(document);

  console.log("\nT35 PAYMENT PROVIDERS SEEDED");
  console.log("Project: " + PROJECT_ID);
  console.log("Document: config/payment_providers");
  console.log("Providers: " + providers.length);
  console.log("Scenarios: " + providers.reduce((sum, item) => sum + item.scenarios.length, 0));
  console.log("Only this config document was written.");
}

main().catch((error) => {
  console.error("\nT35 SEED FAILED: " + error.message);
  process.exitCode = 1;
});
