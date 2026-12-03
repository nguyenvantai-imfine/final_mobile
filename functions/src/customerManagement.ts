import { randomInt } from "node:crypto";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

const REGION = "asia-southeast1";

async function requireOfficer(uid: string | undefined) {
  if (!uid) throw new HttpsError("unauthenticated", "Vui lòng đăng nhập lại.");
  const db = getFirestore();
  const snap = await db.collection("users").doc(uid).get();
  if (!snap.exists || snap.get("role") !== "OFFICER" || snap.get("status") !== "ACTIVE") {
    throw new HttpsError("permission-denied", "Chỉ giao dịch viên đang hoạt động mới được thực hiện thao tác này.");
  }
  return { db, officer: snap.data() || {} };
}

function validateProfile(data: any, creating: boolean) {
  const fullName = typeof data?.fullName === "string" ? data.fullName.trim() : "";
  const email = typeof data?.email === "string" ? data.email.trim().toLowerCase() : "";
  const phoneRaw = typeof data?.phone === "string" ? data.phone.trim().replace(/[\s\-().]/g, "") : "";
  const phone = phoneRaw.startsWith("+84") ? "0" + phoneRaw.slice(3)
    : phoneRaw.startsWith("84") && phoneRaw.length >= 10 ? "0" + phoneRaw.slice(2) : phoneRaw;
  const address = typeof data?.address === "string" ? data.address.trim() : "";
  if (fullName.length < 2 || fullName.length > 80) throw new HttpsError("invalid-argument", "Họ tên phải từ 2 đến 80 ký tự.");
  if (!/^\S+@\S+\.\S+$/.test(email) || email.length > 120) throw new HttpsError("invalid-argument", "Email không hợp lệ.");
  if (!/^0\d{9,10}$/.test(phone)) throw new HttpsError("invalid-argument", "Số điện thoại Việt Nam không hợp lệ.");
  if (address.length < 5 || address.length > 200) throw new HttpsError("invalid-argument", "Địa chỉ phải từ 5 đến 200 ký tự.");
  return { fullName, email, phone, address };
}

function audit(actorUid: string, action: string, targetId: string, detail: string,
               before: Record<string, unknown>, after: Record<string, unknown>) {
  return {
    logId: "",
    actorUid,
    actorRole: "OFFICER",
    action,
    targetType: "USER",
    targetId,
    detail,
    before,
    after,
    createdAt: FieldValue.serverTimestamp()
  };
}

export const createOfficerCustomerProfile = onCall({ region: REGION }, async (request) => {
  const { db } = await requireOfficer(request.auth?.uid);
  const actorUid = request.auth!.uid;
  const uid = typeof request.data?.uid === "string" ? request.data.uid.trim() : "";
  if (!uid) throw new HttpsError("invalid-argument", "Thiếu UID khách hàng.");
  const profile = validateProfile(request.data, true);
  const authUser = await getAuth().getUser(uid).catch(() => null);
  if (!authUser || authUser.email?.toLowerCase() !== profile.email) {
    throw new HttpsError("failed-precondition", "Email Firebase Authentication không khớp hồ sơ khách hàng.");
  }
  const userRef = db.collection("users").doc(uid);
  const accountNumber = Array.from({ length: 12 }, () => randomInt(0, 10)).join("");
  const accountId = "acc_" + accountNumber;
  const accountRef = db.collection("accounts").doc(accountId);
  const auditRef = db.collection("audit_logs").doc();
  const phoneLookupRef = db.collection("login_lookup").doc("phone_" + profile.phone);
  const accountLookupRef = db.collection("login_lookup").doc("acc_" + accountNumber);
  const isDemo = profile.email.endsWith("@tdtbank.demo");

  await db.runTransaction(async (tx) => {
    const [existingUser, existingPhone, existingAccount, existingAccountLookup] = await Promise.all([
      tx.get(userRef), tx.get(phoneLookupRef), tx.get(accountRef), tx.get(accountLookupRef)
    ]);
    if (existingUser.exists) throw new HttpsError("already-exists", "UID khách hàng đã tồn tại.");
    if (existingPhone.exists) throw new HttpsError("already-exists", "Số điện thoại đã được sử dụng.");
    if (existingAccount.exists || existingAccountLookup.exists) throw new HttpsError("already-exists", "Không tạo được số tài khoản, vui lòng thử lại.");

    tx.create(userRef, {
      fullName: profile.fullName, email: profile.email, phone: profile.phone,
      address: profile.address, accountNumber, role: "CUSTOMER", status: "ACTIVE",
      kycStatus: "PENDING", createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(), createdBy: actorUid, isDemo
    });
    tx.create(accountRef, {
      ownerUid: uid, number: accountNumber, type: "CHECKING", status: "ACTIVE",
      balance: 0, availableBalance: 0, holdAmount: 0,
      createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
    });
    if (isDemo) {
      tx.create(phoneLookupRef, {
        email: profile.email, role: "CUSTOMER", status: "ACTIVE", uid,
        identifierType: "PHONE", normalizedValue: profile.phone, isDemo: true
      });
      tx.create(accountLookupRef, {
        email: profile.email, role: "CUSTOMER", status: "ACTIVE", uid,
        identifierType: "ACCOUNT", normalizedValue: accountNumber, isDemo: true
      });
    }
    const log = audit(actorUid, "CREATE_CUSTOMER", uid, "Officer created customer and default checking account.",
      {}, { fullName: profile.fullName, email: profile.email, phone: profile.phone, accountNumber, status: "ACTIVE" });
    log.logId = auditRef.id;
    tx.create(auditRef, log);
  });

  return { success: true, uid, accountNumber, accountId };
});

export const updateOfficerCustomer = onCall({ region: REGION }, async (request) => {
  const { db } = await requireOfficer(request.auth?.uid);
  const actorUid = request.auth!.uid;
  const uid = typeof request.data?.uid === "string" ? request.data.uid.trim() : "";
  if (!uid) throw new HttpsError("invalid-argument", "Thiếu UID khách hàng.");
  const profile = validateProfile(request.data, false);
  const authUser = await getAuth().getUser(uid).catch(() => null);
  if (!authUser || authUser.email?.toLowerCase() !== profile.email) {
    throw new HttpsError("failed-precondition", "Email Firebase Authentication không khớp hồ sơ khách hàng.");
  }
  const userRef = db.collection("users").doc(uid);
  const auditRef = db.collection("audit_logs").doc();

  await db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    if (!userSnap.exists || userSnap.get("role") !== "CUSTOMER") {
      throw new HttpsError("not-found", "Không tìm thấy khách hàng.");
    }
    const before = userSnap.data() || {};
    const newPhoneRef = db.collection("login_lookup").doc("phone_" + profile.phone);
    const oldPhone = typeof before.phone === "string" ? before.phone : "";
    const oldPhoneRef = oldPhone ? db.collection("login_lookup").doc("phone_" + oldPhone) : null;
    const phoneSnap = await tx.get(newPhoneRef);
    const oldPhoneSnap = oldPhoneRef && oldPhone !== profile.phone ? await tx.get(oldPhoneRef) : null;
    if (phoneSnap.exists && phoneSnap.get("uid") !== uid) {
      throw new HttpsError("already-exists", "Số điện thoại đã được sử dụng.");
    }
    tx.update(userRef, {
      fullName: profile.fullName, phone: profile.phone, address: profile.address,
      updatedAt: FieldValue.serverTimestamp(), updatedBy: actorUid
    });
    if (before.isDemo === true) {
      tx.set(newPhoneRef, {
        uid, email: profile.email, role: "CUSTOMER", status: before.status || "ACTIVE",
        identifierType: "PHONE", normalizedValue: profile.phone, isDemo: true
      });
      if (oldPhoneRef && oldPhone !== profile.phone && oldPhoneSnap?.exists && oldPhoneSnap.get("uid") === uid) {
        tx.delete(oldPhoneRef);
      }
    }
    const log = audit(actorUid, "UPDATE_CUSTOMER", uid, "Officer updated customer profile.",
      { fullName: before.fullName || "", phone: oldPhone, address: before.address || "" },
      { fullName: profile.fullName, phone: profile.phone, address: profile.address });
    log.logId = auditRef.id;
    tx.create(auditRef, log);
  });
  return { success: true };
});

export const setOfficerCustomerStatus = onCall({ region: REGION }, async (request) => {
  const { db } = await requireOfficer(request.auth?.uid);
  const actorUid = request.auth!.uid;
  const uid = typeof request.data?.uid === "string" ? request.data.uid.trim() : "";
  const status = request.data?.status;
  const reason = typeof request.data?.reason === "string" ? request.data.reason.trim() : "";
  if (!uid || !["ACTIVE", "LOCKED"].includes(status) || reason.length < 5 || reason.length > 200) {
    throw new HttpsError("invalid-argument", "Trạng thái hoặc lý do khóa/mở khóa không hợp lệ.");
  }
  const userRef = db.collection("users").doc(uid);
  const auditRef = db.collection("audit_logs").doc();
  const userSnap = await userRef.get();
  if (!userSnap.exists || userSnap.get("role") !== "CUSTOMER") {
    throw new HttpsError("not-found", "Không tìm thấy khách hàng.");
  }
  const beforeStatus = userSnap.get("status") || "UNKNOWN";
  if (beforeStatus === status) return { success: true, changed: false };
  const email = userSnap.get("email");
  const phone = userSnap.get("phone");
  const accountNumber = userSnap.get("accountNumber");
  // Disable Firebase Authentication as well as the Firestore profile so a locked customer cannot sign in.
  await getAuth().updateUser(uid, { disabled: status === "LOCKED" });
  try {
    await db.runTransaction(async (tx) => {
      const current = await tx.get(userRef);
      if (!current.exists || current.get("role") !== "CUSTOMER") throw new HttpsError("not-found", "Không tìm thấy khách hàng.");
      tx.update(userRef, { status, updatedAt: FieldValue.serverTimestamp(), updatedBy: actorUid, statusReason: reason });
      if (current.get("isDemo") === true && typeof phone === "string") {
        tx.set(db.collection("login_lookup").doc("phone_" + phone), {
          uid, email, role: "CUSTOMER", status, identifierType: "PHONE", normalizedValue: phone, isDemo: true
        });
        if (typeof accountNumber === "string" && accountNumber) {
          tx.set(db.collection("login_lookup").doc("acc_" + accountNumber), {
            uid, email, role: "CUSTOMER", status, identifierType: "ACCOUNT", normalizedValue: accountNumber, isDemo: true
          });
        }
      }
      const log = audit(actorUid, status === "LOCKED" ? "LOCK_CUSTOMER" : "UNLOCK_CUSTOMER", uid,
        reason, { status: beforeStatus }, { status, reason, accountNumber: accountNumber || "" });
      log.logId = auditRef.id;
      tx.create(auditRef, log);
    });
  } catch (error) {
    await getAuth().updateUser(uid, { disabled: beforeStatus === "LOCKED" }).catch(() => undefined);
    throw error;
  }
  return { success: true, changed: true };
});
