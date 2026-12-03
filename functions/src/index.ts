import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { CustomerProfileInput, normalizeVietnamPhone, validateCustomerProfilePayload } from "./profile";

initializeApp();

const REGION = "asia-southeast1";

export const updateCustomerProfile = onCall({ region: REGION }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) {
    throw new HttpsError("unauthenticated", "Vui lòng đăng nhập lại.");
  }

  let input: CustomerProfileInput;
  try {
    input = validateCustomerProfilePayload(request.data);
  } catch (error) {
    const code = error instanceof Error ? error.message : "INVALID_ARGUMENT";
    const messages: Record<string, string> = {
      INVALID_ARGUMENT: "Dữ liệu hồ sơ không hợp lệ.",
      INVALID_FULL_NAME: "Họ và tên phải từ 2 đến 80 ký tự.",
      INVALID_PHONE: "Số điện thoại Việt Nam không hợp lệ.",
      INVALID_ADDRESS: "Địa chỉ phải từ 5 đến 200 ký tự."
    };
    throw new HttpsError("invalid-argument", messages[code] || messages.INVALID_ARGUMENT);
  }

  const authUser = await getAuth().getUser(uid);
  if (authUser.disabled) {
    throw new HttpsError("permission-denied", "Tài khoản Firebase Authentication đã bị vô hiệu hóa.");
  }
  if (!authUser.email) {
    throw new HttpsError("failed-precondition", "Tài khoản chưa có email đăng nhập hợp lệ.");
  }

  const db = getFirestore();
  const userRef = db.collection("users").doc(uid);
  const newLookupRef = db.collection("login_lookup").doc("phone_" + input.phone);
  const auditRef = db.collection("audit_logs").doc();

  try {
    return await db.runTransaction(async (transaction) => {
      const userSnapshot = await transaction.get(userRef);
      if (!userSnapshot.exists) {
        throw new HttpsError("not-found", "Không tìm thấy hồ sơ người dùng.");
      }

      const profile = userSnapshot.data() || {};
      if (profile.role !== "CUSTOMER" || profile.status !== "ACTIVE") {
        throw new HttpsError("permission-denied", "Chỉ khách hàng đang hoạt động mới được sửa hồ sơ.");
      }
      if (typeof profile.email !== "string" ||
          profile.email.toLowerCase() !== authUser.email!.toLowerCase()) {
        throw new HttpsError("failed-precondition", "Email hồ sơ không khớp với tài khoản Firebase Authentication.");
      }

      const oldPhone = normalizeVietnamPhone(profile.phone);
      const oldLookupRef = oldPhone
        ? db.collection("login_lookup").doc("phone_" + oldPhone)
        : null;

      const newLookupSnapshot = await transaction.get(newLookupRef);
      const oldLookupSnapshot = oldLookupRef && oldLookupRef.path !== newLookupRef.path
        ? await transaction.get(oldLookupRef)
        : null;

      if (newLookupSnapshot.exists && newLookupSnapshot.get("uid") !== uid) {
        throw new HttpsError("already-exists", "Số điện thoại này đã được sử dụng.");
      }

      const changedFields: string[] = [];
      if ((profile.fullName || "") !== input.fullName) changedFields.push("fullName");
      if ((profile.phone || "") !== input.phone) changedFields.push("phone");
      if ((profile.address || "") !== input.address) changedFields.push("address");

      if (changedFields.length > 0) {
        transaction.update(userRef, {
          fullName: input.fullName,
          phone: input.phone,
          address: input.address,
          updatedAt: FieldValue.serverTimestamp()
        });

        const isDemoAlias = profile.isDemo === true &&
          authUser.email!.toLowerCase().endsWith("@tdtbank.demo");
        transaction.set(newLookupRef, {
          uid,
          email: authUser.email,
          identifierType: "PHONE",
          normalizedValue: input.phone,
          status: profile.status,
          isDemo: isDemoAlias,
          updatedAt: FieldValue.serverTimestamp()
        });

        if (oldLookupRef && oldLookupRef.path !== newLookupRef.path &&
            oldLookupSnapshot?.exists && oldLookupSnapshot.get("uid") === uid) {
          transaction.delete(oldLookupRef);
        }

        transaction.create(auditRef, {
          logId: auditRef.id,
          actorUid: uid,
          actorRole: "CUSTOMER",
          action: "UPDATE_CUSTOMER_PROFILE",
          targetType: "USER",
          targetId: uid,
          detail: "Customer updated editable profile fields.",
          before: { changedFields },
          after: { changedFields },
          createdAt: FieldValue.serverTimestamp()
        });
      }

      return {
        success: true,
        changed: changedFields.length > 0,
        fullName: input.fullName,
        phone: input.phone,
        address: input.address
      };
    });
  } catch (error) {
    if (error instanceof HttpsError) throw error;
    console.error("updateCustomerProfile failed", { uid, error });
    throw new HttpsError("internal", "Không thể cập nhật hồ sơ lúc này. Vui lòng thử lại.");
  }
});

export { registerCustomerKyc, submitCustomerFaceKyc, reviewCustomerKyc } from "./kyc";

export {
  createCashTransactionChallenge,
  registerCashOtpFailure,
  executeCashTransaction
} from "./cashTransactions";


export {
  createOfficerCustomerProfile,
  updateOfficerCustomer,
  setOfficerCustomerStatus
} from "./customerManagement";
