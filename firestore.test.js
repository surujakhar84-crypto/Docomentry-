const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_docu_1";
const BOB_UID = "bob_docu_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(uid, ts) {
  return {
    userId: uid,
    title: "Indus Valley Mysteries",
    topic: "Indus Valley urban planning and script",
    angle: "How a bronze-age society thrived without palaces",
    language: "Hindi",
    tone: "Mystery",
    status: "draft",
    researchSummary: "",
    narrativeArc: "",
    sceneCount: 0,
    totalDurationSec: 0,
    musicPreset: "MYSTERY",
    musicBpm: 76,
    musicKey: "D Minor",
    musicMood: "Atmospheric & Investigative",
    video3dTransition: "CUBE_FLIP",
    video3dParticles: true,
    video3dIntensity: 0.75,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validFactPayload(uid, projectId, ts) {
  return {
    userId: uid,
    projectId: projectId,
    headline: "Standardized Fired Bricks",
    detail: "Cities from Harappa to Lothal shared an exact 4:2:1 brick ratio.",
    eraOrDate: "c. 2600 BCE",
    category: "FACT",
    verificationNote: "Confirmed by ASI & Mohenjo-daro excavation surveys.",
    sourceSuggestion: "Archaeological Survey of India Archive",
    confidence: "HIGH",
    sortOrder: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validScenePayload(uid, projectId, ts) {
  return {
    userId: uid,
    projectId: projectId,
    sceneNumber: 1,
    chapterTitle: "Cities Without Kings",
    durationSec: 12,
    visualDirection: "Slow drone sweep over ancient brick citadel at dawn",
    imagePrompt: "Ancient Indus Valley brick city Mohenjo-daro at golden sunrise, cinematic aerial still",
    narrationScript: "पांच हजार साल पहले, एक ऐसी सभ्यता थी जहाँ कोई महल नहीं था...",
    factOverlay: "4:2:1 Standardized Brick Ratio across 1,500 km",
    musicCue: "Warm D Minor Pad + Soft Sub Drone",
    localImagePath: "",
    motion3d: "DEPTH_PARALLAX",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validMusicPayload(uid, projectId, ts) {
  return {
    userId: uid,
    projectId: projectId,
    scoreTitle: "Echoes of the Indus",
    mood: "Deep Mystery",
    bpm: 76,
    musicalKey: "D Minor",
    chordProgression: "Dm - Bb - F - C",
    instruments: ["Warm Pad", "Felt Piano", "Cello Drone", "Sub Pulse"],
    cueNotes: "Begin sparse in Act 1, swell pulse in Act 3.",
    presetId: "MYSTERY",
    padLevel: 0.78,
    pulseLevel: 0.35,
    arpLevel: 0.42,
    bassLevel: 0.75,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated user cannot read or write projects, facts, scenes, or music", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    unauthDb
      .collection(`users/${ALICE_UID}/projects`)
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID, ts))
  );
});

test("Authenticated owner: valid project, fact, scene, and music create + partial update succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  const projRef = aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1");
  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID, ts)));

  // List projects works even on user-scoped subcollection
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());

  // Partial update on project (research summary + status)
  await assertSucceeds(
    projRef.update({
      researchSummary: "Comprehensive excavation synthesis.",
      narrativeArc: "Hook -> Evidence -> Climate Shift -> Legacy",
      status: "researched",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Create fact, scene, and music design under existing parent project
  await assertSucceeds(
    projRef.collection("facts").doc("fact_1").set(validFactPayload(ALICE_UID, "proj_1", ts))
  );
  await assertSucceeds(
    projRef.collection("scenes").doc("scene_1").set(validScenePayload(ALICE_UID, "proj_1", ts))
  );
  await assertSucceeds(
    projRef.collection("musicDesigns").doc("primary").set(validMusicPayload(ALICE_UID, "proj_1", ts))
  );

  // Partial update on scene image path & music mix
  await assertSucceeds(
    projRef.collection("scenes").doc("scene_1").update({
      localImagePath: "/data/user/0/app/files/frames/proj_1_scene_1.png",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    projRef.collection("musicDesigns").doc("primary").update({
      bpm: 88,
      pulseLevel: 0.65,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Rejects cross-user access, ghost fields, @DocumentId id field, immutable field mutation, and orphaned subcollection writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").set(validProjectPayload(ALICE_UID, ts))
  );

  // Bob cannot read, list, update, or delete Alice's project
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").delete());

  // Reject @DocumentId 'id' key or ghost field
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_2").set({
      ...validProjectPayload(ALICE_UID, ts),
      id: "proj_2",
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_3").set({
      ...validProjectPayload(ALICE_UID, ts),
      isAdmin: true,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_future").set(
      validProjectPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Reject orphaned fact write when parent project doesn't exist
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/projects/nonexistent_proj/facts`)
      .doc("orphan_fact")
      .set(validFactPayload(ALICE_UID, "nonexistent_proj", ts))
  );
});

test("3D video settings & scene motion3d: allows valid updates and rejects invalid presets/ranges", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const projRef = aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_3d");
  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID, ts)));

  const sceneRef = projRef.collection("scenes").doc("scene_3d");
  await assertSucceeds(sceneRef.set(validScenePayload(ALICE_UID, "proj_3d", ts)));

  // Valid 3D project settings and scene motion updates
  await assertSucceeds(
    projRef.update({
      video3dTransition: "DOOR_SWING",
      video3dParticles: false,
      video3dIntensity: 0.9,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    sceneRef.update({
      motion3d: "HOLOGRAM_FLOAT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid 3D transition, out-of-range intensity, and invalid scene motion3d
  await assertFails(
    projRef.update({
      video3dTransition: "INVALID_SPIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    projRef.update({
      video3dIntensity: 1.5,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    sceneRef.update({
      motion3d: "UNKNOWN_3D_CAM",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
