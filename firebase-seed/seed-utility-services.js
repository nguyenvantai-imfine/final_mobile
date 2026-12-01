"use strict";

// T39 utility catalog + Internet bill seeder.
// Dry-run is the default. --apply creates only missing utility_catalog items
// and missing demo Internet BILL orders. It never changes balances or ledger rows.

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
const INTERNET_CODE = "DEMO-INTERNET-001";

async function loadAdmin() {
  const admin = require("firebase-admin");
  const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
    ? path.resolve(process.env.GOOGLE_APPLICATION_CREDENTIALS)
    : path.join(__dirname, "serviceAccountKey.json");
  if (!fs.existsSync(keyPath)) throw new Error("Không tìm thấy Service Account JSON: " + keyPath);
  const key = JSON.parse(fs.readFileSync(keyPath, "utf8"));
  if (key.project_id !== PROJECT_ID) {
    throw new Error("Service Account thuộc project " + key.project_id + ", không phải " + PROJECT_ID);
  }
  admin.initializeApp({ credential: admin.credential.cert(key), projectId: PROJECT_ID });
  return admin;
}

function dateStamp(date) {
  return String(date.getMonth() + 1).padStart(2, "0") + "/" + date.getFullYear();
}

function makeCatalogItem(id, category, service, title, description, priceVnd, displayOrder, details) {
  return {
    catalogItemId: id,
    category,
    serviceId: service.serviceId,
    providerCode: service.providerCode,
    providerName: service.providerName,
    title,
    description,
    priceVnd: Math.round(priceVnd),
    displayOrder,
    details: details || {},
    active: true,
    isDemo: true,
  };
}

async function main() {
  console.log("\nTDT BANK T39 UTILITY SERVICES SEED");
  console.log("Project: " + PROJECT_ID);
  console.log("Mode: " + (APPLY ? "APPLY" : "DRY-RUN"));
  if (PROJECT_ID !== "ebank-final") {
    throw new Error("Project ID không khớp project demo đã duyệt: " + PROJECT_ID);
  }

  const admin = await loadAdmin();
  const db = admin.firestore();
  const serviceIds = [
    "MOBILE_VIETTEL", "MOBILE_VINAPHONE",
    "FLIGHT_VNA", "FLIGHT_VJ", "HOTEL_DEMO",
    "MOVIE_CGV", "MOVIE_GALAXY", "SHOP_DEMO", "SHOP_TECH",
    "BILL_INTERNET"
  ];
  const serviceSnapshots = await Promise.all(serviceIds.map(id =>
    db.collection("service_catalog").doc(id).get()
  ));

  const services = new Map();
  for (let index = 0; index < serviceIds.length; index += 1) {
    const snapshot = serviceSnapshots[index];
    if (!snapshot.exists || snapshot.get("active") !== true || snapshot.get("isDemo") !== true) {
      throw new Error("Thiếu service_catalog active demo: " + serviceIds[index]);
    }
    services.set(serviceIds[index], {
      serviceId: serviceIds[index],
      category: snapshot.get("category"),
      providerCode: snapshot.get("providerCode"),
      providerName: snapshot.get("providerName"),
      basePrice: Number(snapshot.get("basePrice")),
    });
  }

  const items = [];
  const denominations = [50000, 100000, 200000, 500000];
  for (const serviceId of ["MOBILE_VIETTEL", "MOBILE_VINAPHONE"]) {
    const service = services.get(serviceId);
    for (let index = 0; index < denominations.length; index += 1) {
      const denomination = denominations[index];
      items.push(makeCatalogItem(
        "TOPUP_" + service.providerCode + "_" + denomination,
        "TOPUP", service,
        "Nạp " + service.providerName + " " + denomination.toLocaleString("vi-VN") + " đ",
        "Nạp tiền điện thoại trả trước • Mô phỏng",
        denomination, index + 1, { denominationVnd: denomination }
      ));
    }
  }

  const routes = [
    ["SGN_HAN", "TP. Hồ Chí Minh", "Hà Nội"],
    ["SGN_DAD", "TP. Hồ Chí Minh", "Đà Nẵng"],
  ];
  for (const serviceId of ["FLIGHT_VNA", "FLIGHT_VJ"]) {
    const service = services.get(serviceId);
    routes.forEach((route, index) => {
      items.push(makeCatalogItem(
        "FLIGHT_" + service.providerCode + "_" + route[0],
        "FLIGHT", service,
        route[1] + " → " + route[2],
        "Vé máy bay nội địa • Hạng phổ thông • Giá mỗi hành khách",
        service.basePrice, index + 1,
        { originCity: route[1], destinationCity: route[2], cabin: "ECONOMY" }
      ));
    });
  }

  const hotel = services.get("HOTEL_DEMO");
  items.push(makeCatalogItem("HOTEL_TDT_CENTRAL", "HOTEL", hotel,
    "TDT Central Hotel", "Phòng Deluxe • Giá mỗi đêm",
    hotel.basePrice, 1, { hotelName: "TDT Central Hotel", city: "TP. Hồ Chí Minh", roomType: "DELUXE" }));
  items.push(makeCatalogItem("HOTEL_TDT_RIVERSIDE", "HOTEL", hotel,
    "TDT Riverside Hotel", "Phòng Superior • Giá mỗi đêm",
    hotel.basePrice + 250000, 2, { hotelName: "TDT Riverside Hotel", city: "TP. Hồ Chí Minh", roomType: "SUPERIOR" }));

  const movieOptions = [
    ["MOVIE_CGV_PLANET", "MOVIE_CGV", "Hành Tinh Xanh", "CGV Vincom Đồng Khởi"],
    ["MOVIE_CGV_JOURNEY", "MOVIE_CGV", "Chuyến Tàu Kỳ Bí", "CGV Landmark 81"],
    ["MOVIE_GALAXY_PLANET", "MOVIE_GALAXY", "Hành Tinh Xanh", "Galaxy Nguyễn Du"],
    ["MOVIE_GALAXY_JOURNEY", "MOVIE_GALAXY", "Chuyến Tàu Kỳ Bí", "Galaxy Tân Bình"],
  ];
  movieOptions.forEach((option, index) => {
    const service = services.get(option[1]);
    items.push(makeCatalogItem(option[0], "MOVIE", service,
      option[2], "Vé 2D tiêu chuẩn • Giá mỗi ghế",
      service.basePrice, index + 1,
      { movieTitle: option[2], cinemaName: option[3], format: "2D" }));
  });

  const shopOptions = [
    ["SHOP_MART_RICE_COOKER", "SHOP_DEMO", "Nồi cơm điện gia dụng", "Sản phẩm gia dụng demo", 450000],
    ["SHOP_MART_AIR_FRYER", "SHOP_DEMO", "Nồi chiên không dầu", "Sản phẩm gia dụng demo", 1050000],
    ["SHOP_TECH_POWERBANK", "SHOP_TECH", "Pin sạc dự phòng", "Phụ kiện công nghệ demo", 450000],
    ["SHOP_TECH_HEADPHONE", "SHOP_TECH", "Tai nghe không dây", "Phụ kiện công nghệ demo", 1250000],
  ];
  shopOptions.forEach((option, index) => {
    const service = services.get(option[1]);
    items.push(makeCatalogItem(option[0], "SHOP", service,
      option[2], option[3], option[4], index + 1,
      { productName: option[2], sku: option[0] }));
  });

  const usersSnapshot = await db.collection("users")
    .where("role", "==", "CUSTOMER").get();
  const customers = usersSnapshot.docs.filter(doc =>
    doc.get("status") === "ACTIVE" && doc.get("isDemo") === true
  );
  const now = new Date();
  console.log("Utility catalog items expected: " + items.length);
  console.log("Active demo Customers for Internet bills: " + customers.length);
  console.log("Internet bill customer code: " + INTERNET_CODE);

  if (!APPLY) {
    console.log("DRY-RUN: chưa ghi dữ liệu. Chạy npm run utility-services:apply để tạo dữ liệu còn thiếu.");
    return;
  }

  let catalogCreated = 0;
  let catalogSkipped = 0;
  for (const item of items) {
    const ref = db.collection("utility_catalog").doc(item.catalogItemId);
    try {
      await ref.create(item);
      catalogCreated += 1;
    } catch (error) {
      if (error.code === 6 || error.code === "already-exists") catalogSkipped += 1;
      else throw error;
    }
  }

  let billsCreated = 0;
  let billsSkipped = 0;
  const internetService = services.get("BILL_INTERNET");
  for (let index = 0; index < customers.length; index += 1) {
    const customer = customers[index];
    const orderId = "T39-INTERNET-" + customer.id;
    const bill = {
      ownerUid: customer.id,
      serviceId: "BILL_INTERNET",
      type: "BILL",
      itemId: "BILL_INTERNET",
      itemTitle: "Hóa đơn Internet",
      providerName: internetService.providerName,
      customerCode: INTERNET_CODE,
      period: dateStamp(now),
      dueDate: admin.firestore.Timestamp.fromDate(new Date(now.getTime() + 15 * 86400000)),
      quantity: 1,
      unitPrice: 220000,
      total: 220000,
      status: "UNPAID",
      transactionId: null,
      details: {
        demo: true,
        customerName: customer.get("fullName") || "Khách hàng demo",
        serviceAddress: customer.get("address") || "TP. Hồ Chí Minh (dữ liệu mô phỏng)",
        packageName: "Internet cáp quang Demo 300 Mbps",
        reference: "NET-" + String(index + 1).padStart(3, "0"),
      },
      createdAt: admin.firestore.Timestamp.fromDate(now),
      isDemo: true,
    };
    try {
      await db.collection("orders").doc(orderId).create(bill);
      billsCreated += 1;
    } catch (error) {
      if (error.code === 6 || error.code === "already-exists") billsSkipped += 1;
      else throw error;
    }
  }

  console.log("\nT39 UTILITY SERVICES SEED COMPLETE");
  console.log("Catalog created: " + catalogCreated);
  console.log("Catalog skipped (already existed): " + catalogSkipped);
  console.log("Internet bills created: " + billsCreated);
  console.log("Internet bills skipped (already existed): " + billsSkipped);
  console.log("Collections written: utility_catalog, orders");
  console.log("Accounts and transactions were not modified.");
}

main().catch(error => {
  console.error("\nT39 SEED FAILED: " + error.message);
  process.exitCode = 1;
});
