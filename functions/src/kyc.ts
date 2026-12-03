import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import {
  RegisterCustomerKycInput,
  validateRegisterCustomerKycPayload
} from "./kyc-validation";

const REGION = "asia-southeast1";
const MAX_IMAGE_BYTES = 5 * 1024 * 1024;

function validateActiveOfficer(data: Record<string, unknown> | undefined): boolean {
  return !!data && data.role === "OFFICER" && data.status === "ACTIVE";
}

function validateActiveCustomer(data: Record<string, unknown> | undefined): boolean {
  return !!data && data.role === "CUSTOMER" && data.status === "ACTIVE";
}

function mapPayloadError(error: unknown): HttpsError {
  const code = error instanceof Error ? error.message : "INVALID_ARGUMENT";
  const messages: Record<string, string> = {
    INVALID_ARGUMENT: "Dữ liệu đăng ký eKYC không hợp lệ.",
    INVALID_CUSTOMER_UID: "Không xác định được khách hàng cần đăng ký.",
    INVALID_PHOTO_PATH: "Đường dẫn ảnh eKYC không hợp lệ.",
    INVALID_CHALLENGE_FLAG: "Khách hàng chưa hoàn tất chuỗi thao tác khuôn mặt demo."
  };
  return new HttpsError("invalid-argument", messages[code] || messages.INVALID_ARGUMENT);
}

/**
 * Trusted T33 registration endpoint.
 *
 * Android may upload the JPEG to the Officer-scoped Storage path, but only
 * this callable may create/update kyc/{customerUid}, mirror users.kycStatus,
 * and append the audit record. The client-provided challenge flag remains
 * demo-only and is not proof of identity or production-grade liveness.
 */
export const registerCustomerKyc = onCall({ region: REGION }, async (request) => {
  const officerUid = request.auth?.uid;
  if (!officerUid) {
    throw new HttpsError("unauthenticated", "Vui lòng đăng nhập lại.");
  }

  let input: RegisterCustomerKycInput;
  try {
    input = validateRegisterCustomerKycPayload(request.data);
  } catch (error) {
    throw mapPayloadError(error);
  }

  try {
    const authUser = await getAuth().getUser(officerUid);
    if (authUser.disabled) {
      throw new HttpsError("permission-denied", "Tài khoản Officer đã bị vô hiệu hóa.");
    }
  } catch (error) {
    if (error instanceof HttpsError) throw error;
    throw new HttpsError("unauthenticated", "Không xác minh được tài khoản Officer.");
  }

  const db = getFirestore();
  const officerRef = db.collection("users").doc(officerUid);
  const customerRef = db.collection("users").doc(input.customerUid);
  const kycRef = db.collection("kyc").doc(input.customerUid);

  const [officerSnapshot, customerSnapshot] = await Promise.all([
    officerRef.get(),
    customerRef.get()
  ]);

  if (!validateActiveOfficer(officerSnapshot.data())) {
    throw new HttpsError("permission-denied", "Chỉ Officer đang hoạt động mới được đăng ký eKYC.");
  }
  if (!customerSnapshot.exists || !validateActiveCustomer(customerSnapshot.data())) {
    throw new HttpsError("failed-precondition", "Khách hàng không tồn tại hoặc không còn hoạt động.");
  }

  const imageFile = getStorage().bucket().file(input.photoPath);
  let objectMetadata: { size?: string; contentType?: string; name?: string };
  try {
    const [metadata] = await imageFile.getMetadata();
    objectMetadata = metadata as { size?: string; contentType?: string; name?: string };
  } catch (error) {
    const storageCode = (error as { code?: string | number })?.code;
    if (storageCode === 404 || storageCode === "404") {
      throw new HttpsError("failed-precondition", "Không tìm thấy ảnh eKYC trên Firebase Storage. Vui lòng tải ảnh lên lại.");
    }
    console.error("registerCustomerKyc Storage metadata lookup failed", {
      officerUid,
      customerUid: input.customerUid,
      error
    });
    throw new HttpsError("internal", "Không thể xác minh ảnh eKYC trên Firebase Storage.");
  }

  const imageSize = Number(objectMetadata.size);
  if (objectMetadata.contentType !== "image/jpeg" ||
      !Number.isFinite(imageSize) ||
      imageSize <= 0 ||
      imageSize >= MAX_IMAGE_BYTES) {
    throw new HttpsError("invalid-argument", "Ảnh eKYC phải là JPEG và nhỏ hơn 5 MiB.");
  }

  const auditRef = db.collection("audit_logs").doc();
  try {
    return await db.runTransaction(async (transaction) => {
      const [currentOfficer, currentCustomer, currentKyc] = await Promise.all([
        transaction.get(officerRef),
        transaction.get(customerRef),
        transaction.get(kycRef)
      ]);

      if (!validateActiveOfficer(currentOfficer.data())) {
        throw new HttpsError("permission-denied", "Tài khoản Officer không còn quyền đăng ký eKYC.");
      }
      if (!currentCustomer.exists || !validateActiveCustomer(currentCustomer.data())) {
        throw new HttpsError("failed-precondition", "Khách hàng không còn ở trạng thái ACTIVE.");
      }

      const previous = currentKyc.data();
      const previousStatus = typeof previous?.status === "string"
        ? previous.status.toUpperCase()
        : "";

      if (currentKyc.exists && previousStatus === "PENDING") {
        if (previous?.photoPath === input.photoPath &&
            previous?.registeredBy === officerUid) {
          return {
            success: true,
            idempotent: true,
            customerUid: input.customerUid,
            status: "PENDING",
            photoPath: input.photoPath
          };
        }
        throw new HttpsError("already-exists", "Khách hàng đã có hồ sơ eKYC đang chờ duyệt.");
      }

      if (currentKyc.exists && previousStatus === "APPROVED") {
        throw new HttpsError("failed-precondition", "Hồ sơ eKYC của khách hàng đã được duyệt.");
      }

      if (currentKyc.exists && previousStatus !== "REJECTED") {
        throw new HttpsError("failed-precondition", "Trạng thái hồ sơ eKYC hiện tại không cho phép đăng ký lại.");
      }

      const before = currentKyc.exists
        ? { status: previousStatus || "UNKNOWN" }
        : { status: "NONE" };

      transaction.set(kycRef, {
        uid: input.customerUid,
        customerName: currentCustomer.get("fullName") || "",
        status: "PENDING",
        photoPath: input.photoPath,
        livenessPassed: input.livenessPassed,
        registeredBy: officerUid,
        createdAt: FieldValue.serverTimestamp()
      });

      transaction.update(customerRef, {
        kycStatus: "PENDING",
        updatedAt: FieldValue.serverTimestamp()
      });

      transaction.create(auditRef, {
        logId: auditRef.id,
        actorUid: officerUid,
        actorRole: "OFFICER",
        action: "REGISTER_KYC",
        targetType: "KYC",
        targetId: input.customerUid,
        detail: "Officer registered a Customer eKYC profile.",
        before,
        after: { status: "PENDING" },
        createdAt: FieldValue.serverTimestamp()
      });

      return {
        success: true,
        idempotent: false,
        customerUid: input.customerUid,
        status: "PENDING",
        photoPath: input.photoPath
      };
    });
  } catch (error) {
    // For deterministic state/permission rejections, delete the just-uploaded
    // object only when no canonical KYC document references it. Leave it in
    // place for transient/internal errors so the same request can be retried.
    if (error instanceof HttpsError &&
        ["already-exists", "failed-precondition", "permission-denied"].includes(error.code)) {
      try {
        const currentKyc = await kycRef.get();
        if (!currentKyc.exists || currentKyc.get("photoPath") !== input.photoPath) {
          await imageFile.delete({ ignoreNotFound: true });
        }
      } catch (cleanupError) {
        console.error("registerCustomerKyc upload cleanup failed", {
          customerUid: input.customerUid,
          error: cleanupError
        });
      }
    }

    if (error instanceof HttpsError) throw error;
    console.error("registerCustomerKyc transaction failed", {
      officerUid,
      customerUid: input.customerUid,
      error
    });
    throw new HttpsError("internal", "Không thể lưu hồ sơ eKYC lúc này. Vui lòng thử lại.");
  }
});
