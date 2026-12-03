"use strict";

// Read-only by default. Use --apply to create missing demo SHOP catalogue rows.
// Existing documents are never overwritten or deleted.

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
const CHECK_ONLY = process.argv.includes("--check");
const PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "ebank-final";

const PROVIDERS = [
  {
    serviceId: "SHOP_DEMO",
    category: "SHOP",
    providerCode: "TDT_MART",
    providerName: "TDT Mart",
    title: "Mua sắm gia dụng TDT Mart",
    basePrice: 450000,
    displayOrder: 14,
    details: { category: "HOUSEHOLD" },
  },
  {
    serviceId: "SHOP_TECH",
    category: "SHOP",
    providerCode: "TDT_TECH",
    providerName: "TDT Tech",
    title: "Thiết bị công nghệ TDT Tech",
    basePrice: 2500000,
    displayOrder: 15,
    details: { category: "ELECTRONICS" },
  },
];

const PRODUCTS = [
  {
    id: "SHOP_MART_RICE_COOKER", provider: "SHOP_DEMO",
    title: "Nồi cơm điện gia dụng", description: "Nồi cơm điện • Sản phẩm demo",
    priceVnd: 450000, displayOrder: 1, productType: "RICE_COOKER",
  },
  {
    id: "SHOP_MART_AIR_FRYER", provider: "SHOP_DEMO",
    title: "Nồi chiên không dầu", description: "Thiết bị nhà bếp • Sản phẩm demo",
    priceVnd: 1050000, displayOrder: 2, productType: "AIR_FRYER",
  },
  {
    id: "SHOP_MART_ELECTRIC_KETTLE", provider: "SHOP_DEMO",
    title: "Ấm siêu tốc inox", description: "Thiết bị nhà bếp • Sản phẩm demo",
    priceVnd: 320000, displayOrder: 3, productType: "ELECTRIC_KETTLE",
  },
  {
    id: "SHOP_MART_BLENDER", provider: "SHOP_DEMO",
    title: "Máy xay sinh tố mini", description: "Thiết bị nhà bếp • Sản phẩm demo",
    priceVnd: 550000, displayOrder: 4, productType: "BLENDER",
  },
  {
    id: "SHOP_MART_DESK_LAMP", provider: "SHOP_DEMO",
    title: "Đèn bàn LED học tập", description: "Đồ dùng gia đình • Sản phẩm demo",
    priceVnd: 280000, displayOrder: 5, productType: "DESK_LAMP",
  },
  {
    id: "SHOP_MART_LUNCH_BOX", provider: "SHOP_DEMO",
    title: "Hộp cơm giữ nhiệt", description: "Đồ dùng gia đình • Sản phẩm demo",
    priceVnd: 180000, displayOrder: 6, productType: "LUNCH_BOX",
  },
  {
    id: "SHOP_TECH_POWERBANK", provider: "SHOP_TECH",
    title: "Pin sạc dự phòng", description: "Phụ kiện công nghệ • Sản phẩm demo",
    priceVnd: 450000, displayOrder: 7, productType: "POWER_BANK",
  },
  {
    id: "SHOP_TECH_HEADPHONE", provider: "SHOP_TECH",
    title: "Tai nghe không dây", description: "Phụ kiện công nghệ • Sản phẩm demo",
    priceVnd: 1250000, displayOrder: 8, productType: "WIRELESS_HEADPHONE",
  },
  {
    id: "SHOP_TECH_WIRELESS_MOUSE", provider: "SHOP_TECH",
    title: "Chuột không dây", description: "Phụ kiện máy tính • Sản phẩm demo",
    priceVnd: 350000, displayOrder: 9, productType: "WIRELESS_MOUSE",
  },
  {
    id: "SHOP_TECH_KEYBOARD", provider: "SHOP_TECH",
    title: "Bàn phím cơ mini", description: "Phụ kiện máy tính • Sản phẩm demo",
    priceVnd: 690000, displayOrder: 10, productType: "MECHANICAL_KEYBOARD",
  },
  {
    id: "SHOP_TECH_SPEAKER", provider: "SHOP_TECH",
    title: "Loa Bluetooth mini", description: "Thiết bị âm thanh • Sản phẩm demo",
    priceVnd: 850000, displayOrder: 11, productType: "BLUETOOTH_SPEAKER",
  },
  {
    id: "SHOP_TECH_USB_CHARGER", provider: "SHOP_TECH",
    title: "Củ sạc USB-C 30W", description: "Phụ kiện sạc • Sản phẩm demo",
    priceVnd: 390000, displayOrder: 12, productType: "USB_C_CHARGER",
  },
];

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
    projectId: PROJECT_ID,
  });
  return admin;
}

function validateProvider(data, expected) {
  return data
    && data.serviceId === expected.serviceId
    && data.category === "SHOP"
    && data.providerCode === expected.providerCode
    && data.providerName === expected.providerName
    && data.active === true
    && data.isDemo === true;
}

function validateProduct(data, expected, provider) {
  const details = data && data.details && typeof data.details === "object"
    ? data.details : {};
  return data
    && data.catalogItemId === expected.id
    && data.category === "SHOP"
    && data.serviceId === provider.serviceId
    && data.providerCode === provider.providerCode
    && data.providerName === provider.providerName
    && data.title === expected.title
    && Number.isSafeInteger(data.priceVnd)
    && data.priceVnd === expected.priceVnd
    && data.active === true
    && data.isDemo === true
    && details.sku === expected.id;
}

function makeProviderData(admin, provider) {
  return {
    serviceId: provider.serviceId,
    category: provider.category,
    providerCode: provider.providerCode,
    providerName: provider.providerName,
    title: provider.title,
    basePrice: provider.basePrice,
    active: true,
    displayOrder: provider.displayOrder,
    details: provider.details,
    updatedAt: admin.firestore.Timestamp.now(),
    isDemo: true,
  };
}

function makeProductData(expected, provider) {
  return {
    catalogItemId: expected.id,
    category: "SHOP",
    serviceId: provider.serviceId,
    providerCode: provider.providerCode,
    providerName: provider.providerName,
    title: expected.title,
    description: expected.description,
    priceVnd: expected.priceVnd,
    displayOrder: expected.displayOrder,
    details: {
      productName: expected.title,
      sku: expected.id,
      productType: expected.productType,
      demo: true,
    },
    active: true,
    isDemo: true,
  };
}

async function main() {
  console.log("\nTDT BANK — SHOP CATALOG CHECK / SEED");
  console.log("Firebase project: " + PROJECT_ID);
  console.log("Mode: " + (CHECK_ONLY ? "READ-ONLY CHECK" : APPLY ? "APPLY" : "DRY-RUN"));
  if (PROJECT_ID !== "ebank-final") {
    throw new Error("Sai Firebase project. Script này chỉ dành cho project demo ebank-final.");
  }

  const admin = await loadAdmin();
  const db = admin.firestore();

  const providerSnapshots = new Map();
  let providerPlanned = 0;
  for (const provider of PROVIDERS) {
    const ref = db.collection("service_catalog").doc(provider.serviceId);
    const snapshot = await ref.get();
    providerSnapshots.set(provider.serviceId, snapshot);
    if (snapshot.exists) {
      if (!validateProvider(snapshot.data(), provider)) {
        throw new Error(
          "service_catalog/" + provider.serviceId
          + " tồn tại nhưng không đúng cấu hình active/demo. Script không ghi đè document này."
        );
      }
      console.log("PROVIDER OK   " + provider.serviceId + " • " + provider.providerName);
    } else {
      providerPlanned += 1;
      console.log((APPLY ? "CREATE PROVIDER " : "PLAN PROVIDER   ")
        + provider.serviceId + " • " + provider.providerName);
      if (APPLY) {
        await ref.create(makeProviderData(admin, provider));
        console.log("PROVIDER CREATED " + provider.serviceId);
      }
    }
  }

  const existingSnapshot = await db.collection("utility_catalog").get();
  const allShopDocs = existingSnapshot.docs.filter(doc => doc.get("category") === "SHOP");
  const activeDemoDocs = allShopDocs.filter(doc =>
    doc.get("active") === true && doc.get("isDemo") === true
  );
  const malformedDocs = allShopDocs.filter(doc => {
    const data = doc.data() || {};
    return data.active !== true || data.isDemo !== true
      || typeof data.serviceId !== "string"
      || typeof data.providerCode !== "string"
      || typeof data.providerName !== "string"
      || typeof data.title !== "string"
      || !Number.isSafeInteger(data.priceVnd);
  });

  console.log("\nCURRENT FIRESTORE utility_catalog");
  console.log("All utility_catalog documents: " + existingSnapshot.size);
  console.log("SHOP documents: " + allShopDocs.length);
  console.log("SHOP active + isDemo: " + activeDemoDocs.length);
  console.log("SHOP documents with missing/invalid required fields: " + malformedDocs.length);

  if (allShopDocs.length > 0) {
    console.log("\nExisting SHOP records:");
    for (const doc of allShopDocs.sort((a, b) =>
      (Number(a.get("displayOrder")) || 999) - (Number(b.get("displayOrder")) || 999)
    )) {
      const data = doc.data() || {};
      const valid = data.active === true && data.isDemo === true
        && typeof data.serviceId === "string"
        && typeof data.providerCode === "string"
        && typeof data.providerName === "string"
        && typeof data.title === "string"
        && Number.isSafeInteger(data.priceVnd);
      console.log((valid ? "OK      " : "INVALID ") + doc.id
        + " | " + (data.title || "(missing title)")
        + " | " + (Number(data.priceVnd) || 0) + " VND"
        + " | active=" + data.active
        + " | isDemo=" + data.isDemo);
    }
  } else {
    console.log("Không tìm thấy document category=SHOP trong utility_catalog.");
  }

  const providerById = new Map(PROVIDERS.map(item => [item.serviceId, item]));
  let created = 0;
  let skipped = 0;
  let planned = 0;

  console.log("\nTARGET SHOP PRODUCTS (" + PRODUCTS.length + " total)");
  for (const product of PRODUCTS) {
    const provider = providerById.get(product.provider);
    const ref = db.collection("utility_catalog").doc(product.id);
    const existing = await ref.get();
    if (existing.exists) {
      if (!validateProduct(existing.data(), product, provider)) {
        throw new Error(
          "utility_catalog/" + product.id
          + " đã tồn tại nhưng không khớp dữ liệu mong đợi. Script không ghi đè."
        );
      }
      skipped += 1;
      console.log("EXISTS " + product.id);
      continue;
    }

    if (CHECK_ONLY) {
      planned += 1;
      console.log("MISSING " + product.id + " • " + product.title);
    } else if (APPLY) {
      await ref.create(makeProductData(product, provider));
      created += 1;
      console.log("CREATED " + product.id + " • " + product.title);
    } else {
      planned += 1;
      console.log("PLAN " + product.id + " • " + product.title
        + " • " + product.priceVnd.toLocaleString("vi-VN") + " VND");
    }
  }

  console.log("\nSHOP CATALOG RESULT");
  console.log("Expected demo products: " + PRODUCTS.length);
  console.log("Already valid: " + skipped);
  console.log("Created: " + created);
  console.log("Planned/missing: " + planned);
  console.log("Malformed existing SHOP documents: " + malformedDocs.length);
  console.log("Provider documents planned/created: " + providerPlanned);
  console.log("No users, accounts, balances, orders, or transactions were modified.");

  if (CHECK_ONLY) {
    console.log("\nREAD-ONLY CHECK COMPLETE. No Firestore data was changed.");
  } else if (!APPLY) {
    console.log("\nDRY-RUN ONLY. Review the output, then run: npm run shop-catalog:apply");
  } else {
    console.log("\nAPPLY COMPLETE. Re-run npm run shop-catalog:check to verify the live catalogue.");
  }
}

main().catch(error => {
  console.error("\nSHOP CATALOG FAILED: " + error.message);
  process.exitCode = 1;
});
