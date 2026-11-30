export type CashTransactionType = "DEPOSIT" | "WITHDRAW";

export interface CashTransactionInput {
  accountId: string;
  type: CashTransactionType;
  amount: number;
}

export function normalizeVietnamPhoneE164(raw: unknown): string {
  if (typeof raw !== "string") return "";
  let value = raw.trim().replace(/[\s\-().]/g, "");
  if (value.startsWith("0")) value = "+84" + value.slice(1);
  else if (value.startsWith("84")) value = "+" + value;
  if (!/^\+84\d{9,10}$/.test(value)) return "";
  return value;
}

export function validateCashTransactionInput(data: unknown): CashTransactionInput {
  if (!data || typeof data !== "object" || Array.isArray(data)) {
    throw new Error("INVALID_ARGUMENT");
  }

  const input = data as Record<string, unknown>;
  const allowed = ["accountId", "type", "amount"];
  const keys = Object.keys(input);
  if (keys.length !== allowed.length || keys.some((key) => !allowed.includes(key))) {
    throw new Error("INVALID_ARGUMENT");
  }

  const accountId = typeof input.accountId === "string" ? input.accountId.trim() : "";
  const type = input.type;
  const amount = input.amount;

  if (!accountId || accountId.length > 128 || accountId.includes("/")) {
    throw new Error("INVALID_ACCOUNT");
  }
  if (type !== "DEPOSIT" && type !== "WITHDRAW") {
    throw new Error("INVALID_TYPE");
  }
  if (typeof amount !== "number" || !Number.isSafeInteger(amount) || amount <= 0) {
    throw new Error("INVALID_AMOUNT");
  }

  return { accountId, type, amount };
}

export function validateIdempotencyKey(raw: unknown): string {
  if (typeof raw !== "string" || !/^[0-9a-fA-F-]{36}$/.test(raw)) {
    throw new Error("INVALID_IDEMPOTENCY_KEY");
  }
  return raw.toLowerCase();
}
