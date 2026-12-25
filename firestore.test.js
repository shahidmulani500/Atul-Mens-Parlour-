const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "admin_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "en",
      themeMode: "system",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection("bookings").get());
});

test("Owner can create, read, partially update, and delete own Firebase profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Patil",
      email: "alice@example.com",
      preferredLanguage: "en",
      themeMode: "system",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update preserving immutable createdAt & userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "mr",
      themeMode: "dark",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future Alice",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user access denied
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("User-scoped bookmarks enforce ownership, bounds, and partial update rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").set({
      userId: ALICE_UID,
      serviceId: "svc_haircut",
      serviceName: "Haircut",
      note: "Short fade",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Subcollection list works for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").get()
  );

  // Reject extra @DocumentId field inside map
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_2").set({
      id: "bm_2",
      userId: ALICE_UID,
      serviceId: "svc_beard",
      serviceName: "Beard Trim",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").update({
      note: "Zero fade",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user list & get denied
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").get());
});

test("Mirrored bookings and profiles are read-only and enforce owner/admin isolation", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(ADMIN_UID).set({ enabled: true });
    await db.collection("profiles").doc(ALICE_UID).set({ full_name: "Alice", role: "customer" });
    await db.collection("bookings").doc("bkg_1").set({ customer_id: ALICE_UID, booking_code: "AT-111111", status: "pending" });
    await db.collection("bookings").doc("bkg_2").set({ customer_id: BOB_UID, booking_code: "AT-222222", status: "confirmed" });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Owner can read own profile & filtered bookings; cannot write
  await assertSucceeds(aliceDb.collection("profiles").doc(ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("bookings").where("customer_id", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("bookings").get());
  await assertFails(aliceDb.collection("bookings").doc("bkg_1").update({ status: "confirmed" }));
  await assertFails(aliceDb.collection("profiles").doc(ALICE_UID).update({ role: "admin" }));

  // Cross-user reads denied
  await assertFails(bobDb.collection("profiles").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("bookings").doc("bkg_1").get());

  // Trusted admin doc holder can read mirrored records
  await assertSucceeds(adminDb.collection("profiles").get());
  await assertSucceeds(adminDb.collection("bookings").get());
  // Nobody can write admins from client
  await assertFails(adminDb.collection("admins").doc(ALICE_UID).set({ enabled: true }));
});
