const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const RECEP_UID = "recep_uid_002";
const MECH_UID = "mech_uid_003";
const OUTSIDER_UID = "outsider_uid_999";
const WORKSHOP_ID = "PRA-4821";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

function validWorkshopPayload(ownerId = ADMIN_UID, members = [ADMIN_UID]) {
  const ts = pastDate(5000);
  return {
    ownerId,
    workshopName: "PushpaRaj Automobiles",
    joinCode: WORKSHOP_ID,
    memberUids: members,
    settings: {
      workshopName: "PushpaRaj Automobiles",
      gstEnabled: true,
      defaultGstPercent: 18,
    },
    staff: [{ id: "STF-ADM-1", name: "Admin", role: "ADMIN", pin: "1234", active: true }],
    suppliers: [],
    createdAt: ts,
    updatedAt: ts,
  };
}

async function seedWorkshop(members = [ADMIN_UID, RECEP_UID, MECH_UID]) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .set(validWorkshopPayload(ADMIN_UID, members));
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

test("Unauthenticated users cannot read or write any collection", async () => {
  await seedWorkshop([ADMIN_UID]);
  const unauth = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauth.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauth.collection("workshops").doc(WORKSHOP_ID).get());
  await assertFails(unauth.collection("workshops").get());
  await assertFails(
    unauth.collection("workshops").doc(WORKSHOP_ID).collection("jobs").get()
  );
  await assertFails(
    unauth.collection("workshops").doc("PRA-NEW1").set(validWorkshopPayload())
  );
});

test("Private user profiles enforce owner-only access, shadow-field denial, and immutable createdAt", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      displayName: "Admin User",
      email: "admin@example.com",
      activeWorkshopId: WORKSHOP_ID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).update({
      displayName: "Rajesh Admin",
      updatedAt: pastDate(1000),
    })
  );

  // Outsider PII read/write rejected
  await assertFails(outsiderDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(
    outsiderDb.collection("users").doc(ADMIN_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Shadow field rejected
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      isVerified: true,
      updatedAt: pastDate(500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      displayName: "Future",
      updatedAt: futureDate(),
    })
  );
});

test("Workshop creation, secure member join action, and scoped list queries", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const recepDb = testEnv.authenticatedContext(RECEP_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();

  // Admin creates workshop
  await assertSucceeds(
    adminDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .set(validWorkshopPayload(ADMIN_UID, [ADMIN_UID]))
  );

  // Scoped list query succeeds for member, unfiltered list fails
  await assertSucceeds(
    adminDb
      .collection("workshops")
      .where("memberUids", "array-contains", ADMIN_UID)
      .get()
  );
  await assertFails(adminDb.collection("workshops").get());
  await assertFails(outsiderDb.collection("workshops").doc(WORKSHOP_ID).get());

  // Receptionist joins using exact workshopId adding ONLY own UID
  await assertSucceeds(
    recepDb.collection("workshops").doc(WORKSHOP_ID).update({
      memberUids: [ADMIN_UID, RECEP_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Outsider cannot sneak a workshopName change during join
  await assertFails(
    outsiderDb.collection("workshops").doc(WORKSHOP_ID).update({
      memberUids: [ADMIN_UID, RECEP_UID, OUTSIDER_UID],
      workshopName: "Hacked Garage",
      updatedAt: pastDate(500),
    })
  );

  // Outsider cannot add someone else's UID instead of their own
  await assertFails(
    outsiderDb.collection("workshops").doc(WORKSHOP_ID).update({
      memberUids: [ADMIN_UID, RECEP_UID, MECH_UID],
      updatedAt: pastDate(500),
    })
  );
});

test("Email spoofing without email_verified does not grant Admin privileges", async () => {
  await seedWorkshop([ADMIN_UID]);
  const spoofedAdminDb = testEnv
    .authenticatedContext(OUTSIDER_UID, {
      email: "chowdaryhitesh8@gmail.com",
      email_verified: false,
    })
    .firestore();

  await assertFails(
    spoofedAdminDb.collection("workshops").doc(WORKSHOP_ID).get()
  );
});

test("Workshop members can create, query, and update jobs, parts, and invoices; outsiders blocked", async () => {
  const members = [ADMIN_UID, RECEP_UID, MECH_UID];
  await seedWorkshop(members);

  const recepDb = testEnv.authenticatedContext(RECEP_UID).firestore();
  const mechDb = testEnv.authenticatedContext(MECH_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const created = pastDate(8000);

  // Receptionist creates customer & job
  await assertSucceeds(
    recepDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("customers")
      .doc("CUS-1001")
      .set({
        ownerId: RECEP_UID,
        memberUids: members,
        name: "Kiran Reddy",
        phone: "9876543210",
        createdAtMillis: Date.now() - 8000,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    recepDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("jobs")
      .doc("JOB-1001")
      .set({
        ownerId: RECEP_UID,
        memberUids: members,
        customerId: "CUS-1001",
        vehicleId: "VEH-1001",
        createdAtMillis: Date.now() - 8000,
        status: "ASSIGNED",
        complaintNotes: "Brake squeak",
        inspectionNotes: "",
        requireBeforeAfterPhotos: true,
        mechanicSubmittedCompletion: false,
        adminApprovedCompletion: false,
        photos: [],
        estimates: [],
        timeline: [],
        createdAt: created,
        updatedAt: created,
      })
  );

  // Mechanic queries jobs with memberUids filter (matches Kotlin repository)
  await assertSucceeds(
    mechDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("jobs")
      .where("memberUids", "array-contains", MECH_UID)
      .get()
  );

  // Unfiltered list query fails
  await assertFails(
    mechDb.collection("workshops").doc(WORKSHOP_ID).collection("jobs").get()
  );

  // Outsider blocked from reading or creating jobs
  await assertFails(
    outsiderDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("jobs")
      .doc("JOB-1001")
      .get()
  );

  // Mechanic requests a custom spare part
  await assertSucceeds(
    mechDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("part_requests")
      .doc("PRQ-1001")
      .set({
        ownerId: MECH_UID,
        memberUids: members,
        jobId: "JOB-1001",
        partId: "CUSTOM-1",
        partName: "Front Brake Pad",
        partCode: "BP-01",
        quantityRequested: 2,
        quantityIssued: 0,
        quantityUsed: 0,
        quantityReturned: 0,
        unitSellingPrice: 1200,
        unitPurchasePrice: 800,
        status: "REQUESTED",
        requestedByName: "Mechanic",
        requestedAt: Date.now() - 5000,
        notes: "Urgent",
        customPart: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Admin approves & issues the part request
  await assertSucceeds(
    adminDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("part_requests")
      .doc("PRQ-1001")
      .update({
        status: "ISSUED",
        quantityIssued: 2,
        approvedByName: "Admin",
        issuedAt: Date.now() - 1000,
        updatedAt: pastDate(1000),
      })
  );

  // Terminal state lock: cancelling a job prevents non-admin from editing status again
  await assertSucceeds(
    adminDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("jobs")
      .doc("JOB-1001")
      .update({
        status: "CANCELLED",
        cancellationReason: "Customer declined",
        cancelledByName: "Admin",
        cancelledAt: Date.now() - 1000,
        updatedAt: pastDate(1000),
      })
  );

  await assertFails(
    mechDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("jobs")
      .doc("JOB-1001")
      .update({
        status: "REPAIR_IN_PROGRESS",
        updatedAt: pastDate(500),
      })
  );
});
