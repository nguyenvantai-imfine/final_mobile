import { FieldValue, Timestamp, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import {
  normalizeVietnamPhoneE164,
  validateCashTransactionInput,
  validateIdempotencyKey
} from "./cashTransactionValidation";

const REGION = "asia-southeast1";
const OTP_VALIDITY_MS = 60_000;
const OTP_MAX_ATTEMPTS = 3;
const DEFAULT_DAILY_LIMIT = 500_000_000;

function requireUid(request: any): string {
  const uid = request.auth?.uid;
  if (typeof uid !== "string" || !uid) {
    throw new HttpsError("unauthenticated", "Vui lòng đăng nhập lại.");
  }
  return uid;
}

function isActiveCustomer(profile: Record<string, any>): boolean {
  return profile.role === "CUSTOMER" && profile.status === "ACTIVE";
}

function hcmDateKey(now: Date): string {
  const shifted = new Date(now.getTime() + 7 * 60 * 60 * 1000);
  return shifted.toISOString().slice(0, 10).replace(/-/g, "");
}

function asFiniteNumber(value: unknown, fallback = 0): number {
  return typeof value === "number" && Number.isFinite(value) ? value : fallback;
}

function readableInputError(code: string): string {
  const messages: Record<string, string> = {
    INVALID_ARGUMENT: "Dữ liệu giao dịch không hợp lệ.",
    INVALID_ACCOUNT: "Tài khoản giao dịch không hợp lệ.",
    INVALID_TYPE: "Loại giao dịch không hợp lệ.",
    INVALID_AMOUNT: "Số tiền phải là số nguyên dương theo đơn vị VND.",
    INVALID_IDEMPOTENCY_KEY: "Mã yêu cầu giao dịch không hợp lệ."
  };
  return messages[code] || "Dữ liệu giao dịch không hợp lệ.";
}

/**
 * T25 challenge creation. The client then uses Firebase Phone Auth to send/verify
 * the SMS OTP. No OTP plaintext or hash is returned to the Android application.
 */
export const createCashTransactionChallenge = onCall({ region: REGION }, async (request) => {
  const uid = requireUid(request);
  let input: ReturnType<typeof validateCashTransactionInput>;
  try {
    input = validateCashTransactionInput(request.data);
  } catch (error) {
    const code = error instanceof Error ? error.message : "INVALID_ARGUMENT";
    throw new HttpsError("invalid-argument", readableInputError(code));
  }

  const db = getFirestore();
  const userRef = db.collection("users").doc(uid);
  const accountRef = db.collection("accounts").doc(input.accountId);
  const [userSnapshot, accountSnapshot] = await Promise.all([
    userRef.get(),
    accountRef.get()
  ]);

  if (!userSnapshot.exists) {
    throw new HttpsError("not-found", "Không tìm thấy hồ sơ khách hàng.");
  }
  const profile = userSnapshot.data() || {};
  if (!isActiveCustomer(profile)) {
    throw new HttpsError("permission-denied", "Chỉ khách hàng đang hoạt động mới được giao dịch.");
  }

  const phoneNumber = normalizeVietnamPhoneE164(profile.phone);
  if (!phoneNumber) {
    throw new HttpsError("failed-precondition", "Hồ sơ chưa có số điện thoại hợp lệ để nhận OTP.");
  }

  if (!accountSnapshot.exists) {
    throw new HttpsError("not-found", "Không tìm thấy tài khoản.");
  }
  const account = accountSnapshot.data() || {};
  if (account.ownerUid !== uid ||
      account.type !== "CHECKING" ||
      account.status !== "ACTIVE") {
    throw new HttpsError("permission-denied", "Chỉ được giao dịch trên tài khoản Checking ACTIVE của chính bạn.");
  }

  // Until T35 payment rails and real cash-out rails are integrated, T25 only
  // mutates fabricated demo accounts; it must never create or withdraw real funds.
  if (account.isDemo !== true) {
    throw new HttpsError("failed-precondition", "T25 hiện chỉ hỗ trợ tài khoản demo. Cổng thanh toán thật thuộc T35.");
  }

  const limitSnapshot = await db.collection("config").doc("limits").get();
  const limits = limitSnapshot.exists ? (limitSnapshot.data() || {}) : {};
  const dailyLimit = asFiniteNumber(limits.dailyLimit, DEFAULT_DAILY_LIMIT);
  if (input.amount > dailyLimit) {
    throw new HttpsError("invalid-argument", "Số tiền vượt hạn mức giao dịch trong ngày.");
  }

  const now = Date.now();
  const maxAttempts = Math.max(1, Math.min(5,
    Math.floor(asFiniteNumber(limits.maxOtpAttempts, OTP_MAX_ATTEMPTS))));
  const challengeRef = db.collection("otp").doc();
  await challengeRef.create({
    challengeId: challengeRef.id,
    ownerUid: uid,
    purpose: "CASH_TRANSACTION",
    accountId: input.accountId,
    type: input.type,
    amount: input.amount,
    phoneNumber,
    status: "PENDING",
    invalidAttempts: 0,
    maxAttempts,
    createdAt: Timestamp.fromMillis(now),
    expiresAt: Timestamp.fromMillis(now + OTP_VALIDITY_MS),
    createdAtMs: now,
    expiresAtMs: now + OTP_VALIDITY_MS,
    provider: "FIREBASE_PHONE_AUTH",
    isDemo: true
  });

  return {
    success: true,
    challengeId: challengeRef.id,
    phoneNumber,
    expiresAtMs: now + OTP_VALIDITY_MS,
    validitySeconds: 60,
    maxAttempts
  };
});

/** Record an invalid Firebase Phone Auth OTP attempt; lock the challenge after 3 failures. */
export const registerCashOtpFailure = onCall({ region: REGION }, async (request) => {
  const uid = requireUid(request);
  const challengeId = typeof request.data?.challengeId === "string"
    ? request.data.challengeId.trim() : "";
  if (!challengeId || challengeId.includes("/")) {
    throw new HttpsError("invalid-argument", "Yêu cầu OTP không hợp lệ.");
  }

  const db = getFirestore();
  const challengeRef = db.collection("otp").doc(challengeId);
  return db.runTransaction(async (transaction) => {
    const snapshot = await transaction.get(challengeRef);
    if (!snapshot.exists) {
      throw new HttpsError("not-found", "Không tìm thấy yêu cầu OTP.");
    }
    const challenge = snapshot.data() || {};
    if (challenge.ownerUid !== uid || challenge.purpose !== "CASH_TRANSACTION") {
      throw new HttpsError("permission-denied", "Bạn không có quyền sử dụng OTP này.");
    }
    if (challenge.status !== "PENDING" ||
        asFiniteNumber(challenge.expiresAtMs, 0) <= Date.now()) {
      throw new HttpsError("deadline-exceeded", "Mã OTP đã hết hạn hoặc không còn hiệu lực.");
    }

    const attempts = asFiniteNumber(challenge.invalidAttempts, 0) + 1;
    const maxAttempts = asFiniteNumber(challenge.maxAttempts, OTP_MAX_ATTEMPTS);
    const blocked = attempts >= maxAttempts;
    transaction.update(challengeRef, {
      invalidAttempts: attempts,
      status: blocked ? "LOCKED" : "PENDING",
      lastInvalidAttemptAt: FieldValue.serverTimestamp()
    });
    return {
      success: false,
      attempts,
      attemptsLeft: Math.max(0, maxAttempts - attempts),
      locked: blocked
    };
  });
});

/**
 * Atomic T24/T25 ledger mutation. It trusts only Firebase Phone Auth's recently
 * reauthenticated token, and only accepts a challenge created for this UID,
 * account, transaction type and exact amount.
 */
export const executeCashTransaction = onCall({ region: REGION }, async (request) => {
  const uid = requireUid(request);
  const challengeId = typeof request.data?.challengeId === "string"
    ? request.data.challengeId.trim() : "";
  let idempotencyKey: string;
  try {
    idempotencyKey = validateIdempotencyKey(request.data?.idempotencyKey);
  } catch (error) {
    const code = error instanceof Error ? error.message : "INVALID_IDEMPOTENCY_KEY";
    throw new HttpsError("invalid-argument", readableInputError(code));
  }
  if (!challengeId || challengeId.includes("/")) {
    throw new HttpsError("invalid-argument", "Yêu cầu OTP không hợp lệ.");
  }

  const token = (request.auth?.token || {}) as unknown as Record<string, unknown>;
  const authTime = asFiniteNumber(token.auth_time, 0);
  const tokenPhone = normalizeVietnamPhoneE164(token.phone_number);

  const db = getFirestore();
  const challengeRef = db.collection("otp").doc(challengeId);
  const userRef = db.collection("users").doc(uid);
  const limitsRef = db.collection("config").doc("limits");
  const now = new Date();
  const dateKey = hcmDateKey(now);
  const dailyRef = db.collection("transaction_limits").doc(uid + "_" + dateKey);
  const requestRef = db.collection("cash_transaction_requests").doc(uid + "_" + idempotencyKey);
  const txRef = db.collection("transactions").doc();
  const auditRef = db.collection("audit_logs").doc();

  return db.runTransaction(async (transaction) => {
    const [challengeSnapshot, userSnapshot, limitsSnapshot, requestSnapshot] = await Promise.all([
      transaction.get(challengeRef),
      transaction.get(userRef),
      transaction.get(limitsRef),
      transaction.get(requestRef)
    ]);

    // A retried callable returns its first committed receipt instead of applying twice.
    if (requestSnapshot.exists) {
      const previous = requestSnapshot.data() || {};
      return previous.result || {
        success: true,
        transactionId: previous.transactionId,
        type: previous.type,
        amount: previous.amount,
        balanceBefore: previous.balanceBefore,
        balanceAfter: previous.balanceAfter,
        accountNumber: previous.accountNumber
      };
    }

    if (!challengeSnapshot.exists) {
      throw new HttpsError("not-found", "Không tìm thấy yêu cầu OTP.");
    }
    const challenge = challengeSnapshot.data() || {};
    if (challenge.ownerUid !== uid || challenge.purpose !== "CASH_TRANSACTION") {
      throw new HttpsError("permission-denied", "Bạn không có quyền xác nhận giao dịch này.");
    }
    if (challenge.status !== "PENDING") {
      throw new HttpsError("failed-precondition", "OTP đã được sử dụng, bị khóa hoặc không còn hiệu lực.");
    }
    if (asFiniteNumber(challenge.expiresAtMs, 0) <= Date.now()) {
      transaction.update(challengeRef, { status: "EXPIRED" });
      throw new HttpsError("deadline-exceeded", "OTP đã hết hạn. Vui lòng tạo yêu cầu mới.");
    }
    if (asFiniteNumber(challenge.invalidAttempts, 0) >=
        asFiniteNumber(challenge.maxAttempts, OTP_MAX_ATTEMPTS)) {
      throw new HttpsError("permission-denied", "OTP đã bị khóa do nhập sai quá số lần cho phép.");
    }

    const issuedAtSeconds = Math.floor(asFiniteNumber(challenge.createdAtMs, 0) / 1000);
    if (!authTime || authTime + 2 < issuedAtSeconds ||
        !tokenPhone || tokenPhone !== challenge.phoneNumber) {
      throw new HttpsError("unauthenticated", "Vui lòng xác thực lại số điện thoại bằng OTP trước khi giao dịch.");
    }

    if (!userSnapshot.exists || !isActiveCustomer(userSnapshot.data() || {})) {
      throw new HttpsError("permission-denied", "Tài khoản khách hàng không còn hoạt động.");
    }
    const profile = userSnapshot.data() || {};
    if (normalizeVietnamPhoneE164(profile.phone) !== challenge.phoneNumber) {
      throw new HttpsError("failed-precondition", "Số điện thoại OTP không khớp hồ sơ khách hàng.");
    }

    const accountRef = db.collection("accounts").doc(String(challenge.accountId || ""));
    const [accountSnapshot, dailySnapshot] = await Promise.all([
      transaction.get(accountRef),
      transaction.get(dailyRef)
    ]);
    if (!accountSnapshot.exists) {
      throw new HttpsError("not-found", "Không tìm thấy tài khoản Checking.");
    }
    const account = accountSnapshot.data() || {};
    if (account.ownerUid !== uid || account.type !== "CHECKING" ||
        account.status !== "ACTIVE" || account.isDemo !== true) {
      throw new HttpsError("permission-denied", "Tài khoản không đủ điều kiện thực hiện giao dịch demo.");
    }

    const limits = limitsSnapshot.exists ? (limitsSnapshot.data() || {}) : {};
    const dailyLimit = asFiniteNumber(limits.dailyLimit, DEFAULT_DAILY_LIMIT);
    const amount = asFiniteNumber(challenge.amount, 0);
    if (!Number.isSafeInteger(amount) || amount <= 0 || amount > dailyLimit) {
      throw new HttpsError("invalid-argument", "Số tiền giao dịch không hợp lệ hoặc vượt hạn mức.");
    }

    const balanceBefore = asFiniteNumber(account.balance, 0);
    const holdAmount = asFiniteNumber(account.holdAmount, 0);
    const availableBefore = asFiniteNumber(account.availableBalance, balanceBefore - holdAmount);
    const type = challenge.type === "DEPOSIT" ? "DEPOSIT"
      : challenge.type === "WITHDRAW" ? "WITHDRAW" : null;
    if (!type) throw new HttpsError("invalid-argument", "Loại giao dịch không hợp lệ.");

    if (type === "WITHDRAW" && amount > availableBefore) {
      throw new HttpsError("failed-precondition", "Số dư khả dụng không đủ để rút tiền.");
    }

    const dailyData = dailySnapshot.exists ? (dailySnapshot.data() || {}) : {};
    const dailyAmount = asFiniteNumber(dailyData.totalAmount, 0);
    if (dailyAmount + amount > dailyLimit) {
      throw new HttpsError("failed-precondition", "Bạn đã vượt hạn mức giao dịch trong ngày.");
    }

    const delta = type === "DEPOSIT" ? amount : -amount;
    const balanceAfter = balanceBefore + delta;
    const availableAfter = availableBefore + delta;
    if (balanceAfter < 0 || availableAfter < 0) {
      throw new HttpsError("failed-precondition", "Số dư khả dụng không đủ.");
    }

    const transactionResult = {
      success: true,
      transactionId: txRef.id,
      type,
      amount,
      balanceBefore,
      balanceAfter,
      availableBalanceAfter: availableAfter,
      accountId: accountRef.id,
      accountNumber: account.number || "",
      createdAtMs: Date.now()
    };

    transaction.update(accountRef, {
      balance: balanceAfter,
      availableBalance: availableAfter,
      updatedAt: FieldValue.serverTimestamp()
    });
    transaction.create(txRef, {
      txId: txRef.id,
      ownerUid: uid,
      actorUid: uid,
      actorRole: "CUSTOMER",
      initiatedBy: "CUSTOMER",
      accountId: accountRef.id,
      accountNumber: account.number || null,
      groupId: null,
      idempotencyKey,
      type,
      credit: type === "DEPOSIT",
      counterpartyUid: null,
      counterpartyAccountId: null,
      toBankCode: null,
      toAccountNumber: null,
      amount,
      fee: 0,
      balanceBefore,
      balanceAfter,
      description: type === "DEPOSIT" ? "Nạp tiền demo qua ứng dụng" : "Rút tiền demo qua ứng dụng",
      status: "SUCCESS",
      failureReason: null,
      orderId: null,
      otpVerified: true,
      faceVerified: false,
      channel: "TDT_DEMO",
      createdAt: FieldValue.serverTimestamp(),
      completedAt: FieldValue.serverTimestamp(),
      isDemo: true
    });
    transaction.update(challengeRef, {
      status: "USED",
      usedAt: FieldValue.serverTimestamp(),
      transactionId: txRef.id
    });
    transaction.set(dailyRef, {
      ownerUid: uid,
      dateKey,
      totalAmount: dailyAmount + amount,
      transactionCount: asFiniteNumber(dailyData.transactionCount, 0) + 1,
      updatedAt: FieldValue.serverTimestamp()
    }, { merge: true });
    transaction.create(requestRef, {
      ownerUid: uid,
      idempotencyKey,
      transactionId: txRef.id,
      type,
      amount,
      balanceBefore,
      balanceAfter,
      accountNumber: account.number || "",
      result: transactionResult,
      createdAt: FieldValue.serverTimestamp()
    });
    transaction.create(auditRef, {
      actorUid: uid,
      actorRole: "CUSTOMER",
      action: type === "DEPOSIT" ? "CUSTOMER_DEMO_DEPOSIT" : "CUSTOMER_DEMO_WITHDRAW",
      targetType: "ACCOUNT",
      targetId: accountRef.id,
      transactionId: txRef.id,
      detail: "Customer completed a demo cash transaction after Firebase Phone Auth reauthentication.",
      createdAt: FieldValue.serverTimestamp()
    });

    return transactionResult;
  });
});
