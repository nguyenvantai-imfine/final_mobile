export interface CustomerProfileInput {
  fullName: string;
  phone: string;
  address: string;
}

const ALLOWED_PROFILE_KEYS = ["fullName", "phone", "address"] as const;

/** Match the Android AuthSessionHelper.normalizePhone contract. */
export function normalizeVietnamPhone(raw: unknown): string {
  if (typeof raw !== "string") return "";
  let value = raw.trim().replace(/[\s\-().]/g, "");
  if (value.startsWith("+84")) value = "0" + value.slice(3);
  else if (value.startsWith("84") && value.length >= 10) value = "0" + value.slice(2);
  return /^0\d{9,10}$/.test(value) ? value : "";
}

export function validateCustomerProfilePayload(data: unknown): CustomerProfileInput {
  if (!data || typeof data !== "object" || Array.isArray(data)) {
    throw new Error("INVALID_ARGUMENT");
  }

  const input = data as Record<string, unknown>;
  const keys = Object.keys(input);
  if (keys.length !== ALLOWED_PROFILE_KEYS.length ||
      keys.some((key) => !ALLOWED_PROFILE_KEYS.includes(key as (typeof ALLOWED_PROFILE_KEYS)[number]))) {
    throw new Error("INVALID_ARGUMENT");
  }

  const fullName = typeof input.fullName === "string" ? input.fullName.trim() : "";
  const phone = normalizeVietnamPhone(input.phone);
  const address = typeof input.address === "string" ? input.address.trim() : "";

  if (fullName.length < 2 || fullName.length > 80) throw new Error("INVALID_FULL_NAME");
  if (!phone) throw new Error("INVALID_PHONE");
  if (address.length < 5 || address.length > 200) throw new Error("INVALID_ADDRESS");

  return { fullName, phone, address };
}
