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


const {
  validateCustomerFaceKycPayload,
  validateReviewCustomerKycPayload
} = require("../lib/kyc-validation.js");

const faceUid = "customerUid_01";

test("accepts a customer face-only submission with a video path bound to the authenticated UID", () => {
  const input = {
    videoPath: `kyc/${faceUid}/video-a1b2c3.mp4`,
    consentVersion: "FACE_ONLY_V2_2026-12",
    consentAccepted: true
  };
  assert.deepEqual(validateCustomerFaceKycPayload(input, faceUid), input);
});

test("rejects a video path belonging to another customer", () => {
  assert.throws(() => validateCustomerFaceKycPayload({
    videoPath: "kyc/anotherCustomer/video-a1b2c3.mp4",
    consentVersion: "FACE_ONLY_V2_2026-12",
    consentAccepted: true
  }, faceUid), /INVALID_VIDEO_PATH/);
});

test("requires affirmative consent", () => {
  assert.throws(() => validateCustomerFaceKycPayload({
    videoPath: `kyc/${faceUid}/video-a1b2c3.mp4`,
    consentVersion: "FACE_ONLY_V2_2026-12",
    consentAccepted: false
  }, faceUid), /CONSENT_REQUIRED/);
});

test("rejects unsupported video media extensions", () => {
  assert.throws(() => validateCustomerFaceKycPayload({
    videoPath: `kyc/${faceUid}/video-a1b2c3.jpg`,
    consentVersion: "FACE_ONLY_V2_2026-12",
    consentAccepted: true
  }, faceUid), /INVALID_VIDEO_PATH/);
});

test("rejects the previous face consent version after the image storage change", () => {
  assert.throws(() => validateCustomerFaceKycPayload({
    videoPath: `kyc/${faceUid}/video-a1b2c3.mp4`,
    consentVersion: "FACE_ONLY_V1_2026-12",
    consentAccepted: true
  }, faceUid), /INVALID_CONSENT_VERSION/);
});

test("rejects unexpected selfie Storage paths because face images live in Firestore", () => {
  assert.throws(() => validateCustomerFaceKycPayload({
    selfiePath: `kyc/${faceUid}/selfie-a1b2c3.jpg`,
    videoPath: `kyc/${faceUid}/video-a1b2c3.mp4`,
    consentVersion: "FACE_ONLY_V2_2026-12",
    consentAccepted: true
  }, faceUid), /INVALID_ARGUMENT/);
});

test("requires a reason for rejecting a KYC record", () => {
  assert.throws(() => validateReviewCustomerKycPayload({
    customerUid: faceUid,
    decision: "REJECTED",
    note: "No"
  }), /INVALID_REVIEW_NOTE/);
});

test("accepts valid officer decisions and rejects unsupported states", () => {
  assert.equal(validateReviewCustomerKycPayload({
    customerUid: faceUid,
    decision: "REJECTED",
    note: "Ảnh selfie không rõ khuôn mặt."
  }).decision, "REJECTED");
  assert.throws(() => validateReviewCustomerKycPayload({
    customerUid: faceUid,
    decision: "PENDING",
    note: ""
  }), /INVALID_DECISION/);
});
