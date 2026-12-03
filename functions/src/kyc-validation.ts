export interface RegisterCustomerKycInput {
  customerUid: string;
  photoPath: string;
  livenessPassed: true;
}

const ALLOWED_KEYS = ["customerUid", "photoPath", "livenessPassed"] as const;
const UID_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;
const FILE_NAME_PATTERN = /^[A-Za-z0-9_-]{1,100}\.jpg$/;

/**
 * Validate the narrow payload accepted from an Officer Android client.
 * The path is an object path, never a public/download URL.
 */
export function validateRegisterCustomerKycPayload(data: unknown): RegisterCustomerKycInput {
  if (!data || typeof data !== "object" || Array.isArray(data)) {
    throw new Error("INVALID_ARGUMENT");
  }

  const input = data as Record<string, unknown>;
  const keys = Object.keys(input);
  if (keys.length !== ALLOWED_KEYS.length ||
      keys.some((key) => !ALLOWED_KEYS.includes(key as (typeof ALLOWED_KEYS)[number]))) {
    throw new Error("INVALID_ARGUMENT");
  }

  const customerUid = typeof input.customerUid === "string" ? input.customerUid.trim() : "";
  if (!UID_PATTERN.test(customerUid)) {
    throw new Error("INVALID_CUSTOMER_UID");
  }

  const photoPath = typeof input.photoPath === "string" ? input.photoPath.trim() : "";
  const prefix = `kyc/${customerUid}/`;
  const fileName = photoPath.startsWith(prefix) ? photoPath.slice(prefix.length) : "";
  if (!fileName || !FILE_NAME_PATTERN.test(fileName)) {
    throw new Error("INVALID_PHOTO_PATH");
  }

  if (input.livenessPassed !== true) {
    throw new Error("INVALID_CHALLENGE_FLAG");
  }

  return { customerUid, photoPath, livenessPassed: true };
}


export interface SubmitCustomerFaceKycInput {
  selfiePath: string;
  videoPath: string;
  consentVersion: string;
  consentAccepted: true;
}

const CONSENT_VERSION_PATTERN = /^FACE_ONLY_V1_[0-9]{4}-[0-9]{2}$/;
const SELFIE_FILE_PATTERN = /^selfie-[A-Za-z0-9_-]{1,80}\\.jpg$/;
const VIDEO_FILE_PATTERN = /^video-[A-Za-z0-9_-]{1,80}\\.mp4$/;

/**
 * Customer submits only their own Firebase Storage object paths.
 * UID is taken from Firebase Authentication, never from the request body.
 */
export function validateCustomerFaceKycPayload(
  data: unknown,
  customerUid: string
): SubmitCustomerFaceKycInput {
  if (!data || typeof data !== "object" || Array.isArray(data)) {
    throw new Error("INVALID_ARGUMENT");
  }
  const input = data as Record<string, unknown>;
  const allowedKeys = ["selfiePath", "videoPath", "consentVersion", "consentAccepted"];
  const keys = Object.keys(input);
  if (keys.length !== allowedKeys.length ||
      keys.some((key) => !allowedKeys.includes(key))) {
    throw new Error("INVALID_ARGUMENT");
  }

  if (!UID_PATTERN.test(customerUid)) throw new Error("INVALID_CUSTOMER_UID");

  const selfiePath = typeof input.selfiePath === "string" ? input.selfiePath.trim() : "";
  const videoPath = typeof input.videoPath === "string" ? input.videoPath.trim() : "";
  const prefix = `kyc/${customerUid}/`;
  const selfieName = selfiePath.startsWith(prefix) ? selfiePath.slice(prefix.length) : "";
  const videoName = videoPath.startsWith(prefix) ? videoPath.slice(prefix.length) : "";

  if (!SELFIE_FILE_PATTERN.test(selfieName)) throw new Error("INVALID_SELFIE_PATH");
  if (!VIDEO_FILE_PATTERN.test(videoName)) throw new Error("INVALID_VIDEO_PATH");
  if (input.consentAccepted !== true) throw new Error("CONSENT_REQUIRED");

  const consentVersion = typeof input.consentVersion === "string"
    ? input.consentVersion.trim()
    : "";
  if (!CONSENT_VERSION_PATTERN.test(consentVersion)) {
    throw new Error("INVALID_CONSENT_VERSION");
  }

  return { selfiePath, videoPath, consentVersion, consentAccepted: true };
}

export interface ReviewCustomerKycInput {
  customerUid: string;
  decision: "APPROVED" | "REJECTED";
  note: string;
}

export function validateReviewCustomerKycPayload(data: unknown): ReviewCustomerKycInput {
  if (!data || typeof data !== "object" || Array.isArray(data)) {
    throw new Error("INVALID_ARGUMENT");
  }
  const input = data as Record<string, unknown>;
  const keys = Object.keys(input);
  const allowedKeys = ["customerUid", "decision", "note"];
  if (keys.length !== allowedKeys.length ||
      keys.some((key) => !allowedKeys.includes(key))) {
    throw new Error("INVALID_ARGUMENT");
  }

  const customerUid = typeof input.customerUid === "string" ? input.customerUid.trim() : "";
  if (!UID_PATTERN.test(customerUid)) throw new Error("INVALID_CUSTOMER_UID");

  const decision = typeof input.decision === "string" ? input.decision.trim().toUpperCase() : "";
  if (decision !== "APPROVED" && decision !== "REJECTED") {
    throw new Error("INVALID_DECISION");
  }

  const note = typeof input.note === "string" ? input.note.trim() : "";
  if (note.length > 500 || (decision === "REJECTED" && note.length < 5)) {
    throw new Error("INVALID_REVIEW_NOTE");
  }

  return { customerUid, decision, note };
}
