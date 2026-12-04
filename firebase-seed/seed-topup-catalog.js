"use strict";

// Idempotent, TOPUP-only catalog seeder.
// Creates missing Viettel/VinaPhone denominations without modifying accounts,
// transactions, orders, service documents, or existing catalog rows.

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
        (value.startsWith("'") && value.endsWith("'"))) value = value.slice(1, -1);
    if (process.env[key] === undefined) process.env[key] = value;
  }
}

loadEnvFile(path.join(__dirname, ".env"));

const APPLY = process.argv.includes("--apply");
const PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "ebank-final";
const PROVIDERS = ["MOBILE_VIETTEL", "MOBILE_VINAPHONE"];
const DENOMINATIONS = [50000, 100000, 200000, 500000];

function vnd(value) {
  return Number(value).toLocaleString("vi-VN") + " đ";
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
    throw new Error("Service Account thuộc project " + key.project_id
      + ", không phải " + PROJECT_ID);
  }
  admin.initializeApp({
    credential: admin.credential.cert(key),
    projectId: PROJECT_ID
  });
  return admin;
}

async function main() {
  console.log("\nTDT BANK TOPUP CATALOG");
  console.log("Project: " + PROJECT_ID);
  console.log("Mode: " + (APPLY ? "APPLY" : "DRY-RUN"));
  if (PROJECT_ID !== "ebank-final") {
    throw new Error("Project ID không khớp project đồ án đã cấu hình: " + PROJECT_ID);
  }

  const admin = await loadAdmin();
  const db = admin.firestore();
  let created = 0;
  let skipped = 0;
  let planned = 0;

  for (const serviceId of PROVIDERS) {
    const serviceSnapshot = await db.collection("service_catalog").doc(serviceId).get();
    if (!serviceSnapshot.exists) {
      throw new Error("Thiếu service_catalog/" + serviceId
        + ". Hãy kiểm tra dữ liệu nhà cung cấp trước.");
    }

    const service = serviceSnapshot.data() || {};
    if (service.active !== true || service.isDemo !== true
        || service.category !== "TOPUP"
        || typeof service.providerCode !== "string"
        || !service.providerCode.trim()
        || typeof service.providerName !== "string"
        || !service.providerName.trim()) {
      throw new Error("Thông tin service_catalog/" + serviceId
        + " không hợp lệ hoặc không ACTIVE.");
    }

    for (let index = 0; index < DENOMINATIONS.length; index += 1) {
      const denomination = DENOMINATIONS[index];
      const itemId = "TOPUP_" + service.providerCode + "_" + denomination;
      const itemRef = db.collection("utility_catalog").doc(itemId);
      const existing = await itemRef.get();

      const expected = {
        catalogItemId: itemId,
        category: "TOPUP",
        serviceId,
        providerCode: service.providerCode,
        providerName: service.providerName,
        title: "Nạp " + service.providerName + " " + vnd(denomination),
        description: "Nạp tiền điện thoại trả trước",
        priceVnd: denomination,
        displayOrder: index + 1,
        details: { denominationVnd: denomination },
        active: true,
        isDemo: true
      };

      if (existing.exists) {
        const current = existing.data() || {};
        const currentDetails = current.details || {};
        const valid = current.category === expected.category
          && current.serviceId === expected.serviceId
          && current.providerCode === expected.providerCode
          && current.providerName === expected.providerName
          && current.priceVnd === expected.priceVnd
          && current.active === true
          && current.isDemo === true
          && currentDetails.denominationVnd === denomination;

        if (!valid) {
          throw new Error("Catalog item đã tồn tại nhưng dữ liệu không khớp: "
            + itemId + ". Script không tự ghi đè dữ liệu hiện có.");
        }
        skipped += 1;
        console.log("EXISTS  " + itemId);
        continue;
      }

      if (APPLY) {
        await itemRef.create(expected);
        created += 1;
        console.log("CREATED " + itemId);
      } else {
        planned += 1;
        console.log("PLAN    " + itemId);
      }
    }
  }

  console.log("\nTOPUP CATALOG RESULT");
  console.log("Created: " + created);
  console.log("Already valid: " + skipped);
  console.log("Planned only: " + planned);
  console.log("Expected total: 8 catalog documents");
  console.log("Collections read: service_catalog, utility_catalog");
  console.log("No account, order, or transaction documents were modified.");
  if (!APPLY) {
    console.log("DRY-RUN only. Run npm run topup-catalog:apply to create missing rows.");
  }
}

main().catch(error => {
  console.error("\nTOPUP CATALOG FAILED: " + error.message);
  process.exitCode = 1;
});
