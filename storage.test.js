const fs = require("node:fs/promises");
const { test } = require("node:test");
const assert = require("node:assert/strict");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { ref, uploadBytes, getMetadata } = require("firebase/storage");

let testEnv;

test.before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: "demo-no-project",
    storage: { rules: await fs.readFile("storage.rules", "utf8") },
  });
});

test.after(async () => {
  await testEnv?.cleanup();
});

test.beforeEach(async () => {
  await testEnv.clearStorage();
});

test("Verified Google warehouse sessions can share GATE JPEG photos across devices", async () => {
  const deviceA = testEnv.authenticatedContext("warehouse-device-a", {
    firebase: { sign_in_provider: "google.com" },
    email: "xelnarek2@gmail.com",
    email_verified: true,
  }).storage();
  const deviceB = testEnv.authenticatedContext("warehouse-device-b", {
    firebase: { sign_in_provider: "google.com" },
    email: "operator@example.com",
    email_verified: true,
  }).storage();
  const path = "gate_photos/delivery-1/photo-1.jpg";
  const jpegBytes = new Uint8Array([0xff, 0xd8, 0xff, 0xd9]);

  await assertSucceeds(uploadBytes(ref(deviceA, path), jpegBytes, { contentType: "image/jpeg" }));
  const metadata = await getMetadata(ref(deviceB, path));
  assert.equal(metadata.size, jpegBytes.length);
  assert.equal(metadata.contentType, "image/jpeg");
});

test("GATE photo storage denies unauthenticated, anonymous, and invalid file types", async () => {
  const unauthenticated = testEnv.unauthenticatedContext().storage();
  const anonymous = testEnv.authenticatedContext("warehouse-anon-c", {
    firebase: { sign_in_provider: "anonymous" },
  }).storage();
  const worker = testEnv.authenticatedContext("warehouse-device-c", {
    firebase: { sign_in_provider: "google.com" },
    email: "worker@example.com",
    email_verified: true,
  }).storage();
  const bytes = new Uint8Array([0xff, 0xd8, 0xff, 0xd9]);

  await assertFails(uploadBytes(
    ref(unauthenticated, "gate_photos/delivery-1/photo-unauth.jpg"),
    bytes,
    { contentType: "image/jpeg" }
  ));
  await assertFails(uploadBytes(
    ref(anonymous, "gate_photos/delivery-1/photo-anon.jpg"),
    bytes,
    { contentType: "image/jpeg" }
  ));
  await assertFails(uploadBytes(
    ref(worker, "gate_photos/delivery-1/photo-invalid.txt"),
    bytes,
    { contentType: "image/jpeg" }
  ));
  await assertFails(uploadBytes(
    ref(worker, "gate_photos/delivery-1/photo-invalid-type.jpg"),
    bytes,
    { contentType: "text/plain" }
  ));
});
