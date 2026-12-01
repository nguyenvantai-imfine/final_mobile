"use strict";

// Idempotent T39 utility seed.
// Creates only missing supplemental service_catalog docs, utility_catalog items,
// and demo Internet/Tuition/TV BILL orders. Never changes accounts or transactions.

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

function serviceData(admin, spec, displayOrder) {
  return {
    serviceId: spec.serviceId,
    category: spec.category,
    providerCode: spec.providerCode,
    providerName: spec.providerName,
    title: spec.title,
    basePrice: spec.basePrice,
    active: true,
    displayOrder,
    details: spec.details || {},
    updatedAt: admin.firestore.Timestamp.now(),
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

  // These four providers are intentionally added here rather than re-running
  // the root seed, which also seeds users, accounts, transactions and balances.
  const supplementalServices = [
    {
      serviceId: "GIFT_DEMO", category: "GIFT", providerCode: "TDT_GIFT",
      providerName: "TDT Gift", title: "Quà tặng điện tử demo",
      basePrice: 100000, details: { productType: "E_VOUCHER" }
    },
    {
      serviceId: "INSURANCE_DEMO", category: "INSURANCE", providerCode: "TDT_INSURANCE",
      providerName: "TDT Insurance", title: "Bảo hiểm demo",
      basePrice: 350000, details: { productType: "PERSONAL_AND_TRAVEL" }
    },
    {
      serviceId: "BILL_TUITION", category: "BILL", providerCode: "TDT_TUITION",
      providerName: "Đại học TDT", title: "Thanh toán học phí",
      basePrice: 2500000, details: { billType: "TUITION" }
    },
    {
      serviceId: "BILL_TV", category: "BILL", providerCode: "TDT_TV",
      providerName: "TDT Television", title: "Thanh toán truyền hình",
      basePrice: 180000, details: { billType: "TV" }
    },
  ];
  const supplementalById = new Map(supplementalServices.map(item => [item.serviceId, item]));

  const serviceIds = [
    "MOBILE_VIETTEL", "MOBILE_VINAPHONE",
    "FLIGHT_VNA", "FLIGHT_VJ", "HOTEL_DEMO",
    "MOVIE_CGV", "MOVIE_GALAXY", "SHOP_DEMO", "SHOP_TECH",
    "BILL_INTERNET",
    ...supplementalServices.map(item => item.serviceId),
  ];

  const services = new Map();
  let serviceCreated = 0;
  let serviceSkipped = 0;
  for (let index = 0; index < serviceIds.length; index += 1) {
    const serviceId = serviceIds[index];
    const ref = db.collection("service_catalog").doc(serviceId);
    const snapshot = await ref.get();
    const supplemental = supplementalById.get(serviceId);

    if (snapshot.exists) {
      if (snapshot.get("active") !== true || snapshot.get("isDemo") !== true) {
        throw new Error("Service không active/demo hoặc không đúng cấu hình: " + serviceId);
      }
      const service = {
        serviceId,
        category: snapshot.get("category"),
        providerCode: snapshot.get("providerCode"),
        providerName: snapshot.get("providerName"),
        basePrice: Number(snapshot.get("basePrice")),
      };
      if (supplemental && (service.category !== supplemental.category
          || service.providerCode !== supplemental.providerCode
          || service.providerName !== supplemental.providerName)) {
        throw new Error("Service catalog đã tồn tại nhưng không khớp cấu hình T39: " + serviceId);
      }
      services.set(serviceId, service);
      serviceSkipped += supplemental ? 1 : 0;
      continue;
    }

    if (!supplemental) {
      throw new Error("Thiếu service_catalog active demo: " + serviceId);
    }

    if (APPLY) {
      await ref.create(serviceData(admin, supplemental, 13 + supplementalServices.indexOf(supplemental)));
      serviceCreated += 1;
    } else {
      serviceCreated += 1; // Planned creation in dry-run only.
    }
    services.set(serviceId, {
      serviceId: supplemental.serviceId,
      category: supplemental.category,
      providerCode: supplemental.providerCode,
      providerName: supplemental.providerName,
      basePrice: supplemental.basePrice,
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

  const gift = services.get("GIFT_DEMO");
  items.push(makeCatalogItem("GIFT_TDT_VOUCHER_100K", "GIFT", gift,
    "Voucher mua sắm 100.000 đ", "E-voucher quà tặng demo",
    100000, 1, { voucherName: "Voucher mua sắm 100.000 đ", voucherValue: 100000 }));
  items.push(makeCatalogItem("GIFT_TDT_COFFEE_200K", "GIFT", gift,
    "Voucher cà phê 200.000 đ", "E-voucher quà tặng demo",
    200000, 2, { voucherName: "Voucher cà phê 200.000 đ", voucherValue: 200000 }));

  const insurance = services.get("INSURANCE_DEMO");
  items.push(makeCatalogItem("INSURANCE_ACCIDENT_12M", "INSURANCE", insurance,
    "An tâm cá nhân 12 tháng", "Gói bảo hiểm tai nạn cá nhân mô phỏng",
    350000, 1, { planName: "An tâm cá nhân 12 tháng", coverageType: "PERSONAL_ACCIDENT" }));
  items.push(makeCatalogItem("INSURANCE_TRAVEL_7D", "INSURANCE", insurance,
    "Du lịch nội địa 7 ngày", "Gói bảo hiểm du lịch mô phỏng",
    200000, 2, { planName: "Du lịch nội địa 7 ngày", coverageType: "TRAVEL" }));

  const usersSnapshot = await db.collection("users")
    .where("role", "==", "CUSTOMER").get();
  const customers = usersSnapshot.docs.filter(doc =>
    doc.get("status") === "ACTIVE" && doc.get("isDemo") === true
  );
  const now = new Date();
  const month = dateStamp(now);
  const billSpecs = [
    {
      serviceId: "BILL_INTERNET", orderPrefix: "T39-INTERNET",
      itemTitle: "Hóa đơn Internet", customerCode: "DEMO-INTERNET-001",
      period: month, total: 220000, daysUntilDue: 15,
      detail: (customer, index) => ({
        demo: true, customerName: customer.get("fullName") || "Khách hàng demo",
        serviceAddress: customer.get("address") || "TP. Hồ Chí Minh (dữ liệu mô phỏng)",
        packageName: "Internet cáp quang Demo 300 Mbps",
        reference: "NET-" + String(index + 1).padStart(3, "0"),
      })
    },
    {
      serviceId: "BILL_TUITION", orderPrefix: "T39-TUITION",
      itemTitle: "Hóa đơn học phí", customerCode: "DEMO-TUITION-001",
      period: "HK1/2026-2027", total: 2500000, daysUntilDue: 20,
      detail: (customer, index) => ({
        demo: true, customerName: customer.get("fullName") || "Sinh viên demo",
        studentCode: "DEMO-STUDENT-" + String(index + 1).padStart(3, "0"),
        semester: "Học kỳ I năm học 2026–2027",
        consumption: "Học phí và lệ phí học kỳ I",
      })
    },
    {
      serviceId: "BILL_TV", orderPrefix: "T39-TV",
      itemTitle: "Hóa đơn truyền hình", customerCode: "DEMO-TV-001",
      period: month, total: 180000, daysUntilDue: 15,
      detail: (customer, index) => ({
        demo: true, customerName: customer.get("fullName") || "Thuê bao demo",
        serviceAddress: customer.get("address") || "TP. Hồ Chí Minh (dữ liệu mô phỏng)",
        meterCode: "TV-" + String(index + 1).padStart(3, "0"),
        packageName: "Truyền hình số Premium Demo",
      })
    },
  ];

  console.log("Supplemental service documents planned: " + serviceCreated);
  console.log("Supplemental service documents already present: " + serviceSkipped);
  console.log("Utility catalog items expected: " + items.length);
  console.log("Active demo Customers for Internet/Tuition/TV bills: " + customers.length);
  console.log("Demo bill customer codes: Internet / Tuition / TV");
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
  for (let index = 0; index < customers.length; index += 1) {
    const customer = customers[index];
    for (const spec of billSpecs) {
      const service = services.get(spec.serviceId);
      const orderId = spec.orderPrefix + "-" + customer.id;
      const bill = {
        ownerUid: customer.id,
        serviceId: spec.serviceId,
        type: "BILL",
        itemId: spec.serviceId,
        itemTitle: spec.itemTitle,
        providerName: service.providerName,
        customerCode: spec.customerCode,
        period: spec.period,
        dueDate: admin.firestore.Timestamp.fromDate(new Date(now.getTime() + spec.daysUntilDue * 86400000)),
        quantity: 1,
        unitPrice: spec.total,
        total: spec.total,
        status: "UNPAID",
        transactionId: null,
        details: spec.detail(customer, index),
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
  }

  console.log("\nT39 UTILITY SERVICES SEED COMPLETE");
  console.log("Supplemental services created: " + serviceCreated);
  console.log("Utility catalog created: " + catalogCreated);
  console.log("Utility catalog skipped (already existed): " + catalogSkipped);
  console.log("Internet/Tuition/TV bills created: " + billsCreated);
  console.log("Bills skipped (already existed): " + billsSkipped);
  console.log("Collections written: service_catalog, utility_catalog, orders");
  console.log("Accounts and transactions were not modified.");
}

main().catch(error => {
  console.error("\nT39 SEED FAILED: " + error.message);
  process.exitCode = 1;
});
