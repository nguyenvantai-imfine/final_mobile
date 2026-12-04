const test = require("node:test");
const assert = require("node:assert/strict");
const {
  normalizeVietnamPhone,
  validateCustomerProfilePayload
} = require("../lib/profile.js");

test("normalizes Vietnamese phone formats to 0xxxxxxxxx", () => {
  assert.equal(normalizeVietnamPhone("090 123 4567"), "0901234567");
  assert.equal(normalizeVietnamPhone("+84901234567"), "0901234567");
  assert.equal(normalizeVietnamPhone("84901234567"), "0901234567");
});

test("rejects invalid phone numbers", () => {
  assert.equal(normalizeVietnamPhone("123456"), "");
  assert.equal(normalizeVietnamPhone("+1 202 555 0100"), "");
});

test("accepts only editable profile fields and trims text", () => {
  assert.deepEqual(
    validateCustomerProfilePayload({
      fullName: "  Nguyen Van A  ",
      phone: "+84901234567",
      address: "  Ho Chi Minh City  "
    }),
    { fullName: "Nguyen Van A", phone: "0901234567", address: "Ho Chi Minh City" }
  );
});

test("rejects attempts to change privileged fields", () => {
  assert.throws(() => validateCustomerProfilePayload({
    fullName: "Nguyen Van A",
    phone: "0901234567",
    address: "Ho Chi Minh City",
    role: "OFFICER"
  }), /INVALID_ARGUMENT/);
});

test("rejects invalid name and address", () => {
  assert.throws(() => validateCustomerProfilePayload({
    fullName: "A", phone: "0901234567", address: "Ho Chi Minh City"
  }), /INVALID_FULL_NAME/);
  assert.throws(() => validateCustomerProfilePayload({
    fullName: "Nguyen Van A", phone: "0901234567", address: "A"
  }), /INVALID_ADDRESS/);
});
