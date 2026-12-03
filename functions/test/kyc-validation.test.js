const test = require("node:test");
const assert = require("node:assert/strict");
const { validateRegisterCustomerKycPayload } = require("../lib/kyc-validation.js");

const validPayload = {
  customerUid: "customer_123",
  photoPath: "kyc/customer_123/capture-550e8400-e29b-41d4-a716-446655440000.jpg",
  livenessPassed: true
};

test("accepts a valid Officer KYC registration payload", () => {
  assert.deepEqual(validateRegisterCustomerKycPayload(validPayload), validPayload);
});

test("rejects non-object and array payloads", () => {
  assert.throws(() => validateRegisterCustomerKycPayload(null), /INVALID_ARGUMENT/);
  assert.throws(() => validateRegisterCustomerKycPayload([]), /INVALID_ARGUMENT/);
});

test("rejects missing or unexpected payload fields", () => {
  const { photoPath, ...missingPath } = validPayload;
  assert.throws(() => validateRegisterCustomerKycPayload(missingPath), /INVALID_ARGUMENT/);
  assert.throws(() => validateRegisterCustomerKycPayload({
    ...validPayload,
    publicUrl: "https://example.invalid/photo.jpg"
  }), /INVALID_ARGUMENT/);
});

test("rejects an invalid customer UID", () => {
  assert.throws(() => validateRegisterCustomerKycPayload({
    ...validPayload,
    customerUid: "../other"
  }), /INVALID_CUSTOMER_UID/);
});

test("rejects a Storage path belonging to another customer", () => {
  assert.throws(() => validateRegisterCustomerKycPayload({
    ...validPayload,
    photoPath: "kyc/another_customer/capture.jpg"
  }), /INVALID_PHOTO_PATH/);
});

test("rejects path traversal and non-JPEG file names", () => {
  assert.throws(() => validateRegisterCustomerKycPayload({
    ...validPayload,
    photoPath: "kyc/customer_123/../capture.jpg"
  }), /INVALID_PHOTO_PATH/);
  assert.throws(() => validateRegisterCustomerKycPayload({
    ...validPayload,
    photoPath: "kyc/customer_123/capture.png"
  }), /INVALID_PHOTO_PATH/);
});

test("rejects a false or non-boolean challenge flag", () => {
  assert.throws(() => validateRegisterCustomerKycPayload({
    ...validPayload,
    livenessPassed: false
  }), /INVALID_CHALLENGE_FLAG/);
  assert.throws(() => validateRegisterCustomerKycPayload({
    ...validPayload,
    livenessPassed: "true"
  }), /INVALID_CHALLENGE_FLAG/);
});

