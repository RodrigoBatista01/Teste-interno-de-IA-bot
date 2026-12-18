const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_docmind_123";
const BOB_UID = "bob_docmind_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function validProgramPayload(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name: "ERP Financeiro v5",
    description: "Sistema completo de faturamento, estoque e contas a pagar.",
    scopeNotice: "Responda apenas sobre rotinas do ERP Financeiro v5.",
    active: true,
    moduleCount: 0,
    totalChars: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validModulePayload(uid, programId, ts = new Date(Date.now() - 2000)) {
  const content = "Modulo 1: Para emitir NF-e acesse Faturamento > Nova Nota > F9.";
  return {
    userId: uid,
    programId,
    title: "Emissao de NF-e",
    category: "MANUAL",
    content,
    charCount: content.length,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validMessagePayload(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    programScopeId: "ALL_ACTIVE",
    role: "model",
    text: "Para emitir a NF-e, acesse Faturamento > Nova Nota e pressione F9.",
    modelUsed: "gemini-3.5-flash-lite",
    contextMode: "SMART_RAG",
    estimatedInputTokens: 420,
    matchedSources: ["ERP Financeiro v5 • Emissao de NF-e"],
    outOfScope: false,
    createdAt: ts,
  };
}

test("Unauthenticated users cannot read or write any DocMind collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("programs").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("programs")
      .doc("prog_1")
      .set(validProgramPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("modules").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );
});

test("Owner can create, list, partially update, and delete programs; invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const progRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("programs")
    .doc("prog_erp");

  await assertSucceeds(progRef.set(validProgramPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("programs")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Action: edit details
  await assertSucceeds(
    progRef.update({
      name: "ERP Financeiro v5.2",
      description: "Atualizado com reforma tributaria.",
      scopeNotice: "Somente modulo fiscal e estoque.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action: toggle active
  await assertSucceeds(
    progRef.update({
      active: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action: update cached stats
  await assertSucceeds(
    progRef.update({
      moduleCount: 3,
      totalChars: 12500,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Negative: shadow/ghost field rejected
  await assertFails(
    progRef.update({
      active: true,
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Negative: immutable createdAt change rejected
  await assertFails(
    progRef.update({
      name: "Tampered",
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Negative: @DocumentId "id" field in create payload rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("programs")
      .doc("prog_bad_id")
      .set({
        ...validProgramPayload(ALICE_UID, created),
        id: "prog_bad_id",
      })
  );

  // Negative: future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("programs")
      .doc("prog_future")
      .set(validProgramPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );

  await assertSucceeds(progRef.delete());
});

test("Modules enforce parent program existence, valid category, and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Orphan module rejected when parent program does not exist
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("modules")
      .doc("mod_orphan")
      .set(validModulePayload(ALICE_UID, "non_existent_prog", created))
  );

  // Create parent program first
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("programs")
      .doc("prog_1")
      .set(validProgramPayload(ALICE_UID, created))
  );

  const modRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("modules")
    .doc("mod_1");

  // Valid module creation succeeds
  await assertSucceeds(
    modRef.set(validModulePayload(ALICE_UID, "prog_1", created))
  );

  // Invalid category rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("modules")
      .doc("mod_bad_cat")
      .set({
        ...validModulePayload(ALICE_UID, "prog_1", created),
        category: "INVALID_CAT",
      })
  );

  // Partial update on module succeeds
  const updatedContent = "Conteudo atualizado sobre emissao de NFC-e e cancelamento.";
  await assertSucceeds(
    modRef.update({
      title: "Emissao de NF-e e NFC-e",
      category: "REGRAS",
      content: updatedContent,
      charCount: updatedContent.length,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Attempting to reparent module fails
  await assertFails(
    modRef.update({
      programId: "prog_other",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("modules")
      .doc("mod_1")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("modules").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("modules")
      .doc("mod_1")
      .delete()
  );
});

test("Messages allow owner create/list/delete and reject updates or cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const msgRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("messages")
    .doc("msg_1");

  await assertSucceeds(msgRef.set(validMessagePayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .orderBy("createdAt", "asc")
      .get()
  );

  // Updates to immutable messages rejected
  await assertFails(msgRef.update({ text: "Edited message" }));

  // Cross-user read rejected
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_1")
      .get()
  );

  // Owner delete succeeds
  await assertSucceeds(msgRef.delete());
});
