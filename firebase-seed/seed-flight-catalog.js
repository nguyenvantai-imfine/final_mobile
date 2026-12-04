"use strict";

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
const FLIGHTS = [
  {
    id: "FLIGHT_VNA_SGN_HAN_SCHEDULE",
    serviceId: "FLIGHT_VNA",
    providerCode: "VNA",
    providerName: "Vietnam Airlines",
    flightCode: "VN210",
    originCity: "TP. Hồ Chí Minh",
    destinationCity: "Hà Nội",
    economy: 1850000,
  },
  {
    id: "FLIGHT_VNA_SGN_DAD_SCHEDULE",
    serviceId: "FLIGHT_VNA",
    providerCode: "VNA",
    providerName: "Vietnam Airlines",
    flightCode: "VN124",
    originCity: "TP. Hồ Chí Minh",
    destinationCity: "Đà Nẵng",
    economy: 1450000,
  },
  {
    id: "FLIGHT_VJ_SGN_HAN_SCHEDULE",
    serviceId: "FLIGHT_VJ",
    providerCode: "VJ",
    providerName: "VietJet Air",
    flightCode: "VJ126",
    originCity: "TP. Hồ Chí Minh",
    destinationCity: "Hà Nội",
    economy: 1250000,
  },
  {
    id: "FLIGHT_VJ_SGN_DAD_SCHEDULE",
    serviceId: "FLIGHT_VJ",
    providerCode: "VJ",
    providerName: "VietJet Air",
    flightCode: "VJ634",
    originCity: "TP. Hồ Chí Minh",
    destinationCity: "Đà Nẵng",
    economy: 950000,
  },
];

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

function dateString(date) {
  return date.toISOString().slice(0, 10);
}

function buildItem(spec) {
  const dates = [];
  const start = new Date();
  start.setUTCHours(0, 0, 0, 0);
  for (let day = 1; day <= 45; day += 1) {
    const date = new Date(start);
    date.setUTCDate(start.getUTCDate() + day);
    dates.push(dateString(date));
  }
  const seatLayout = [];
  for (const row of ["A", "B", "C", "D", "E"]) {
    for (let seat = 1; seat <= 6; seat += 1) {
      seatLayout.push(row + String(seat).padStart(2, "0"));
    }
  }
  const blockedSeats = ["A03", "B04", "D02", "E06"];
  const availableSeats = seatLayout.filter(seat => !blockedSeats.includes(seat));
  const farePrices = {
    ECONOMY: spec.economy,
    PREMIUM_ECONOMY: Math.round(spec.economy * 1.45),
    BUSINESS: Math.round(spec.economy * 2.25),
  };
  return {
    catalogItemId: spec.id,
    category: "FLIGHT",
    serviceId: spec.serviceId,
    providerCode: spec.providerCode,
    providerName: spec.providerName,
    title: spec.originCity + " → " + spec.destinationCity + " • " + spec.flightCode,
    description: "Chuyến bay nội địa • Chọn ngày, giờ, hạng vé và ghế",
    priceVnd: farePrices.ECONOMY,
    displayOrder: FLIGHTS.indexOf(spec) + 1,
    details: {
      scheduleVersion: 1,
      flightCode: spec.flightCode,
      originCity: spec.originCity,
      destinationCity: spec.destinationCity,
      availableDates: dates,
      departureTimes: ["06:30", "09:15", "13:20", "18:45"],
      arrivalByDeparture: {
        "06:30": "08:40",
        "09:15": "11:25",
        "13:20": "15:30",
        "18:45": "20:55",
      },
      fareClasses: ["ECONOMY", "PREMIUM_ECONOMY", "BUSINESS"],
      farePrices,
      seatLayout,
      availableSeats,
      blockedSeats,
    },
    active: true,
    isDemo: true,
  };
}

async function main() {
  if (PROJECT_ID !== "ebank-final") throw new Error("Project ID không khớp project demo ebank-final.");
  const admin = await loadAdmin();
  const db = admin.firestore();
  console.log("\nTDT BANK FLIGHT CATALOG SEED");
  console.log("Project: " + PROJECT_ID);
  console.log("Mode: " + (APPLY ? "APPLY" : "DRY-RUN"));

  for (const spec of FLIGHTS) {
    const serviceRef = db.collection("service_catalog").doc(spec.serviceId);
    const service = await serviceRef.get();
    if (!service.exists
        || service.get("active") !== true
        || service.get("isDemo") !== true
        || service.get("category") !== "FLIGHT"
        || service.get("providerCode") !== spec.providerCode
        || service.get("providerName") !== spec.providerName) {
      throw new Error("Service flight không tồn tại hoặc không khớp: " + spec.serviceId);
    }
  }

  let created = 0;
  let exists = 0;
  for (const spec of FLIGHTS) {
    const ref = db.collection("utility_catalog").doc(spec.id);
    const snapshot = await ref.get();
    const item = buildItem(spec);
    if (snapshot.exists) {
      const details = snapshot.get("details") || {};
      const same = snapshot.get("category") === "FLIGHT"
        && snapshot.get("serviceId") === item.serviceId
        && snapshot.get("providerCode") === item.providerCode
        && snapshot.get("title") === item.title
        && details.flightCode === item.details.flightCode
        && details.scheduleVersion === 1;
      if (!same) throw new Error("Flight catalog đã tồn tại nhưng không khớp: " + spec.id);
      console.log("EXISTS " + spec.id);
      exists += 1;
      continue;
    }
    console.log((APPLY ? "CREATE " : "PLAN   ") + spec.id
      + " | " + spec.providerName + " | " + spec.originCity
      + " → " + spec.destinationCity + " | " + item.details.availableDates.length + " ngày"
      + " | ECONOMY " + item.priceVnd.toLocaleString("vi-VN") + " VND");
    if (APPLY) await ref.create(item);
    created += 1;
  }
  console.log("\nFlight catalogue records planned/created: " + created);
  console.log("Existing valid records: " + exists);
  console.log("Mode: " + (APPLY ? "APPLY COMPLETE" : "DRY-RUN ONLY; no data written"));
}

main().catch(error => {
  console.error("\nFLIGHT CATALOG SEED FAILED: " + error.message);
  process.exitCode = 1;
});
