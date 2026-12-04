"use strict";

// T38 utility-bill seeder. Dry-run is the default.
// --apply creates ONLY two demo BILL orders per active demo Customer.
// It never modifies users, accounts, existing orders, transactions or balances.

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
    if ((value.startsWith('"') && value.endsWith('"')) ||
        (value.startsWith("'") && value.endsWith("'"))) {
      value = value.slice(1, -1);
    }
    if (process.env[key] === undefined) process.env[key] = value;
  }
}

loadEnvFile(path.join(__dirname, ".env"));

const APPLY = process.argv.includes("--apply");
const PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "ebank-final";
const ELECTRIC_CODE = "DEMO-ELECTRIC-001";
const WATER_CODE = "DEMO-WATER-001";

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
    throw new Error("Service Account thuộc project " + key.project_id +
      ", không phải " + PROJECT_ID);
  }

  admin.initializeApp({
    credential: admin.credential.cert(key),
    projectId: PROJECT_ID,
  });
  return admin;
}

function money(value) {
  return Math.round(value / 10000) * 10000;
}

function buildBill(admin, customer, service, now, index) {
  const isElectric = service.serviceId === "ELEC_EVNHCMC";
  const customerCode = isElectric ? ELECTRIC_CODE : WATER_CODE;
  const amount = isElectric
    ? money(680000 + (index + 1) * 17000)
    : money(145000 + (index + 1) * 3000);
  const dueDate = new Date(now.getTime() + (isElectric ? 14 : 18) * 86400000);
  const period = String(now.getMonth() + 1).padStart(2, "0") + "/" + now.getFullYear();
  const fullName = customer.fullName || "Khách hàng demo";
  const address = customer.address || "TP. Hồ Chí Minh (dữ liệu mô phỏng)";
  const suffix = String(index + 1).padStart(3, "0");

  return {
    orderId: "T38-" + (isElectric ? "ELEC-" : "WATER-") + customer.uid,
    ownerUid: customer.uid,
    serviceId: service.serviceId,
    type: "BILL",
    itemId: service.serviceId,
    itemTitle: isElectric ? "Hóa đơn tiền điện" : "Hóa đơn tiền nước",
    providerName: service.providerName,
    customerCode,
    period,
    dueDate: admin.firestore.Timestamp.fromDate(dueDate),
    quantity: 1,
    unitPrice: amount,
    total: amount,
    status: "UNPAID",
    details: {
      demo: true,
      reference: "T38-" + suffix + "-" + (isElectric ? "ELEC" : "WATER"),
      customerName: fullName,
      address,
      meterCode: (isElectric ? "EVN" : "SAW") + "-METER-" + suffix,
      consumption: isElectric ? (String(180 + index * 7) + " kWh") : (String(18 + index) + " m³"),
    },
    createdAt: admin.firestore.Timestamp.fromDate(now),
    isDemo: true,
  };
}

async function main() {
  console.log("\nTDT BANK T38 UTILITY BILL SEED");
  console.log("Project: " + PROJECT_ID);
  console.log("Mode: " + (APPLY ? "APPLY" : "DRY-RUN"));
  console.log("Target: orders/{T38-ELEC-uid, T38-WATER-uid}");
  console.log("Codes: " + ELECTRIC_CODE + " / " + WATER_CODE);
  console.log("Only missing demo bill orders will be created.");

  if (PROJECT_ID !== "ebank-final") {
    throw new Error("Project ID không khớp project demo đã duyệt: " + PROJECT_ID);
  }

  const admin = await loadAdmin();
  const db = admin.firestore();
  const [electric, water, users] = await Promise.all([
    db.collection("service_catalog").doc("ELEC_EVNHCMC").get(),
    db.collection("service_catalog").doc("WATER_SAWACO").get(),
    db.collection("users").where("role", "==", "CUSTOMER").get(),
  ]);

  if (!electric.exists || electric.get("active") !== true ||
      !water.exists || water.get("active") !== true) {
    throw new Error("Thiếu service_catalog/ELEC_EVNHCMC hoặc WATER_SAWACO active.");
  }

  const services = [
    { serviceId: "ELEC_EVNHCMC", providerName: electric.get("providerName") || "Điện lực TP. Hồ Chí Minh" },
    { serviceId: "WATER_SAWACO", providerName: water.get("providerName") || "Sawaco" },
  ];
  const customers = users.docs
    .filter(doc => doc.get("status") === "ACTIVE" && doc.get("isDemo") === true)
    .map(doc => ({
      uid: doc.id,
      fullName: doc.get("fullName") || "Khách hàng demo",
      address: doc.get("address") || "",
    }));

  if (customers.length === 0) {
    throw new Error("Không tìm thấy Customer ACTIVE isDemo=true trong users.");
  }

  console.log("Active demo Customers: " + customers.length);
  console.log("Bills expected: " + (customers.length * 2));
  if (!APPLY) {
    console.log("\nDRY-RUN: chưa ghi dữ liệu. Chạy npm run utility-bills:apply để tạo hóa đơn.");
    return;
  }

  const now = new Date();
  let created = 0;
  let skipped = 0;
  for (let index = 0; index < customers.length; index += 1) {
    const customer = customers[index];
    for (const service of services) {
      const bill = buildBill(admin, customer, service, now, index);
      const ref = db.collection("orders").doc(bill.orderId);
      try {
        await ref.create(bill);
        created += 1;
      } catch (error) {
        if (error.code === 6 || error.code === "already-exists") {
          skipped += 1;
        } else {
          throw error;
        }
      }
    }
  }

  console.log("\nT38 UTILITY BILL SEED COMPLETE");
  console.log("Project: " + PROJECT_ID);
  console.log("Created orders: " + created);
  console.log("Skipped existing orders: " + skipped);
  console.log("Electric customer code: " + ELECTRIC_CODE);
  console.log("Water customer code: " + WATER_CODE);
  console.log("Collections written: orders only");
}

main().catch(error => {
  console.error("\nT38 SEED FAILED: " + error.message);
  process.exitCode = 1;
});
