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

test("Unauthenticated users cannot read or write profiles or creations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("creations").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("creations").doc("c1").set({
      type: "style_transfer",
      title: "Unauthorized",
      prompt: "Hack",
      favorite: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, update, list, and delete their own creations matching Kotlin schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const later = new Date(Date.now() - 1000);

  // Exact create payload emitted by StudioCloudRepository (no @DocumentId `id`, null optionals omitted)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("creation_1").set({
      type: "style_transfer",
      title: "Post-Impressionism Style",
      prompt: "Balanced Post-Impressionism style transfer",
      styleName: "Post-Impressionism",
      localFileName: "prism_12345.jpg",
      favorite: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Text edit payload (with textContent, no localFileName)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("creation_2").set({
      type: "text_edit",
      title: "Polish",
      prompt: "Tighten this intro paragraph",
      textContent: "Polished editorial copy ready for launch.",
      favorite: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Exact partial update payload emitted by toggleFavorite
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("creation_1").update({
      favorite: true,
      updatedAt: later,
    })
  );

  // Exact list query emitted by observeCreations (ordered by createdAt desc)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations")
      .orderBy("createdAt", "desc")
      .limit(60)
      .get()
  );

  // Delete succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("creation_2").delete()
  );
});

test("Rejects cross-user reads/writes, ghost fields, future timestamps, and immutable mutations", async () => {
  const past = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 60000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).collection("creations").doc("bob_c1").set({
      type: "ai_edit",
      title: "Bob Edit",
      prompt: "Golden hour lighting",
      favorite: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("creations").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("creations").doc("bob_c1").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("creations").doc("bob_c1").update({
    favorite: true,
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Reject @DocumentId `id` or ghost fields on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("bad_ghost").set({
      id: "bad_ghost",
      type: "style_transfer",
      title: "Ghost",
      prompt: "Test",
      favorite: false,
      isAdmin: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("bad_time").set({
      type: "style_transfer",
      title: "Future",
      prompt: "Test",
      favorite: false,
      createdAt: future,
      updatedAt: future,
    })
  );

  // Reject invalid enum value
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("bad_type").set({
      type: "unknown_type",
      title: "Bad Type",
      prompt: "Test",
      favorite: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("User profile create, update, and isolation work properly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      displayName: "Alice",
      defaultStyleId: "post_impressionism",
      defaultStrength: "BALANCED",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultStyleId: "ukiyoe",
      defaultStrength: "BOLD",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot list all users
  await assertFails(aliceDb.collection("users").get());
  // Bob cannot read Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  // Cannot mutate createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
