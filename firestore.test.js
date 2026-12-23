const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_gate_1";
const BOB_UID = "bob_gate_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function googleClaims(email) {
  return {
    firebase: { sign_in_provider: "google.com" },
    email,
    email_verified: true,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Two devices using the same Google account share the same Firebase UID and KapiKluska package data", async () => {
  const accountUid = "same_google_account_uid";
  const googleClaims = {
    firebase: { sign_in_provider: "google.com" },
    email: "warehouse.operator@example.com",
    email_verified: true,
  };
  // Each test context represents a separate Android installation/device.
  const deviceA = testEnv.authenticatedContext(accountUid, googleClaims).firestore();
  const deviceB = testEnv.authenticatedContext(accountUid, googleClaims).firestore();

  await assertSucceeds(
    deviceA.collection("packages").doc("awb-multi-device-1").set({
      id: "awb-multi-device-1",
      awb: "123456789012",
      colli: 2,
      weight: 5.5,
      scanned: 0,
      status: "ZOSTAJE",
      dest: "PATON",
      dateIn: "2026-12-02",
      source: "MANUAL",
      colliSource: "NONE",
      weightSource: "NONE",
    })
  );

  const visibleOnDeviceB = await assertSucceeds(
    deviceB.collection("packages").doc("awb-multi-device-1").get()
  );
  assert.equal(visibleOnDeviceB.data().awb, "123456789012");

  await assertSucceeds(
    deviceB.collection("packages").doc("awb-multi-device-1").update({
      status: "WYDANE",
      dest: "B25",
    })
  );

  const updatedOnDeviceA = await assertSucceeds(
    deviceA.collection("packages").doc("awb-multi-device-1").get()
  );
  assert.equal(updatedOnDeviceA.data().status, "WYDANE");
  assert.equal(updatedOnDeviceA.data().dest, "B25");
});

test("Unauthenticated and anonymous Firebase sessions are denied across PACZKI, GATE, and T1/MRN; verified Google operators succeed", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const anonDb = testEnv.authenticatedContext("anon_device_1", {
    firebase: { sign_in_provider: "anonymous" },
  }).firestore();
  const unverifiedGoogleDb = testEnv.authenticatedContext("unverified_google_1", {
    firebase: { sign_in_provider: "google.com" },
    email: "unverified@example.com",
    email_verified: false,
  }).firestore();
  const workerUid = "worker_google_1";
  const workerDb = testEnv.authenticatedContext(workerUid, googleClaims("worker@example.com")).firestore();
  const nowMs = Date.now();
  const nowTs = new Date(nowMs - 1000);

  await assertFails(unauthDb.collection("gate_deliveries").get());
  await assertFails(anonDb.collection("gate_deliveries").get());
  await assertFails(anonDb.collection("packages").get());
  await assertFails(anonDb.collection("active_users").get());
  await assertFails(unverifiedGoogleDb.collection("gate_deliveries").get());
  await assertSucceeds(workerDb.collection("gate_deliveries").get());

  await assertFails(
    unauthDb.collection("gate_deliveries").doc("del-unauth").set({
      reference: "AWZ-1", kind: "IMPORT", supplier: "Trans",
      plannedUnits: 5, alley: "ML-10", notes: "",
      createdAt: nowMs, updatedAt: nowMs,
      createdByUid: "unauth", updatedByUid: "unauth",
      serverCreatedAt: nowTs, serverUpdatedAt: nowTs,
    })
  );

  await assertFails(
    anonDb.collection("gate_deliveries").doc("del-anon-worker").set({
      reference: "AWZ-1", kind: "IMPORT", supplier: "Trans",
      plannedUnits: 5, alley: "ML-10", notes: "",
      createdAt: nowMs, updatedAt: nowMs,
      createdByUid: "anon_device_1", updatedByUid: "anon_device_1",
      serverCreatedAt: nowTs, serverUpdatedAt: nowTs,
    })
  );

  await assertSucceeds(
    workerDb.collection("gate_deliveries").doc("del-google-worker").set({
      reference: "AWZ-1", kind: "IMPORT", supplier: "Trans",
      plannedUnits: 5, alley: "ML-10", notes: "",
      createdAt: nowMs, updatedAt: nowMs,
      createdByUid: workerUid, updatedByUid: workerUid,
      serverCreatedAt: nowTs, serverUpdatedAt: nowTs,
    })
  );

  await assertFails(
    workerDb.collection("gate_user_roles").doc("role-worker").set({
      username: "Operator", roles: ["WAREHOUSE"],
      updatedAt: nowMs, updatedByUid: workerUid, serverUpdatedAt: nowTs,
    })
  );

  await assertFails(
    unauthDb.collection("gate_units").doc("unit-unauth").set({
      deliveryId: "del-google-worker", externalCode: "0001596257",
      unitType: "PALETA", state: "IN_STAGING",
      createdAt: nowMs, updatedAt: nowMs,
      createdByUid: "unauth", updatedByUid: "unauth",
      serverCreatedAt: nowTs, serverUpdatedAt: nowTs,
    })
  );
});

test("KapiKluska Global CFS export dossier: Booking, File/HBL, ADR UN, C.I.R., Admin Report, Seals, Locations & Photo Categories succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, googleClaims("alice@example.com")).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, googleClaims("bob@example.com")).firestore();
  const createdTs = new Date(Date.now() - 5000);
  const nowMs = Date.now();

  await assertSucceeds(
    aliceDb.collection("gate_deliveries").doc("del-cfs-1").set({
      reference: "33052-2026",
      kind: "EXPORT",
      supplier: "DTA Customs",
      principal: "Magazyn Wro",
      bookingRef: "BK-889911",
      fileHbl: "HBL-WRO-09",
      shipper: "TechPol Sp. z o.o.",
      consignee: "Global Cargo GmbH",
      etd: "2026-12-03",
      originKind: "PIERWOTNE",
      plannedUnits: 3,
      grossWeightKg: 420.5,
      alley: "ML-10",
      notes: "Dostawa eksportowa CFS",
      adrUnCode: "3481",
      adrClass: "9",
      adrPackingGroup: "II",
      adrNotes: "Baterie litowo-jonowe w urządzeniach",
      sealNumbers: "PL-900123",
      cirStatus: "OK",
      cirNotes: "Brak uszkodzeń opakowań",
      createdAt: nowMs,
      updatedAt: nowMs,
      plannedAt: nowMs + 3600000,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: createdTs,
      serverUpdatedAt: createdTs,
    })
  );

  // Second operator sends 100% admin report, updates container/priority/CUT-OFF, and relocates delivery
  await assertSucceeds(
    bobDb.collection("gate_deliveries").doc("del-cfs-1").update({
      alley: "EXP-KONTENER",
      priority: "URGENT",
      containerType: "40'HC",
      containerNumber: "MSCU1234567",
      cutOffAt: nowMs + 7200000,
      reportSentAt: nowMs + 1500,
      reportSentBy: "Piotr Goździecki",
      updatedAt: nowMs + 1500,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field injection ("Shadow Update")
  await assertFails(
    bobDb.collection("gate_deliveries").doc("del-cfs-1").update({
      isVerifiedGhost: true,
      updatedAt: nowMs + 2000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid priority enum
  await assertFails(
    bobDb.collection("gate_deliveries").doc("del-cfs-1").update({
      priority: "CRITICAL_INVALID",
      updatedAt: nowMs + 2000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid cirStatus enum
  await assertFails(
    bobDb.collection("gate_deliveries").doc("del-cfs-1").update({
      cirStatus: "UNKNOWN_CIR",
      updatedAt: nowMs + 2000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampering immutable createdByUid fails
  await assertFails(
    bobDb.collection("gate_deliveries").doc("del-cfs-1").update({
      createdByUid: BOB_UID,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Create pallet unit with origin OBCE, packageCount, grossWeightKg, location ML-10, sealNumber
  await assertSucceeds(
    aliceDb.collection("gate_units").doc("unit-cfs-1").set({
      deliveryId: "del-cfs-1",
      externalCode: "0001596257",
      unitType: "PALETA",
      lengthCm: 33,
      widthCm: 24,
      heightCm: 50,
      origin: "OBCE",
      packageCount: 1,
      grossWeightKg: 140.0,
      location: "ML-10",
      sealNumber: "PL-900123",
      createdBy: "Piotr Goździecki",
      state: "IN_STAGING",
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: createdTs,
      serverUpdatedAt: createdTs,
    })
  );

  // Update unit seal & location
  await assertSucceeds(
    bobDb.collection("gate_units").doc("unit-cfs-1").update({
      location: "EXP-KONTENER",
      sealNumber: "PL-900999",
      updatedAt: nowMs + 2000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Categorized photo metadata create (ON_TRUCK) & cross-user delete denial
  await assertSucceeds(
    aliceDb.collection("gate_photos").doc("photo-truck-1").set({
      deliveryId: "del-cfs-1",
      relativePath: "gate/photos/photo-truck-1.jpg",
      displayName: "Zdjęcie na aucie",
      category: "ON_TRUCK",
      storagePath: "gate_photos/del-cfs-1/photo-truck-1.jpg",
      syncStatus: "SYNCED",
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: createdTs,
      serverUpdatedAt: createdTs,
    })
  );

  // Invalid photo category rejected
  await assertFails(
    bobDb.collection("gate_photos").doc("photo-truck-1").update({
      category: "INVALID_CATEGORY",
      updatedAt: nowMs + 3000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 1000),
    })
  );

  // Photo blob create, read across devices, and delete
  await assertSucceeds(
    aliceDb.collection("gate_photo_blobs").doc("photo-truck-1").set({
      photoId: "photo-truck-1",
      deliveryId: "del-cfs-1",
      base64Data: "dGVzdF9qcGVnX2Jhc2U2NA==",
      sizeBytes: 1024,
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: createdTs,
      serverUpdatedAt: createdTs,
    })
  );

  const bobBlobSnap = await bobDb.collection("gate_photo_blobs").doc("photo-truck-1").get();
  assert.equal(bobBlobSnap.data().base64Data, "dGVzdF9qcGVnX2Jhc2U2NA==");

  await assertSucceeds(bobDb.collection("gate_photo_blobs").doc("photo-truck-1").delete());
  await assertSucceeds(bobDb.collection("gate_photos").doc("photo-truck-1").delete());
});

test("GATE audit & reopen history reject updates and future timestamps, while verified operators can clear them", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, googleClaims("alice@example.com")).firestore();
  const validTs = new Date(Date.now() - 1000);
  const futureTs = new Date(Date.now() + 60000);

  await assertSucceeds(
    aliceDb.collection("gate_audit").doc("ev-1").set({
      deliveryId: "del-cfs-1",
      unitCode: "0001596257",
      action: "REPORT_SENT",
      details: "Raport przekazany do administracji 100%",
      createdAt: Date.now(),
      createdByUid: ALICE_UID,
      serverCreatedAt: validTs,
    })
  );

  await assertFails(aliceDb.collection("gate_audit").doc("ev-1").update({ details: "Zmieniono" }));
  await assertFails(unauthDb.collection("gate_audit").doc("ev-1").delete());
  await assertSucceeds(aliceDb.collection("gate_audit").doc("ev-1").delete());

  await assertFails(
    aliceDb.collection("gate_audit").doc("ev-2").set({
      action: "UNIT_BLOCKED",
      details: "Future test",
      createdAt: Date.now(),
      createdByUid: ALICE_UID,
      serverCreatedAt: futureTs,
    })
  );

  await assertFails(
    aliceDb.collection("gate_dispatch_reopen_history").doc("reopen-1").set({
      dispatchId: "disp-1",
      reason: "short",
      reopenedBy: "Piotr",
      previousCompletedAt: Date.now() - 5000,
      reopenedAt: Date.now(),
      createdByUid: ALICE_UID,
      serverCreatedAt: validTs,
    })
  );

  await assertSucceeds(
    aliceDb.collection("gate_dispatch_reopen_history").doc("reopen-2").set({
      dispatchId: "disp-1",
      reason: "Korekta załadunku przy rampie",
      reopenedBy: "Piotr",
      previousCompletedAt: Date.now() - 5000,
      reopenedAt: Date.now(),
      createdByUid: ALICE_UID,
      serverCreatedAt: validTs,
    })
  );
  await assertFails(aliceDb.collection("gate_dispatch_reopen_history").doc("reopen-2").update({ reason: "Zmiana powodu" }));
  await assertSucceeds(aliceDb.collection("gate_dispatch_reopen_history").doc("reopen-2").delete());
});

test("GATE vehicles/carriers & ramp slots: authenticated operators succeed, invalid statuses and unauthenticated fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, googleClaims("alice@example.com")).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, googleClaims("bob@example.com")).firestore();
  const validTs = new Date(Date.now() - 2000);
  const nowMs = Date.now();

  await assertFails(unauthDb.collection("gate_drivers").get());

  await assertSucceeds(
    aliceDb.collection("gate_dispatches").doc("disp-slot-1").set({
      reference: "WYD-SLOT-1",
      vehicle: "DW 9988A",
      driver: "TransPol",
      ramp: "Outbound Slot 1",
      slotStartTime: nowMs + 3600000,
      slotEndTime: nowMs + 7200000,
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: validTs,
      serverUpdatedAt: validTs,
    })
  );

  await assertSucceeds(
    aliceDb.collection("gate_drivers").doc("drv-1").set({
      name: "DW 9988A • TransPol",
      company: "TransPol",
      licensePlate: "DW 9988A",
      phone: "",
      badgeNumber: "AWZ-14",
      checkInTime: nowMs,
      status: "CHECKED_IN",
      notes: "",
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: validTs,
      serverUpdatedAt: validTs,
    })
  );

  await assertSucceeds(
    bobDb.collection("gate_drivers").doc("drv-1").update({
      status: "AT_RAMP",
      notes: "Rampa: R-01",
      updatedAt: nowMs + 1000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    bobDb.collection("gate_drivers").doc("drv-1").update({
      status: "UNKNOWN_STATUS",
      updatedAt: nowMs + 2000,
      updatedByUid: BOB_UID,
      serverUpdatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.collection("gate_drivers").doc("drv-1").delete());
});

test("Paczki active_users presence & multi-user GATE IN_STAGING unit cleanup succeed while LOADED deletes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, googleClaims("alice@example.com")).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, googleClaims("bob@example.com")).firestore();
  const nowMs = Date.now();
  const validTs = new Date(nowMs - 1000);

  await assertSucceeds(
    aliceDb.collection("active_users").doc("Operator_1").set({
      username: "Operator 1",
      lastActive: nowMs,
    })
  );
  await assertFails(
    aliceDb.collection("active_users").doc("Operator_1").set({
      username: "",
      lastActive: nowMs,
    })
  );

  await assertSucceeds(
    aliceDb.collection("gate_units").doc("unit-del-1").set({
      deliveryId: "del-cfs-1",
      externalCode: "0001596299",
      unitType: "PALETA",
      state: "IN_STAGING",
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: validTs,
      serverUpdatedAt: validTs,
    })
  );

  // Another authenticated operator can clean up an erroneous IN_STAGING scan
  await assertSucceeds(bobDb.collection("gate_units").doc("unit-del-1").delete());

  // Loaded unit cannot be deleted
  await assertSucceeds(
    aliceDb.collection("gate_units").doc("unit-loaded-1").set({
      deliveryId: "del-cfs-1",
      externalCode: "0001596298",
      unitType: "KARTON",
      state: "LOADED",
      dispatchId: "disp-1",
      createdAt: nowMs,
      updatedAt: nowMs,
      createdByUid: ALICE_UID,
      updatedByUid: ALICE_UID,
      serverCreatedAt: validTs,
      serverUpdatedAt: validTs,
    })
  );
  await assertFails(aliceDb.collection("gate_units").doc("unit-loaded-1").delete());
  const adminDb = testEnv.authenticatedContext("admin_uid_1", googleClaims("xelnarek2@gmail.com")).firestore();
  await assertSucceeds(adminDb.collection("gate_units").doc("unit-loaded-1").delete());
});



test("Authenticated PACZKI snapshot listener receives a remote write and update without polling", { timeout: 15000 }, async () => {
  const writerDb = testEnv.authenticatedContext(ALICE_UID, googleClaims("alice@example.com")).firestore();
  const observerDb = testEnv.authenticatedContext(BOB_UID, googleClaims("bob@example.com")).firestore();
  const packageId = "realtime_listener_smoke_1";
  const writerRef = writerDb.collection("packages").doc(packageId);
  const observerRef = observerDb.collection("packages").doc(packageId);

  let unsubscribe = () => {};
  const remoteUpdate = new Promise((resolve, reject) => {
    const timeout = setTimeout(() => {
      unsubscribe();
      reject(new Error("Second authenticated client did not receive the Firestore snapshot update within 8 seconds."));
    }, 8000);

    unsubscribe = observerRef.onSnapshot(
      { includeMetadataChanges: true },
      (snapshot) => {
        if (!snapshot.exists) return;
        const data = snapshot.data();
        if (data.status === "WYDANE" && data.dest === "B25") {
          clearTimeout(timeout);
          unsubscribe();
          resolve(data);
        }
      },
      (error) => {
        clearTimeout(timeout);
        unsubscribe();
        reject(error);
      }
    );
  });

  await assertSucceeds(writerRef.set({
    awb: "1234567890123",
    colli: 2,
    weight: 1.25,
    scanned: 0,
    status: "ZOSTAJE",
    dest: "PATON",
    dateIn: "2026-12-01",
    historyTime: "",
    source: "MANUAL",
    colliSource: "MANUAL",
    weightSource: "MANUAL",
  }));

  await assertSucceeds(writerRef.update({
    status: "WYDANE",
    dest: "B25",
    historyTime: "2026-12-01 04:00",
  }));

  const received = await remoteUpdate;
  assert.strictEqual(received.status, "WYDANE");
  assert.strictEqual(received.dest, "B25");
  assert.strictEqual(received.awb, "1234567890123");
});


function waitForCollectionDocument(collectionRef, documentId, predicate, label, timeoutMs = 8000) {
  let unsubscribe = () => {};
  return new Promise((resolve, reject) => {
    const timeout = setTimeout(() => {
      unsubscribe();
      reject(new Error(`${label}: snapshot listener did not receive the remote update within ${timeoutMs} ms.`));
    }, timeoutMs);

    unsubscribe = collectionRef.onSnapshot(
      { includeMetadataChanges: true },
      (snapshot) => {
        const document = snapshot.docs.find((item) => item.id === documentId);
        if (!document) return;
        const data = document.data();
        if (predicate(data)) {
          clearTimeout(timeout);
          unsubscribe();
          resolve(data);
        }
      },
      (error) => {
        clearTimeout(timeout);
        unsubscribe();
        reject(error);
      }
    );
  });
}

test("Google-authenticated T1/MRN and GATE snapshot listeners receive remote changes without polling", { timeout: 15000 }, async () => {
  const writerDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { sign_in_provider: "google.com" },
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const observerDb = testEnv.authenticatedContext(BOB_UID, {
    firebase: { sign_in_provider: "google.com" },
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const anonymousDb = testEnv.authenticatedContext("t1_anonymous_device", {
    firebase: { sign_in_provider: "anonymous" },
  }).firestore();
  await assertFails(anonymousDb.collection("atypical_records").get());
  const nowMs = Date.now();
  const pastTimestamp = new Date(nowMs - 1000);

  const atypicalId = "KK-NST-20261201-LIVE0001";
  const deliveryId = "realtime_listener_gate_1";

  // Register remote observers before any writes occur.
  const received = Promise.all([
    waitForCollectionDocument(
      observerDb.collection("atypical_records"),
      atypicalId,
      (data) => data.status === "WYDANO",
      "T1/MRN"
    ),
    waitForCollectionDocument(
      observerDb.collection("gate_deliveries"),
      deliveryId,
      (data) => data.alley === "LIVE-UPDATED",
      "GATE"
    ),
  ]);

  const atypicalRef = writerDb.collection("atypical_records").doc(atypicalId);
  await assertSucceeds(atypicalRef.set({
    id: atypicalId,
    documentGroupId: "realtime-group-1",
    documentNumber: "26PL00012345",
    documentType: "T1",
    carrierSide: "DHL",
    packageIndex: 1,
    packageTotal: 1,
    status: "W MAGAZYNIE",
    notes: "Realtime listener smoke test",
    createdAt: nowMs,
    updatedAt: nowMs,
    createdBy: "Operator test",
  }));
  await assertSucceeds(atypicalRef.update({
    status: "WYDANO",
    updatedAt: nowMs + 1,
  }));

  const deliveryRef = writerDb.collection("gate_deliveries").doc(deliveryId);
  await assertSucceeds(deliveryRef.set({
    reference: "LIVE-TEST-1",
    kind: "IMPORT",
    supplier: "DTA",
    plannedUnits: 1,
    alley: "TEST-AREA",
    notes: "Realtime listener smoke test",
    createdAt: nowMs,
    updatedAt: nowMs,
    createdByUid: ALICE_UID,
    updatedByUid: ALICE_UID,
    serverCreatedAt: pastTimestamp,
    serverUpdatedAt: pastTimestamp,
  }));
  await assertSucceeds(deliveryRef.update({
    alley: "LIVE-UPDATED",
    updatedAt: nowMs + 1,
    updatedByUid: ALICE_UID,
    serverUpdatedAt: new Date(Date.now() - 500),
  }));

  const [atypicalData, deliveryData] = await received;
  assert.strictEqual(atypicalData.status, "WYDANO");
  assert.strictEqual(atypicalData.documentNumber, "26PL00012345");
  assert.strictEqual(deliveryData.alley, "LIVE-UPDATED");
  assert.strictEqual(deliveryData.reference, "LIVE-TEST-1");
});

test("GATE role assignment requires admin while package cleanup and shared-email multi-device presence work", async () => {
  const sharedAccountPhone1 = testEnv.authenticatedContext(ALICE_UID, googleClaims("ceneo@example.com")).firestore();
  const sharedAccountPhone2 = testEnv.authenticatedContext(ALICE_UID, googleClaims("ceneo@example.com")).firestore();
  const adminDb = testEnv.authenticatedContext("admin_piotr_uid", googleClaims("Xelnarek@gmail.com")).firestore();
  const nowMs = Date.now();
  const pastTs = new Date(nowMs - 1000);

  // Two phones sharing the same Google account register distinct presence docs with device metadata
  const docPhone1 = `${ALICE_UID}_dev1111`;
  const docPhone2 = `${ALICE_UID}_dev2222`;
  await assertSucceeds(
    sharedAccountPhone1.collection("active_users").doc(docPhone1).set({
      uid: ALICE_UID,
      email: "ceneo@example.com",
      username: "Ceneo",
      installationId: "dev1111",
      sessionId: "sess1",
      deviceName: "Zebra TC21",
      appPackage: "com.aistudio.kapikluska.kf5f.svotlh",
      appVersion: "1.4",
      connectionState: "ONLINE",
      syncState: "SYNCED",
      pendingCount: 0,
      lastActive: nowMs,
    })
  );
  await assertSucceeds(
    sharedAccountPhone2.collection("active_users").doc(docPhone2).set({
      uid: ALICE_UID,
      email: "ceneo@example.com",
      username: "Ceneo",
      installationId: "dev2222",
      sessionId: "sess2",
      deviceName: "Samsung A55 Clone",
      appPackage: "com.aistudio.kapikluska.kf5f.clone",
      appVersion: "1.4",
      connectionState: "ONLINE",
      syncState: "SYNCED",
      pendingCount: 0,
      lastActive: nowMs,
    })
  );
  const presenceSnap = await sharedAccountPhone1.collection("active_users").get();
  assert.strictEqual(presenceSnap.size, 2);

  // Logging out Phone 1 deletes only Phone 1 presence doc without touching Phone 2; Bob cannot delete Alice's doc
  const bobDb = testEnv.authenticatedContext(BOB_UID, googleClaims("bob@example.com")).firestore();
  await assertFails(bobDb.collection("active_users").doc(docPhone2).delete());
  await assertSucceeds(sharedAccountPhone1.collection("active_users").doc(docPhone1).delete());
  const remainingPresence = await sharedAccountPhone2.collection("active_users").get();
  assert.strictEqual(remainingPresence.size, 1);
  assert.strictEqual(remainingPresence.docs[0].id, docPhone2);

  // Verified Google warehouse users can delete packages and manage gate_user_roles
  await assertSucceeds(
    sharedAccountPhone1.collection("packages").doc("pkg-admin-delete-check").set({
      id: "pkg-admin-delete-check",
      awb: "1234567890",
      colli: 1,
      weight: 2.0,
      scanned: 0,
      status: "OCZEKIWANIE",
      dest: "BRAK",
      dateIn: "2026-12-04",
      source: "MANUAL",
      colliSource: "NONE",
      weightSource: "NONE",
    })
  );
  await assertSucceeds(sharedAccountPhone1.collection("packages").doc("pkg-admin-delete-check").delete());

  // Non-anonymous authenticated users can read and append valid reopen events
  await assertSucceeds(
    sharedAccountPhone1.collection("gate_dispatch_reopen_history").doc("reopen-valid-1").set({
      dispatchId: "disp-1",
      reason: "Błędnie zeskanowana paleta nr 2",
      reopenedBy: "Ceneo",
      previousCompletedAt: nowMs - 10000,
      reopenedAt: nowMs,
      createdByUid: ALICE_UID,
      serverCreatedAt: pastTs,
    })
  );
  await assertSucceeds(sharedAccountPhone2.collection("gate_dispatch_reopen_history").limit(100).get());

  // Any verified warehouse user may read role assignments, but only an administrator may change them.
  await assertSucceeds(
    adminDb.collection("gate_user_roles").doc("role_mag01").set({
      username: "MAG-01",
      roles: ["WAREHOUSE"],
      updatedAt: nowMs,
      updatedByUid: "admin_piotr_uid",
      serverUpdatedAt: pastTs,
    })
  );
  await assertSucceeds(sharedAccountPhone1.collection("gate_user_roles").get());
  await assertFails(
    sharedAccountPhone1.collection("gate_user_roles").doc("role_mag01").set({
      username: "MAG-01",
      roles: ["MANAGER"],
      updatedAt: nowMs,
      updatedByUid: ALICE_UID,
      serverUpdatedAt: pastTs,
    })
  );
  const savedRole = await sharedAccountPhone1.collection("gate_user_roles").doc("role_mag01").get();
  assert.deepEqual(savedRole.data().roles, ["WAREHOUSE"]);
  await assertFails(sharedAccountPhone1.collection("gate_user_roles").doc("role_mag01").delete());
});
