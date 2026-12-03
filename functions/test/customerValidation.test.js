const test = require("node:test");
const assert = require("node:assert/strict");
const { parseOfficerCustomerProfile, parseStatusChange } = require("../lib/customerValidation.js");

const ok = { fullName: "  Nguyen Van A ", email: " A@TdtBank.Demo ", phone: "+84 901 234 567", address: "12 Nguyen Hue" };

test("normalizes a valid officer customer profile", () => {
  assert.deepEqual(parseOfficerCustomerProfile(ok), {
    fullName: "Nguyen Van A", email: "a@tdtbank.demo", phone: "0901234567", address: "12 Nguyen Hue"
  });
});

test("rejects invalid name, email, phone and address", () => {
  for (const patch of [{ fullName: "A" }, { email: "abc" }, { email: "a@b" }, { phone: "12345" }, { address: "x" }]) {
    assert.throws(() => parseOfficerCustomerProfile({ ...ok, ...patch }));
  }
  assert.throws(() => parseOfficerCustomerProfile(null));
});

test("status change needs uid, known status and a 5+ char reason", () => {
  assert.deepEqual(parseStatusChange({ uid: " u1 ", status: "LOCKED", reason: " nghi gian lan " }),
    { uid: "u1", status: "LOCKED", reason: "nghi gian lan" });
  for (const bad of [{}, { uid: "u", status: "X", reason: "hợp lệ ok" }, { uid: "u", status: "ACTIVE", reason: "abc" }, { uid: "", status: "ACTIVE", reason: "hợp lệ ok" }]) {
    assert.throws(() => parseStatusChange(bad));
  }
});
