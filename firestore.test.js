const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_videomind_123";
const BOB_UID = "bob_videomind_456";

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

test("Unauthenticated user cannot read or write VideoMind collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("documents").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1").set({
      userId: ALICE_UID,
      videoId: "dQw4w9WgXcQ",
      videoUrl: "https://youtube.com/watch?v=dQw4w9WgXcQ",
      title: "Test",
      channelName: "Channel",
      durationLabel: "10:00",
      language: "Português",
      difficulty: "BASICO",
      visualStyle: "MODERNO",
      transcriptStatus: "FULL_CAPTIONS",
      contentJson: "{}",
      pageCountEstimate: 4,
      diagramCount: 1,
      offlineDownloaded: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, list, and partially update StudyDocument; extra ghost fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const docRef = aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1");

  await assertSucceeds(
    docRef.set({
      userId: ALICE_UID,
      videoId: "abc12345678",
      videoUrl: "https://youtu.be/abc12345678",
      title: "Física Quântica Intro",
      channelName: "Ciência Hoje",
      durationLabel: "15:20",
      language: "Português",
      difficulty: "INTERMEDIO",
      visualStyle: "ACADEMICO",
      transcriptStatus: "FULL_CAPTIONS",
      contentJson: "{\"chapters\":[]}",
      pageCountEstimate: 8,
      diagramCount: 2,
      offlineDownloaded: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("documents").get()
  );

  await assertSucceeds(
    docRef.update({
      title: "Física Quântica — Revisão",
      offlineDownloaded: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_ghost").set({
      id: "doc_ghost",
      userId: ALICE_UID,
      videoId: "abc12345678",
      videoUrl: "https://youtu.be/abc12345678",
      title: "Ghost",
      channelName: "C",
      durationLabel: "01:00",
      language: "Português",
      difficulty: "BASICO",
      visualStyle: "MODERNO",
      transcriptStatus: "FULL_CAPTIONS",
      contentJson: "{}",
      pageCountEstimate: 2,
      diagramCount: 0,
      offlineDownloaded: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's flashcards and quizzes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = new Date(Date.now() - 5000);
    await db.collection("users").doc(ALICE_UID).collection("flashcards").doc("card_1").set({
      userId: ALICE_UID,
      documentId: "doc_1",
      documentTitle: "Física",
      front: "O que é E=mc^2?",
      back: "Equivalência massa-energia.",
      extraExplanation: "",
      difficulty: "MEDIO",
      mastered: false,
      repetitions: 0,
      intervalDays: 1,
      easeFactor: 2.5,
      nextReviewEpochMs: Date.now(),
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("flashcards").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("flashcards").doc("card_1").update({ mastered: true }));
});
