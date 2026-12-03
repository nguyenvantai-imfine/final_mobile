import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { Blob, Buffer } from "node:buffer";
import { createHash } from "node:crypto";
import {
  RegisterCustomerKycInput,
  SubmitCustomerFaceKycInput,
  ReviewCustomerKycInput,
  validateRegisterCustomerKycPayload,
  validateCustomerFaceKycPayload,
  validateReviewCustomerKycPayload
} from "./kyc-validation";

const REGION = "asia-southeast1";
const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
const MAX_VIDEO_BYTES = 10 * 1024 * 1024;
const MAX_FACE_BASE64_CHARS = 400 * 1024;
const MAX_FACE_JPEG_BYTES = 300 * 1024;
const FPT_AI_API_KEY = defineSecret("FPT_AI_API_KEY");
const FACE_KYC_CONSENT_VERSION = "FACE_ONLY_V2_2026-12";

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


function parseProviderBoolean(value: unknown): boolean | null {
  if (typeof value === "boolean") return value;
  if (typeof value !== "string") return null;
  const normalized = value.trim().toLowerCase();
  if (normalized === "true") return true;
  if (normalized === "false") return false;
  return null;
}

function parseProviderNumber(value: unknown): number | null {
  if (typeof value !== "string" && typeof value !== "number") return null;
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : null;
}

function mapFaceKycPayloadError(error: unknown): HttpsError {
  const code = error instanceof Error ? error.message : "INVALID_ARGUMENT";
  const messages: Record<string, string> = {
    INVALID_ARGUMENT: "Dữ liệu gửi hồ sơ xác thực khuôn mặt không hợp lệ.",
    INVALID_CUSTOMER_UID: "Không xác định được tài khoản khách hàng.",
    INVALID_VIDEO_PATH: "Đường dẫn video khuôn mặt không hợp lệ.",
    CONSENT_REQUIRED: "Bạn cần đồng ý xử lý dữ liệu khuôn mặt trước khi gửi hồ sơ.",
    INVALID_CONSENT_VERSION: "Phiên bản nội dung đồng ý không hợp lệ."
  };
  return new HttpsError("invalid-argument", messages[code] || messages.INVALID_ARGUMENT);
}

interface FaceEvidenceSnapshot {
  faceBase64: string;
  width: number;
  height: number;
  jpegSizeBytes: number;
  mimeType: "image/jpeg";
  sha256: string;
}

/**
 * Read and validate the Customer's compact Firestore face image.
 * This image is review evidence only; it is not trusted as proof of identity.
 */
function validateFaceEvidenceSnapshot(
  data: Record<string, unknown> | undefined,
  customerUid: string
): FaceEvidenceSnapshot {
  const invalid = () => new HttpsError(
    "failed-precondition",
    "Không tìm thấy ảnh khuôn mặt Firestore hợp lệ. Vui lòng chụp và lưu lại ảnh."
  );
  if (!data || data.userId !== customerUid ||
      data.mimeType !== "image/jpeg" || data.schemaVersion !== 1) {
    throw invalid();
  }

  const faceBase64 = typeof data.faceBase64 === "string" ? data.faceBase64 : "";
  if (!faceBase64 || faceBase64.length > MAX_FACE_BASE64_CHARS ||
      faceBase64.length % 4 !== 0 ||
      !/^[A-Za-z0-9+/]+={0,2}$/.test(faceBase64)) {
    throw invalid();
  }

  const jpegBytes = Buffer.from(faceBase64, "base64");
  if (jpegBytes.length < 4 || jpegBytes.length > MAX_FACE_JPEG_BYTES ||
      jpegBytes.toString("base64") !== faceBase64 ||
      jpegBytes[0] !== 0xff || jpegBytes[1] !== 0xd8 || jpegBytes[2] !== 0xff ||
      jpegBytes[jpegBytes.length - 2] !== 0xff || jpegBytes[jpegBytes.length - 1] !== 0xd9) {
    throw invalid();
  }

  const width = data.width;
  const height = data.height;
  const jpegSizeBytes = data.jpegSizeBytes;
  if (typeof width !== "number" || !Number.isInteger(width) ||
      typeof height !== "number" || !Number.isInteger(height) ||
      width < 1 || width > 200 ||
      height < 1 || height > 200 ||
      jpegSizeBytes !== jpegBytes.length) {
    throw invalid();
  }

  const sha256 = createHash("sha256").update(jpegBytes).digest("hex");
  if (data.sha256 !== sha256) throw invalid();

  return {
    faceBase64,
    width: width as number,
    height: height as number,
    jpegSizeBytes: jpegBytes.length,
    mimeType: "image/jpeg",
    sha256
  };
}

function mapKycReviewPayloadError(error: unknown): HttpsError {
  const code = error instanceof Error ? error.message : "INVALID_ARGUMENT";
  const messages: Record<string, string> = {
    INVALID_ARGUMENT: "Dữ liệu xét duyệt hồ sơ không hợp lệ.",
    INVALID_CUSTOMER_UID: "Không xác định được khách hàng cần xét duyệt.",
    INVALID_DECISION: "Quyết định xét duyệt không hợp lệ.",
    INVALID_REVIEW_NOTE: "Khi từ chối, Officer phải nhập lý do từ 5 đến 500 ký tự."
  };
  return new HttpsError("invalid-argument", messages[code] || messages.INVALID_ARGUMENT);
}

/**
 * Customer-originated face-only KYC.
 *
 * The client stores a compact cropped JPEG/Base64 record in biometric_faces/{uid}
 * and uploads only its liveness video to private Firebase Storage. This callable
 * validates the Firestore image, snapshots it into the KYC record, validates the
 * video object, sends only the video to FPT AI Liveness (no CCCD image / no
 * face-match part), and creates a pending review record. The provider result
 * and the user-submitted face image are evidence for Officer review, not proof
 * of identity or an automatic identity approval.
 */
export const submitCustomerFaceKyc = onCall(
  { region: REGION, secrets: [FPT_AI_API_KEY], timeoutSeconds: 120, memory: "1GiB" },
  async (request) => {
    const customerUid = request.auth?.uid;
    if (!customerUid) {
      throw new HttpsError("unauthenticated", "Vui lòng đăng nhập để gửi hồ sơ.");
    }

    let input: SubmitCustomerFaceKycInput;
    try {
      input = validateCustomerFaceKycPayload(request.data, customerUid);
    } catch (error) {
      throw mapFaceKycPayloadError(error);
    }

    if (input.consentVersion !== FACE_KYC_CONSENT_VERSION) {
      throw new HttpsError("failed-precondition", "Nội dung đồng ý đã thay đổi. Vui lòng đọc và xác nhận lại.");
    }

    const db = getFirestore();
    const customerRef = db.collection("users").doc(customerUid);
    const kycRef = db.collection("kyc").doc(customerUid);

    const faceRef = db.collection("biometric_faces").doc(customerUid);
    const [authUser, customerSnapshot, currentKyc, faceSnapshot] = await Promise.all([
      getAuth().getUser(customerUid),
      customerRef.get(),
      kycRef.get(),
      faceRef.get()
    ]);

    if (authUser.disabled) {
      throw new HttpsError("permission-denied", "Tài khoản đã bị vô hiệu hóa.");
    }
    if (!authUser.email) {
      throw new HttpsError("failed-precondition", "Tài khoản Firebase hiện tại chưa có email liên hệ.");
    }
    if (!customerSnapshot.exists || !validateActiveCustomer(customerSnapshot.data())) {
      throw new HttpsError("permission-denied", "Chỉ khách hàng đang hoạt động mới được gửi hồ sơ.");
    }
    const profileEmail = customerSnapshot.get("email");
    if (typeof profileEmail === "string" &&
        profileEmail.trim().length > 0 &&
        profileEmail.toLowerCase() !== authUser.email.toLowerCase()) {
      throw new HttpsError("failed-precondition", "Email hồ sơ không khớp với email của tài khoản Firebase hiện tại.");
    }

    if (!faceSnapshot.exists) {
      throw new HttpsError("failed-precondition", "Bạn chưa lưu ảnh khuôn mặt vào Firestore. Vui lòng chụp lại.");
    }
    const faceEvidence = validateFaceEvidenceSnapshot(
      faceSnapshot.data() as Record<string, unknown> | undefined,
      customerUid
    );

    const existingStatus = String(currentKyc.get("status") || "").toUpperCase();
    const existingType = String(currentKyc.get("type") || "").toUpperCase();
    if (currentKyc.exists && existingStatus === "PENDING" && existingType === "FACE_ONLY") {
      if (currentKyc.get("videoPath") === input.videoPath &&
          currentKyc.get("faceImageSha256") === faceEvidence.sha256) {
        return {
          success: true,
          idempotent: true,
          customerUid,
          status: "PENDING",
          livenessStatus: currentKyc.get("livenessStatus") || "UNKNOWN",
          providerCode: currentKyc.get("providerCode") || ""
        };
      }
      throw new HttpsError("already-exists", "Bạn đã có hồ sơ xác thực khuôn mặt đang chờ Officer xét duyệt.");
    }
    if (currentKyc.exists && existingStatus === "APPROVED") {
      throw new HttpsError("failed-precondition", "Hồ sơ xác thực khuôn mặt của bạn đã được duyệt.");
    }
    if (currentKyc.exists && existingStatus !== "REJECTED" &&
        !(existingStatus === "PENDING" && existingType !== "FACE_ONLY")) {
      throw new HttpsError("failed-precondition", "Trạng thái hồ sơ hiện tại không cho phép gửi lại.");
    }

    const bucket = getStorage().bucket();
    const videoFile = bucket.file(input.videoPath);
    let videoMetadata: { size?: string; contentType?: string };

    try {
      const [videoResult] = await Promise.all([videoFile.getMetadata()]);
      videoMetadata = videoResult as { size?: string; contentType?: string };
    } catch (error) {
      console.error("submitCustomerFaceKyc video Storage metadata lookup failed", {
        customerUid,
        error
      });
      throw new HttpsError("failed-precondition", "Không tìm thấy video đã tải lên. Vui lòng thử lại.");
    }

    const videoSize = Number(videoMetadata.size);
    if (videoMetadata.contentType !== "video/mp4" ||
        !Number.isFinite(videoSize) || videoSize <= 0 || videoSize >= MAX_VIDEO_BYTES) {
      throw new HttpsError("invalid-argument", "Video phải là MP4 và nhỏ hơn 10 MiB.");
    }

    const apiKey = FPT_AI_API_KEY.value();
    if (!apiKey) {
      throw new HttpsError("failed-precondition", "Backend chưa được cấu hình FPT_AI_API_KEY.");
    }

    let providerPayload: Record<string, unknown>;
    try {
      const [videoDownload] = await videoFile.download();
      const form = new FormData();
      form.append(
        "video",
        new Blob([new Uint8Array(videoDownload)], { type: "video/mp4" }),
        "face-video.mp4"
      );

      const providerResponse = await fetch("https://api.fpt.ai/dmp/liveness/v3", {
        method: "POST",
        headers: { "api-key": apiKey },
        body: form,
        signal: AbortSignal.timeout(90000)
      });

      const parsed = await providerResponse.json().catch(() => null) as Record<string, unknown> | null;
      if (!providerResponse.ok || !parsed || typeof parsed !== "object") {
        console.error("FPT AI Liveness returned a non-success HTTP response", {
          customerUid,
          httpStatus: providerResponse.status
        });
        throw new Error("FPT_LIVENESS_HTTP_ERROR");
      }
      providerPayload = parsed;
    } catch (error) {
      if (error instanceof HttpsError) throw error;
      console.error("FPT AI Liveness request failed", {
        customerUid,
        error: error instanceof Error ? error.message : "unknown"
      });
      throw new HttpsError("unavailable", "Không kết nối được dịch vụ Face Liveness. Ảnh và video vẫn được giữ tạm; vui lòng thử gửi lại.");
    }

    // FPT Liveness V3 commonly returns a flat response. Accept the nested
    // shape as well for compatible provider/account versions.
    const providerLiveness = providerPayload.liveness &&
      typeof providerPayload.liveness === "object"
      ? providerPayload.liveness as Record<string, unknown>
      : providerPayload;
    const providerCode = String(providerLiveness.code ?? providerPayload.code ?? "");
    const isLive = parseProviderBoolean(providerLiveness.is_live);
    const isDeepfake = parseProviderBoolean(providerLiveness.is_deepfake);
    const livenessStatus = providerCode === "200" && isLive === true && isDeepfake !== true
      ? "PASSED"
      : "FAILED";
    const spoofProbability = parseProviderNumber(
      providerLiveness.spoof_prob ?? providerLiveness.prob
    );
    const providerMessage = String(providerLiveness.message ?? providerPayload.message ?? "")
      .slice(0, 300);
    const providerWarning = String(providerLiveness.warning ?? "").slice(0, 500);
    const needsOfficerReview = parseProviderBoolean(providerLiveness.need_to_review);

    const auditRef = db.collection("audit_logs").doc();
    try {
      return await db.runTransaction(async (transaction) => {
        const [freshCustomer, freshKyc] = await Promise.all([
          transaction.get(customerRef),
          transaction.get(kycRef)
        ]);
        if (!freshCustomer.exists || !validateActiveCustomer(freshCustomer.data())) {
          throw new HttpsError("permission-denied", "Tài khoản khách hàng không còn hoạt động.");
        }

        const latestStatus = String(freshKyc.get("status") || "").toUpperCase();
        const latestType = String(freshKyc.get("type") || "").toUpperCase();
        if (freshKyc.exists && latestStatus === "PENDING" && latestType === "FACE_ONLY") {
          if (freshKyc.get("videoPath") === input.videoPath &&
              freshKyc.get("faceImageSha256") === faceEvidence.sha256) {
            return {
              success: true,
              idempotent: true,
              customerUid,
              status: "PENDING",
              livenessStatus: freshKyc.get("livenessStatus") || "UNKNOWN",
              providerCode: freshKyc.get("providerCode") || ""
            };
          }
          throw new HttpsError("already-exists", "Bạn đã có hồ sơ đang chờ xét duyệt.");
        }
        if (freshKyc.exists && latestStatus === "APPROVED") {
          throw new HttpsError("failed-precondition", "Hồ sơ của bạn đã được duyệt.");
        }
        if (freshKyc.exists && latestStatus !== "REJECTED" &&
            !(latestStatus === "PENDING" && latestType !== "FACE_ONLY")) {
          throw new HttpsError("failed-precondition", "Trạng thái hồ sơ không cho phép gửi lại.");
        }

        const oldStatus = freshKyc.exists ? latestStatus : "NONE";
        const oldType = freshKyc.exists ? (freshKyc.get("type") || "LEGACY") : "NONE";
        transaction.set(kycRef, {
          uid: customerUid,
          customerName: freshCustomer.get("fullName") || "",
          email: authUser.email || "",
          type: "FACE_ONLY",
          provider: "FPT_AI",
          providerEndpoint: "dmp/liveness/v3",
          providerCode,
          providerMessage,
          providerWarning,
          livenessStatus,
          isLive,
          spoofProbability,
          isDeepfake,
          needsOfficerReview,
          faceBase64: faceEvidence.faceBase64,
          faceWidth: faceEvidence.width,
          faceHeight: faceEvidence.height,
          faceMimeType: faceEvidence.mimeType,
          faceJpegSizeBytes: faceEvidence.jpegSizeBytes,
          faceImageSha256: faceEvidence.sha256,
          faceEvidenceSource: "FIRESTORE_BASE64",
          videoPath: input.videoPath,
          consent: {
            accepted: true,
            version: input.consentVersion,
            purposes: ["FACE_LIVENESS", "OFFICER_MANUAL_REVIEW"],
            acceptedAt: FieldValue.serverTimestamp()
          },
          status: "PENDING",
          reviewStatus: "PENDING",
          submittedBy: customerUid,
          submittedAt: FieldValue.serverTimestamp(),
          reviewedBy: null,
          reviewedAt: null,
          reviewNote: null
        });

        transaction.update(customerRef, {
          kycStatus: "PENDING",
          updatedAt: FieldValue.serverTimestamp()
        });

        transaction.create(auditRef, {
          logId: auditRef.id,
          actorUid: customerUid,
          actorRole: "CUSTOMER",
          action: "SUBMIT_FACE_ONLY_KYC",
          targetType: "KYC",
          targetId: customerUid,
          detail: "Customer submitted a Firestore face-image snapshot and liveness video for manual Officer review.",
          before: { status: oldStatus, type: oldType },
          after: { status: "PENDING", livenessStatus },
          createdAt: FieldValue.serverTimestamp()
        });

        return {
          success: true,
          customerUid,
          status: "PENDING",
          livenessStatus,
          providerCode
        };
      });
    } catch (error) {
      if (error instanceof HttpsError) throw error;
      console.error("submitCustomerFaceKyc Firestore transaction failed", {
        customerUid,
        error
      });
      throw new HttpsError("internal", "Không thể lưu hồ sơ xác thực khuôn mặt. Vui lòng thử lại.");
    }
  }
);

/**
 * Officer-only decision endpoint. KYC status and user mirror are updated
 * atomically; clients never write privileged KYC status fields directly.
 */
export const reviewCustomerKyc = onCall({ region: REGION }, async (request) => {
  const officerUid = request.auth?.uid;
  if (!officerUid) {
    throw new HttpsError("unauthenticated", "Vui lòng đăng nhập lại.");
  }

  let input: ReviewCustomerKycInput;
  try {
    input = validateReviewCustomerKycPayload(request.data);
  } catch (error) {
    throw mapKycReviewPayloadError(error);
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
  const auditRef = db.collection("audit_logs").doc();

  try {
    return await db.runTransaction(async (transaction) => {
      const [officerSnapshot, customerSnapshot, kycSnapshot] = await Promise.all([
        transaction.get(officerRef),
        transaction.get(customerRef),
        transaction.get(kycRef)
      ]);

      if (!validateActiveOfficer(officerSnapshot.data())) {
        throw new HttpsError("permission-denied", "Chỉ Officer đang hoạt động mới được xét duyệt hồ sơ.");
      }
      if (!customerSnapshot.exists || !validateActiveCustomer(customerSnapshot.data())) {
        throw new HttpsError("not-found", "Không tìm thấy khách hàng đang hoạt động.");
      }
      if (!kycSnapshot.exists || String(kycSnapshot.get("status") || "").toUpperCase() !== "PENDING") {
        throw new HttpsError("failed-precondition", "Hồ sơ không tồn tại hoặc không còn ở trạng thái chờ duyệt.");
      }
      if (String(kycSnapshot.get("type") || "").toUpperCase() !== "FACE_ONLY") {
        throw new HttpsError(
          "failed-precondition",
          "Hồ sơ cũ không thuộc luồng xác thực khuôn mặt mới. Khách hàng cần gửi lại hồ sơ FACE_ONLY."
        );
      }

      const previousLivenessStatus = String(kycSnapshot.get("livenessStatus") || "LEGACY").toUpperCase();
      if (input.decision === "APPROVED" &&
          previousLivenessStatus === "FAILED" &&
          input.note.trim().length < 10) {
        throw new HttpsError(
          "failed-precondition",
          "Liveness không đạt. Cần ghi rõ lý do phê duyệt ngoại lệ từ 10 ký tự."
        );
      }

      const before = {
        status: kycSnapshot.get("status"),
        livenessStatus: previousLivenessStatus
      };
      transaction.update(kycRef, {
        status: input.decision,
        reviewStatus: input.decision,
        reviewedBy: officerUid,
        reviewedAt: FieldValue.serverTimestamp(),
        reviewNote: input.note,
        updatedAt: FieldValue.serverTimestamp()
      });
      transaction.update(customerRef, {
        kycStatus: input.decision,
        updatedAt: FieldValue.serverTimestamp()
      });
      transaction.create(auditRef, {
        logId: auditRef.id,
        actorUid: officerUid,
        actorRole: "OFFICER",
        action: input.decision === "APPROVED" ? "APPROVE_FACE_ONLY_KYC" : "REJECT_FACE_ONLY_KYC",
        targetType: "KYC",
        targetId: input.customerUid,
        detail: input.note || "Officer reviewed a KYC record.",
        before,
        after: { status: input.decision },
        createdAt: FieldValue.serverTimestamp()
      });

      return {
        success: true,
        customerUid: input.customerUid,
        status: input.decision
      };
    });
  } catch (error) {
    if (error instanceof HttpsError) throw error;
    console.error("reviewCustomerKyc transaction failed", {
      officerUid,
      customerUid: input.customerUid,
      error
    });
    throw new HttpsError("internal", "Không thể lưu quyết định xét duyệt. Vui lòng thử lại.");
  }
});
