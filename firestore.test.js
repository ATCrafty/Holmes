const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_sherlock_1";
const BOB_UID = "bob_moriarty_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validInvestigationPayload(userId, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    userId,
    query: "Best open-source mechanical keyboards",
    verdict: "Keychron Q1 Pro and NuPhy Air75 lead community recommendations across Reddit and tech forums.",
    executiveSummary: "Wikipedia outlines mechanical switch mechanics [W1], while Reddit threads favor gasket-mounted aluminum builds [R1].",
    keyFacts: [
      {
        category: "CONSENSUS",
        fact: "Hot-swappable PCBs and QMK/VIA firmware are top priorities on r/MechanicalKeyboards.",
        sourceRef: "[R1] Reddit",
      },
    ],
    pros: ["Gasket mount typing feel", "QMK/VIA customizability"],
    cons: ["Higher weight and price"],
    followUpQueries: ["Best linear switches for quiet office use"],
    sources: [
      {
        refId: "R1",
        title: "Best mechanical keyboard 2026?",
        url: "https://www.reddit.com/r/MechanicalKeyboards/comments/123",
        platform: "REDDIT",
        snippet: "Community guide",
        meta: "r/MechanicalKeyboards",
        score: 420,
        commentsCount: 85,
      },
    ],
    sourceCount: 1,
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

test("Unauthenticated user cannot read or write investigations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("investigations").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("investigations")
      .doc("inv_1")
      .set(validInvestigationPayload(ALICE_UID))
  );
});

test("Owner can create, list, pin-update, and delete own investigation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("investigations");

  // Create
  await assertSucceeds(col.doc("inv_1").set(validInvestigationPayload(ALICE_UID)));

  // List matching Kotlin orderBy("createdAt", DESCENDING)
  await assertSucceeds(col.orderBy("createdAt", "desc").get());

  // Partial pin update
  await assertSucceeds(
    col.doc("inv_1").update({
      pinned: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rename query update
  await assertSucceeds(
    col.doc("inv_1").update({
      query: "Renamed keyboard research",
      updatedAt: new Date(Date.now() - 250),
    })
  );

  // Delete
  await assertSucceeds(col.doc("inv_1").delete());
});

test("Rejects @DocumentId 'id' field, ghost fields, future timestamps, and immutable field tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("investigations");

  // Reject extra 'id' field
  await assertFails(
    col.doc("inv_bad_id").set(validInvestigationPayload(ALICE_UID, { id: "inv_bad_id" }))
  );

  // Reject ghost field
  await assertFails(
    col.doc("inv_ghost").set(validInvestigationPayload(ALICE_UID, { isAdmin: true }))
  );

  // Reject future timestamp
  await assertFails(
    col.doc("inv_future").set(
      validInvestigationPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Seed valid doc then reject createdAt mutation
  await assertSucceeds(col.doc("inv_imm").set(validInvestigationPayload(ALICE_UID)));
  await assertFails(
    col.doc("inv_imm").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Cross-user access is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("investigations")
      .doc("bob_case")
      .set(validInvestigationPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobCol = aliceDb.collection("users").doc(BOB_UID).collection("investigations");

  await assertFails(bobCol.get());
  await assertFails(bobCol.doc("bob_case").get());
  await assertFails(
    bobCol.doc("bob_case").update({ pinned: true, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(bobCol.doc("bob_case").delete());
  await assertFails(
    bobCol.doc("hijack").set(validInvestigationPayload(ALICE_UID))
  );
});
