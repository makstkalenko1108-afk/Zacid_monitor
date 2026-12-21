const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const VIEWER_UID = "viewer_alice";
const LEGACY_OP_UID = "legacy_operator_789";
const SUPERADMIN_UID = "owner_superadmin";
const LOCAL_SENDER_ID = "obs_9876abcd1234";
const SECOND_SENDER_ID = "obs_1111abcd2222";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTimestamp() {
  return new Date(Date.now() - 1000);
}

function futureTimestamp() {
  return new Date(Date.now() + 60000);
}

function validAdminTarget(id, adminUid, extra = {}) {
  return {
    id,
    type: "UAV",
    lat: 50.45,
    lng: 30.52,
    source: "admin",
    adminId: adminUid,
    adminName: "узшник",
    locationLabel: "Київ",
    quantity: 2,
    speedKmh: 185,
    isDowned: false,
    isFalling: false,
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
    ...extra,
  };
}

function validChatPayload(senderId, roomId = "general", extra = {}) {
  return {
    senderId,
    senderName: "Спостерігач Київ",
    roomId,
    text: "Шахед курсом на Київ",
    createdAt: pastTimestamp(),
    ...extra,
  };
}

async function seedRole(uid, role) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("roles").doc(uid).set({ role });
  });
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

test("Targets: superadmin creates/updates/deletes with source='admin'; unauthenticated viewer reads live", async () => {
  await seedRole(SUPERADMIN_UID, "superadmin");

  const adminDb = testEnv.authenticatedContext(SUPERADMIN_UID).firestore();
  const viewerDb = testEnv.unauthenticatedContext().firestore();

  // Superadmin creates UAV target
  const targetRef = adminDb.collection("targets").doc("adm_kyiv_1");
  await assertSucceeds(targetRef.set(validAdminTarget("adm_kyiv_1", SUPERADMIN_UID)));

  // Superadmin can also create REACTIVE_UAV and HELICOPTER targets
  await assertSucceeds(
    adminDb.collection("targets").doc("adm_rbpla_1").set(
      validAdminTarget("adm_rbpla_1", SUPERADMIN_UID, { type: "REACTIVE_UAV", speedKmh: 480 })
    )
  );
  await assertSucceeds(
    adminDb.collection("targets").doc("adm_heli_1").set(
      validAdminTarget("adm_heli_1", SUPERADMIN_UID, { type: "HELICOPTER", speedKmh: 220 })
    )
  );

  // Unauthenticated viewer (device B) can read and list targets
  const viewerSnap = await assertSucceeds(viewerDb.collection("targets").doc("adm_kyiv_1").get());
  if (!viewerSnap.exists || viewerSnap.data().source !== "admin") {
    throw new Error("Viewer did not see admin target with source='admin'");
  }
  await assertSucceeds(viewerDb.collection("targets").limit(200).get());

  // Superadmin moves/updates target
  await assertSucceeds(
    targetRef.update({
      lat: 50.52,
      lng: 30.79,
      locationLabel: "Бровари",
      updatedAt: pastTimestamp(),
    })
  );
  const movedSnap = await assertSucceeds(viewerDb.collection("targets").doc("adm_kyiv_1").get());
  if (movedSnap.data().locationLabel !== "Бровари") {
    throw new Error("Viewer did not see moved target");
  }

  // Superadmin deletes target -> viewer sees it gone
  await assertSucceeds(targetRef.delete());
  const deletedSnap = await assertSucceeds(viewerDb.collection("targets").doc("adm_kyiv_1").get());
  if (deletedSnap.exists) {
    throw new Error("Target should be deleted");
  }
});

test("Targets: rejects unauthenticated, regular viewer, legacy operator role, and invalid source='operator'", async () => {
  await seedRole(LEGACY_OP_UID, "operator");
  await seedRole("legacy_op_upper", "OPERATOR");
  await seedRole("legacy_admin", "ADMIN");
  await seedRole(SUPERADMIN_UID, "superadmin");

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const legacyOpDb = testEnv.authenticatedContext(LEGACY_OP_UID).firestore();
  const legacyOpUpperDb = testEnv.authenticatedContext("legacy_op_upper").firestore();
  const legacyAdminDb = testEnv.authenticatedContext("legacy_admin").firestore();
  const adminDb = testEnv.authenticatedContext(SUPERADMIN_UID).firestore();

  // Unauthenticated / viewer / legacy operator / legacy admin -> ALL DENIED
  await assertFails(unauthDb.collection("targets").doc("t1").set(validAdminTarget("t1", VIEWER_UID)));
  await assertFails(viewerDb.collection("targets").doc("t2").set(validAdminTarget("t2", VIEWER_UID)));
  await assertFails(legacyOpDb.collection("targets").doc("t3").set(validAdminTarget("t3", LEGACY_OP_UID)));
  await assertFails(legacyOpUpperDb.collection("targets").doc("t4").set(validAdminTarget("t4", "legacy_op_upper")));
  await assertFails(legacyAdminDb.collection("targets").doc("t5").set(validAdminTarget("t5", "legacy_admin")));

  // Unbounded list (>200 or missing limit) rejected
  await assertFails(unauthDb.collection("targets").get());
  await assertFails(unauthDb.collection("targets").limit(201).get());

  // Legacy source='operator' rejected even for superadmin
  await assertFails(
    adminDb.collection("targets").doc("bad_src").set(
      validAdminTarget("bad_src", SUPERADMIN_UID, { source: "operator" })
    )
  );
  // Future timestamp rejected
  await assertFails(
    adminDb.collection("targets").doc("bad_ts").set(
      validAdminTarget("bad_ts", SUPERADMIN_UID, { updatedAt: futureTimestamp() })
    )
  );
});

test("Roles: read-own only; clients cannot write/list; superadmin claim works", async () => {
  await seedRole(SUPERADMIN_UID, "superadmin");

  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const superDb = testEnv.authenticatedContext(SUPERADMIN_UID).firestore();
  const claimDb = testEnv.authenticatedContext("claim_owner", { role: "superadmin" }).firestore();

  // Read own allowed, read other denied, list denied
  await assertSucceeds(superDb.collection("roles").doc(SUPERADMIN_UID).get());
  await assertFails(viewerDb.collection("roles").doc(SUPERADMIN_UID).get());
  await assertFails(superDb.collection("roles").limit(10).get());

  // No client can write roles
  await assertFails(viewerDb.collection("roles").doc(VIEWER_UID).set({ role: "superadmin" }));
  await assertFails(superDb.collection("roles").doc(VIEWER_UID).set({ role: "superadmin" }));
  await assertFails(superDb.collection("roles").doc(SUPERADMIN_UID).delete());

  // Custom claim role='superadmin' grants target write
  await assertSucceeds(claimDb.collection("targets").doc("claim_t1").set(validAdminTarget("claim_t1", "claim_owner")));
});

test("Legacy operator, presence, audit, and system_config collections are completely denied", async () => {
  await seedRole(SUPERADMIN_UID, "superadmin");
  const adminDb = testEnv.authenticatedContext(SUPERADMIN_UID).firestore();

  for (const col of [
    "presence",
    "presenceLog",
    "operator_presence",
    "operator_audit_log",
    "operator_tracks",
    "system_config",
  ]) {
    await assertFails(adminDb.collection(col).doc("doc_1").set({ test: true }));
    await assertFails(adminDb.collection(col).doc("doc_1").get());
  }
});

test("Chat & moderation: public read/post; ONLY superadmin moderates and uses 'superadmin' role", async () => {
  await seedRole(SUPERADMIN_UID, "superadmin");
  await seedRole(LEGACY_OP_UID, "operator");

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const legacyOpDb = testEnv.authenticatedContext(LEGACY_OP_UID).firestore();
  const adminDb = testEnv.authenticatedContext(SUPERADMIN_UID).firestore();

  const kyivPublic = unauthDb.collection("chat_rooms").doc("kyiv").collection("messages");
  await assertSucceeds(kyivPublic.doc("m1").set(validChatPayload(LOCAL_SENDER_ID, "kyiv", { senderRole: "USER" })));
  await assertSucceeds(kyivPublic.orderBy("createdAt", "desc").limit(100).get());

  // Viewer cannot spoof superadmin role or 'узшник'
  await assertFails(kyivPublic.doc("spoof1").set(validChatPayload(LOCAL_SENDER_ID, "kyiv", { senderName: "узшник" })));
  await assertFails(
    legacyOpDb.collection("chat_rooms").doc("kyiv").collection("messages").doc("spoof2").set(
      validChatPayload(SECOND_SENDER_ID, "kyiv", { senderRole: "OPERATOR" })
    )
  );

  // Legacy operator cannot moderate
  await assertFails(
    legacyOpDb.collection("chat_rooms").doc("kyiv").collection("messages").doc("m1").update({
      isDeleted: true,
      deletedBy: "Оператор",
      text: "[Видалено]",
    })
  );

  // Superadmin CAN soft-delete and mute; muted sender is blocked server-side
  await assertSucceeds(
    adminDb.collection("chat_rooms").doc("kyiv").collection("messages").doc("m1").update({
      isDeleted: true,
      deletedBy: "узшник",
      text: "[Повідомлення видалено адміністратором]",
    })
  );
  await assertSucceeds(
    adminDb.collection("chat_moderation").doc(LOCAL_SENDER_ID).set({
      senderId: LOCAL_SENDER_ID,
      senderName: "Спостерігач Київ",
      banned: false,
      mutedUntilMillis: Date.now() + 600_000,
      reason: "Спам",
      moderatorUid: SUPERADMIN_UID,
      moderatorName: "узшник",
      updatedAtMillis: Date.now() - 1000,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(kyivPublic.doc("blocked").set(validChatPayload(LOCAL_SENDER_ID, "kyiv")));
});

test("Map reports & user settings: strictly scoped to owner or superadmin", async () => {
  await seedRole(SUPERADMIN_UID, "superadmin");
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(SUPERADMIN_UID).firestore();

  // User config isolated per user
  await assertSucceeds(
    viewerDb.collection("users").doc(VIEWER_UID).set({
      userId: VIEWER_UID,
      radarTitle: "ABK_MONITOR",
      refreshIntervalSeconds: 60,
      targetRetentionMinutes: 60,
      vibrateOnWatchlistThreat: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(adminDb.collection("users").doc(VIEWER_UID).get());

  // Map report created by viewer, triaged strictly by superadmin
  await assertSucceeds(
    viewerDb.collection("map_reports").doc("rep_1").set({
      locationLabel: "Київ",
      comment: "Неточна позиція",
      reportedByUid: VIEWER_UID,
      reportedByName: "Alice",
      status: "PENDING",
      createdAtMillis: Date.now() - 1000,
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(
    viewerDb.collection("map_reports").doc("rep_1").update({
      status: "RESOLVED",
      resolvedByUid: VIEWER_UID,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    adminDb.collection("map_reports").doc("rep_1").update({
      status: "RESOLVED",
      resolvedByUid: SUPERADMIN_UID,
      updatedAt: pastTimestamp(),
    })
  );
});
