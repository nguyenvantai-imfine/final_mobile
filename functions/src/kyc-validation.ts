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

