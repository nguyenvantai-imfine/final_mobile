const assert = require("node:assert/strict");
const { describe, it } = require("node:test");

const {
  normalizeVietnamPhoneE164,
  validateCashTransactionInput,
  validateIdempotencyKey
} = require("../lib/cashTransactionValidation.js");

describe("T25 cash transaction input validation", () => {
  it("normalizes Vietnam phone formats to E.164", () => {
    assert.equal(normalizeVietnamPhoneE164("0901234567"), "+84901234567");
    assert.equal(normalizeVietnamPhoneE164("+84 901 234 567"), "+84901234567");
    assert.equal(normalizeVietnamPhoneE164("84901234567"), "+84901234567");
  });

  it("rejects unsupported or malformed phone values", () => {
    assert.equal(normalizeVietnamPhoneE164("abc"), "");
    assert.equal(normalizeVietnamPhoneE164("123"), "");
    assert.equal(normalizeVietnamPhoneE164(null), "");
  });

  it("accepts only positive integer VND transactions on a supported type", () => {
    assert.deepEqual(validateCashTransactionInput({
      accountId: "checking-01",
      type: "WITHDRAW",
      amount: 500000
    }), {
      accountId: "checking-01",
      type: "WITHDRAW",
      amount: 500000
    });
  });

  it("rejects decimals, zero, negative and unsafe amounts", () => {
    for (const amount of [0, -1, 1.5, Number.MAX_SAFE_INTEGER + 1, "100000"]) {
      assert.throws(() => validateCashTransactionInput({
        accountId: "checking-01",
        type: "DEPOSIT",
        amount
      }));
    }
  });

  it("rejects extra fields and malformed account identifiers", () => {
    assert.throws(() => validateCashTransactionInput({
      accountId: "checking-01",
      type: "DEPOSIT",
      amount: 100000,
      ownerUid: "attacker"
    }));
    assert.throws(() => validateCashTransactionInput({
      accountId: "accounts/other",
      type: "DEPOSIT",
      amount: 100000
    }));
  });

  it("requires a UUID idempotency key", () => {
    assert.equal(validateIdempotencyKey("550e8400-e29b-41d4-a716-446655440000"),
      "550e8400-e29b-41d4-a716-446655440000");
    assert.throws(() => validateIdempotencyKey("same-key"));
  });
});
