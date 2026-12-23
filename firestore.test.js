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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validScanPayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    objectName: "Solar Panel",
    category: "Technology",
    confidence: "High",
    language: "en",
    summary: "A photovoltaic panel that converts sunlight into electricity.",
    scienceExplanation: "Uses the photovoltaic effect in doped silicon semiconductors.",
    technologyDetails: "Monocrystalline silicon cells sealed under tempered glass.",
    historyOrigin: "First practical silicon solar cell was built in 1954 at Bell Labs.",
    usesList: ["Rooftop power", "Satellites"],
    advantagesList: ["Renewable", "Low maintenance"],
    disadvantagesList: ["Weather dependent", "Upfront cost"],
    positiveEffects: ["Reduces carbon emissions"],
    negativeEffects: ["Manufacturing waste recycling challenges"],
    pinned: false,
    createdAt: past,
    updatedAt: past,
    ...overrides,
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

test("Unauthenticated user cannot read or write scans or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("scans").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").set(validScanPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").collection("messages").get()
  );
});

test("Owner can list empty scans, create, toggle pin, translate, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const scansRef = aliceDb.collection("users").doc(ALICE_UID).collection("scans");

  // Empty subcollection list must succeed
  await assertSucceeds(scansRef.get());

  // Valid create (no @DocumentId `id` field)
  await assertSucceeds(scansRef.doc("scan_1").set(validScanPayload(ALICE_UID)));

  // Create with optional localImagePath succeeds
  await assertSucceeds(
    scansRef.doc("scan_2").set(validScanPayload(ALICE_UID, { localImagePath: "/files/scan_thumbs/scan_2.jpg" }))
  );

  // Pin toggle partial update succeeds
  await assertSucceeds(
    scansRef.doc("scan_1").update({
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Translate partial update succeeds
  await assertSucceeds(
    scansRef.doc("scan_1").update({
      objectName: "सौर पैनल",
      category: "Technology",
      confidence: "High",
      language: "hi",
      summary: "सूर्य के प्रकाश को बिजली में बदलने वाला पैनल।",
      scienceExplanation: "फोटोवोल्टिक प्रभाव का उपयोग करता है।",
      technologyDetails: "मोनोक्रिस्टलाइन सिलिकॉन सेल।",
      historyOrigin: "1954 में बेल लैब्स में निर्मित।",
      usesList: ["छत पर बिजली"],
      advantagesList: ["नवीकरणीय"],
      disadvantagesList: ["मौसम पर निर्भर"],
      positiveEffects: ["प्रदूषण कम करता है"],
      negativeEffects: ["रीसाइक्लिंग चुनौती"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId `id` field on create
  await assertFails(
    scansRef.doc("scan_ghost").set(validScanPayload(ALICE_UID, { id: "scan_ghost" }))
  );

  // Reject immutable createdAt mutation
  await assertFails(
    scansRef.doc("scan_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject future timestamp
  await assertFails(
    scansRef.doc("scan_future").set(
      validScanPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Reject invalid category
  await assertFails(
    scansRef.doc("scan_bad_cat").set(validScanPayload(ALICE_UID, { category: "Alien" }))
  );

  // Reject invalid value poisoning on pin update
  await assertFails(
    scansRef.doc("scan_1").update({
      pinned: "yes",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Delete succeeds
  await assertSucceeds(scansRef.doc("scan_2").delete());
});

test("Cross-user access to scans and messages is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).collection("scans").doc("bob_scan").set(validScanPayload(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("scans").doc("bob_scan").collection("messages").doc("m1").set({
      userId: BOB_UID,
      role: "user",
      text: "Hello?",
      language: "en",
      createdAt: new Date(Date.now() - 2000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("scans").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("scans").doc("bob_scan").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("scans").doc("bob_scan").update({
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("scans").doc("bob_scan").delete());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("scans").doc("bob_scan").collection("messages").get()
  );
});

test("Follow-up messages enforce parent scan existence, append-only immutability, and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const scanRef = aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_qa");
  const msgPayload = {
    userId: ALICE_UID,
    role: "user",
    text: "How long do solar panels last?",
    language: "en",
    createdAt: new Date(Date.now() - 1000),
  };

  // Orphaned message without parent scan fails
  await assertFails(scanRef.collection("messages").doc("msg_orphan").set(msgPayload));

  // Create parent scan
  await assertSucceeds(scanRef.set(validScanPayload(ALICE_UID)));

  // Valid message create & list succeed
  await assertSucceeds(scanRef.collection("messages").doc("msg_1").set(msgPayload));
  await assertSucceeds(scanRef.collection("messages").get());

  // Append-only: update must fail
  await assertFails(scanRef.collection("messages").doc("msg_1").update({ text: "Tampered" }));

  // Role spoof fails
  await assertFails(
    scanRef.collection("messages").doc("msg_2").set({ ...msgPayload, role: "system" })
  );

  // UserId spoof fails
  await assertFails(
    scanRef.collection("messages").doc("msg_3").set({ ...msgPayload, userId: BOB_UID })
  );

  // Owner delete cleanup succeeds
  await assertSucceeds(scanRef.collection("messages").doc("msg_1").delete());
});
