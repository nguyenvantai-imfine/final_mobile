import { normalizeVietnamPhone } from "./profile";

export interface OfficerCustomerProfile {
  fullName: string;
  email: string;
  phone: string;
  address: string;
}

export class ProfileValidationError extends Error {}

/** Pure validation shared by the Officer create/update callables (unit-testable). */
export function parseOfficerCustomerProfile(data: unknown): OfficerCustomerProfile {
  const input = (data && typeof data === "object" ? data : {}) as Record<string, unknown>;
  const fullName = typeof input.fullName === "string" ? input.fullName.trim() : "";
  const email = typeof input.email === "string" ? input.email.trim().toLowerCase() : "";
  const phone = normalizeVietnamPhone(input.phone);
  const address = typeof input.address === "string" ? input.address.trim() : "";
  if (fullName.length < 2 || fullName.length > 80) {
    throw new ProfileValidationError("Họ tên phải từ 2 đến 80 ký tự.");
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || email.length > 120) {
    throw new ProfileValidationError("Email không hợp lệ.");
  }
  if (!phone) throw new ProfileValidationError("Số điện thoại Việt Nam không hợp lệ.");
  if (address.length < 5 || address.length > 200) {
    throw new ProfileValidationError("Địa chỉ phải từ 5 đến 200 ký tự.");
  }
  return { fullName, email, phone, address };
}

export function parseStatusChange(data: unknown): { uid: string; status: "ACTIVE" | "LOCKED"; reason: string } {
  const input = (data && typeof data === "object" ? data : {}) as Record<string, unknown>;
  const uid = typeof input.uid === "string" ? input.uid.trim() : "";
  const status = input.status;
  const reason = typeof input.reason === "string" ? input.reason.trim() : "";
  if (!uid || (status !== "ACTIVE" && status !== "LOCKED") || reason.length < 5 || reason.length > 200) {
    throw new ProfileValidationError("Trạng thái hoặc lý do khóa/mở khóa không hợp lệ.");
  }
  return { uid, status, reason };
}
