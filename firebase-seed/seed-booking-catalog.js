"use strict";

// Adds safe sample catalog rows for hotel rooms and cinema showtimes.
// It never changes accounts, transactions, orders, service_catalog or existing catalog rows.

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
    if ((value.startsWith('"') && value.endsWith('"'))
        || (value.startsWith("'") && value.endsWith("'"))) {
      value = value.slice(1, -1);
    }
    if (process.env[key] === undefined) process.env[key] = value;
  }
}
loadEnvFile(path.join(__dirname, ".env"));

const APPLY = process.argv.includes("--apply");
const PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "ebank-final";
const EXPECTED_SERVICES = {
  HOTEL_DEMO: { category: "HOTEL", providerCode: "TDT_STAY", providerName: "TDT Stay" },
  MOVIE_CGV: { category: "MOVIE", providerCode: "CGV", providerName: "CGV Cinemas" },
  MOVIE_GALAXY: { category: "MOVIE", providerCode: "GALAXY", providerName: "Galaxy Cinema" }
};
const SHOWTIMES = ["09:30", "12:45", "16:00", "19:15", "21:30"];
const SEAT_LAYOUT = [];
for (const row of ["A", "B", "C", "D", "E"]) {
  for (let number = 1; number <= 5; number += 1) {
    SEAT_LAYOUT.push(row + String(number).padStart(2, "0"));
  }
}
const BLOCKED_SEATS = ["B03", "C04", "D02"];
const AVAILABLE_SEATS = SEAT_LAYOUT.filter(seat => !BLOCKED_SEATS.includes(seat));

function formatVnd(value) {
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

function makeItem(id, category, service, title, description, priceVnd, displayOrder, details) {
  return {
    catalogItemId: id,
    category,
    serviceId: service.serviceId,
    providerCode: service.providerCode,
    providerName: service.providerName,
    title,
    description,
    priceVnd,
    displayOrder,
    details,
    active: true,
    isDemo: true
  };
}

function sameList(left, right) {
  return Array.isArray(left) && Array.isArray(right)
    && left.length === right.length
    && left.every((value, index) => value === right[index]);
}

function validExisting(current, expected) {
  if (!current
      || current.category !== expected.category
      || current.serviceId !== expected.serviceId
      || current.providerCode !== expected.providerCode
      || current.providerName !== expected.providerName
      || current.title !== expected.title
      || current.priceVnd !== expected.priceVnd
      || current.active !== true
      || current.isDemo !== true) return false;

  const a = current.details || {};
  const b = expected.details || {};
  for (const key of ["hotelName", "city", "roomType", "maxGuests",
    "movieTitle", "cinemaName", "format"]) {
    if (b[key] !== undefined && a[key] !== b[key]) return false;
  }
  for (const key of ["showtimes", "seatLayout", "availableSeats", "blockedSeats"]) {
    if (b[key] !== undefined && !sameList(a[key], b[key])) return false;
  }
  return true;
}

async function main() {
  console.log("\nTDT BANK HOTEL & MOVIE BOOKING CATALOG");
  console.log("Project: " + PROJECT_ID);
  console.log("Mode: " + (APPLY ? "APPLY" : "DRY-RUN"));
  if (PROJECT_ID !== "ebank-final") {
    throw new Error("Project ID không khớp project demo đã cấu hình: " + PROJECT_ID);
  }

  const admin = await loadAdmin();
  const db = admin.firestore();
  const services = {};

  for (const [serviceId, expected] of Object.entries(EXPECTED_SERVICES)) {
    const snapshot = await db.collection("service_catalog").doc(serviceId).get();
    if (!snapshot.exists) {
      throw new Error("Thiếu service_catalog/" + serviceId + ". Không tự tạo hoặc sửa service.");
    }
    const data = snapshot.data() || {};
    if (data.active !== true || data.isDemo !== true
        || data.category !== expected.category
        || data.providerCode !== expected.providerCode
        || data.providerName !== expected.providerName) {
      throw new Error("service_catalog/" + serviceId + " không khớp cấu hình demo đã duyệt.");
    }
    services[serviceId] = { serviceId, ...expected };
  }

  const items = [];
  const hotelRows = [
    ["HOTEL_CENTRAL_STANDARD_OTP", "TDT Central Hotel", "TP. Hồ Chí Minh",
      "STANDARD", "Phòng Standard • 1 giường đôi", 650000, 2],
    ["HOTEL_CENTRAL_DELUXE_OTP", "TDT Central Hotel", "TP. Hồ Chí Minh",
      "DELUXE", "Phòng Deluxe • Hướng thành phố", 920000, 3],
    ["HOTEL_RIVERSIDE_SUPERIOR_OTP", "TDT Riverside Hotel", "TP. Hồ Chí Minh",
      "SUPERIOR", "Phòng Superior • 2 giường đơn", 820000, 2],
    ["HOTEL_RIVERSIDE_RIVER_VIEW_OTP", "TDT Riverside Hotel", "TP. Hồ Chí Minh",
      "RIVER_VIEW", "Phòng River View Suite • Ban công hướng sông", 1250000, 4]
  ];

  hotelRows.forEach((row, index) => {
    const [id, hotelName, city, roomType, roomTitle, price, maxGuests] = row;
    items.push(makeItem(
      id, "HOTEL", services.HOTEL_DEMO,
      hotelName + " • " + roomTitle,
      roomTitle + " • Giá mỗi đêm",
      price, index + 1,
      { hotelName, city, roomType, maxGuests }
    ));
  });

  const cinemaRows = [
    ["MOVIE_CGV_VINCOM_PLANET", "MOVIE_CGV", "CGV Vincom Đồng Khởi",
      "Hành Tinh Xanh", 115000],
    ["MOVIE_CGV_VINCOM_JOURNEY", "MOVIE_CGV", "CGV Vincom Đồng Khởi",
      "Chuyến Tàu Kỳ Bí", 125000],
    ["MOVIE_CGV_LANDMARK_PLANET", "MOVIE_CGV", "CGV Landmark 81",
      "Hành Tinh Xanh", 115000],
    ["MOVIE_CGV_LANDMARK_JOURNEY", "MOVIE_CGV", "CGV Landmark 81",
      "Chuyến Tàu Kỳ Bí", 125000],
    ["MOVIE_GALAXY_NGUYENDU_PLANET", "MOVIE_GALAXY", "Galaxy Nguyễn Du",
      "Hành Tinh Xanh", 105000],
    ["MOVIE_GALAXY_NGUYENDU_JOURNEY", "MOVIE_GALAXY", "Galaxy Nguyễn Du",
      "Chuyến Tàu Kỳ Bí", 115000],
    ["MOVIE_GALAXY_TANBINH_PLANET", "MOVIE_GALAXY", "Galaxy Tân Bình",
      "Hành Tinh Xanh", 105000],
    ["MOVIE_GALAXY_TANBINH_JOURNEY", "MOVIE_GALAXY", "Galaxy Tân Bình",
      "Chuyến Tàu Kỳ Bí", 115000]
  ];

  cinemaRows.forEach((row, index) => {
    const [id, serviceId, cinemaName, movieTitle, price] = row;
    const service = services[serviceId];
    items.push(makeItem(
      id, "MOVIE", service,
      movieTitle + " • " + cinemaName,
      "Phim 2D tiêu chuẩn • Giá mỗi ghế",
      price, index + 1,
      {
        movieTitle,
        cinemaName,
        format: "2D",
        showtimes: SHOWTIMES,
        seatLayout: SEAT_LAYOUT,
        availableSeats: AVAILABLE_SEATS,
        blockedSeats: BLOCKED_SEATS
      }
    ));
  });

  let created = 0;
  let existing = 0;
  let planned = 0;
  for (const item of items) {
    const ref = db.collection("utility_catalog").doc(item.catalogItemId);
    const snapshot = await ref.get();
    if (snapshot.exists) {
      if (!validExisting(snapshot.data(), item)) {
        throw new Error("Catalog đã tồn tại nhưng khác cấu hình: " + item.catalogItemId
          + ". Script không tự ghi đè dữ liệu.");
      }
      existing += 1;
      console.log("EXISTS  " + item.catalogItemId);
      continue;
    }

    if (APPLY) {
      await ref.create(item);
      created += 1;
      console.log("CREATED " + item.catalogItemId);
    } else {
      planned += 1;
      console.log("PLAN    " + item.catalogItemId);
    }
  }

  console.log("\nBOOKING CATALOG RESULT");
  console.log("Hotels / room types: 4");
  console.log("Cinema / movie combinations: 8");
  console.log("Created: " + created);
  console.log("Already valid: " + existing);
  console.log("Planned only: " + planned);
  console.log("Expected total: " + items.length + " catalog documents (4 room types + 8 movie showings)");
  console.log("Collections read: service_catalog, utility_catalog");
  console.log("No account, transaction, order or existing catalog documents were modified.");
  if (!APPLY) {
    console.log("DRY-RUN only. Run npm run booking-catalog:apply to create missing rows.");
  }
}

main().catch(error => {
  console.error("\nBOOKING CATALOG FAILED: " + error.message);
  process.exitCode = 1;
});
