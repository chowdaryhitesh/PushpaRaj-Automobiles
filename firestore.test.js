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
const WORKSHOP_ID = "PRA-48219ABC";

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

function validWorkshopPayload(
  ownerId = ADMIN_UID,
  members = [ADMIN_UID],
  joinCode = WORKSHOP_ID,
  memberRoles = null
) {
  const ts = pastDate(5000);
  const roles = memberRoles || { [ownerId]: "ADMIN" };
  return {
    ownerId,
    workshopName: "PushpaRaj Automobiles",
    joinCode,
    memberUids: members,
    memberRoles: roles,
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

async function seedWorkshop(
  members = [ADMIN_UID, RECEP_UID, MECH_UID],
  memberRoles = { [ADMIN_UID]: "ADMIN", [RECEP_UID]: "MEMBER", [MECH_UID]: "MEMBER" }
) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .set(validWorkshopPayload(ADMIN_UID, members, WORKSHOP_ID, memberRoles));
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

  // Short joinCode (< 8 chars) rejected on create
  await assertFails(
    adminDb
      .collection("workshops")
      .doc("PRA-1")
      .set(validWorkshopPayload(ADMIN_UID, [ADMIN_UID], "PRA-1"))
  );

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

  // Receptionist joins using exact workshopId adding ONLY own UID with least-privilege MEMBER role
  await assertSucceeds(
    recepDb.collection("workshops").doc(WORKSHOP_ID).update({
      memberUids: [ADMIN_UID, RECEP_UID],
      [`memberRoles.${RECEP_UID}`]: "MEMBER",
      updatedAt: pastDate(1000),
    })
  );

  // Non-ADMIN member cannot escalate themselves or alter settings/staff/suppliers
  await assertFails(
    recepDb.collection("workshops").doc(WORKSHOP_ID).update({
      workshopName: "Renamed By Member",
      updatedAt: pastDate(800),
    })
  );
  await assertFails(
    recepDb.collection("workshops").doc(WORKSHOP_ID).update({
      [`memberRoles.${RECEP_UID}`]: "ADMIN",
      updatedAt: pastDate(750),
    })
  );

  // Outsider cannot escalate role to ADMIN during join
  await assertFails(
    outsiderDb.collection("workshops").doc(WORKSHOP_ID).update({
      memberUids: [ADMIN_UID, RECEP_UID, OUTSIDER_UID],
      [`memberRoles.${OUTSIDER_UID}`]: "ADMIN",
      updatedAt: pastDate(600),
    })
  );

  // Outsider cannot sneak a workshopName change during join
  await assertFails(
    outsiderDb.collection("workshops").doc(WORKSHOP_ID).update({
      memberUids: [ADMIN_UID, RECEP_UID, OUTSIDER_UID],
      [`memberRoles.${OUTSIDER_UID}`]: "MEMBER",
      workshopName: "Hacked Garage",
      updatedAt: pastDate(500),
    })
  );

  // Outsider cannot add someone else's UID instead of their own
  await assertFails(
    outsiderDb.collection("workshops").doc(WORKSHOP_ID).update({
      memberUids: [ADMIN_UID, RECEP_UID, MECH_UID],
      [`memberRoles.${MECH_UID}`]: "MEMBER",
      updatedAt: pastDate(500),
    })
  );
});

test("Global admin requires custom claim { admin: true } or /admins/{uid}; email and claim spoofing denied", async () => {
  await seedWorkshop([ADMIN_UID], { [ADMIN_UID]: "ADMIN" });

  // Verified email alone must NEVER grant global admin privileges
  const spoofedEmailDb = testEnv
    .authenticatedContext(OUTSIDER_UID, {
      email: "spoofed@example.com",
      email_verified: true,
    })
    .firestore();
  await assertFails(
    spoofedEmailDb.collection("workshops").doc(WORKSHOP_ID).get()
  );

  // String/false admin claim spoofing must be denied
  const spoofedStringClaimDb = testEnv
    .authenticatedContext(OUTSIDER_UID, { admin: "true" })
    .firestore();
  await assertFails(
    spoofedStringClaimDb.collection("workshops").doc(WORKSHOP_ID).get()
  );

  const falseClaimDb = testEnv
    .authenticatedContext(OUTSIDER_UID, { admin: false })
    .firestore();
  await assertFails(
    falseClaimDb.collection("workshops").doc(WORKSHOP_ID).get()
  );

  // Genuine custom claim { admin: true } grants global admin access
  const globalAdminDb = testEnv
    .authenticatedContext("global_admin_uid", { admin: true })
    .firestore();
  await assertSucceeds(
    globalAdminDb.collection("workshops").doc(WORKSHOP_ID).get()
  );
  // Clients cannot self-create /admins/{uid} documents
  await assertFails(
    testEnv
      .authenticatedContext(OUTSIDER_UID)
      .firestore()
      .collection("admins")
      .doc(OUTSIDER_UID)
      .set({ enabled: true })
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

  // Non-ADMIN member cannot delete part requests or jobs
  await assertFails(
    mechDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("part_requests")
      .doc("PRQ-1001")
      .delete()
  );
  await assertFails(
    adminDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("jobs")
      .doc("JOB-1001")
      .delete()
  );

  // Global admin can delete CANCELLED job; workshop ADMIN can delete part_request
  const globalAdminDb = testEnv
    .authenticatedContext("global_admin_uid", { admin: true })
    .firestore();
  await assertSucceeds(
    adminDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("part_requests")
      .doc("PRQ-1001")
      .delete()
  );
  await assertSucceeds(
    globalAdminDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("jobs")
      .doc("JOB-1001")
      .delete()
  );
});

test("Stock movements are append-only and invoice deletes respect ADMIN and PAID guards", async () => {
  const members = [ADMIN_UID, MECH_UID];
  await seedWorkshop(members, { [ADMIN_UID]: "ADMIN", [MECH_UID]: "MEMBER" });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const mechDb = testEnv.authenticatedContext(MECH_UID).firestore();
  const globalAdminDb = testEnv
    .authenticatedContext("global_admin_uid", { admin: true })
    .firestore();
  const created = pastDate(5000);

  // Create stock movement
  const movRef = adminDb
    .collection("workshops")
    .doc(WORKSHOP_ID)
    .collection("stock_movements")
    .doc("SM-1001");
  await assertSucceeds(
    movRef.set({
      ownerId: ADMIN_UID,
      memberUids: members,
      partId: "PRT-1",
      partName: "Engine Oil",
      type: "PURCHASE",
      quantityDelta: 5,
      note: "Opening stock",
      timestamp: Date.now() - 5000,
      actorName: "Admin",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Even workshop ADMIN and global admin cannot update or delete stock_movements
  await assertFails(
    adminDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("stock_movements")
      .doc("SM-1001")
      .update({ quantityDelta: 99, updatedAt: pastDate(1000) })
  );
  await assertFails(
    globalAdminDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("stock_movements")
      .doc("SM-1001")
      .delete()
  );

  // Create UNPAID and PAID invoices
  const baseInvoice = (status, payments) => ({
    ownerId: ADMIN_UID,
    memberUids: members,
    jobId: "JOB-1002",
    customerId: "CUS-1",
    vehicleId: "VEH-1",
    createdAtMillis: Date.now() - 4000,
    labourItems: [],
    partItems: [],
    additionalCharges: 0,
    additionalChargesTaxable: true,
    discount: 0,
    gstEnabled: false,
    gstType: "CGST_SGST",
    gstPercent: 0,
    taxableAmount: 1000,
    cgstAmount: 0,
    sgstAmount: 0,
    igstAmount: 0,
    grandTotal: 1000,
    payments,
    paymentStatus: status,
    createdAt: created,
    updatedAt: created,
  });

  const unpaidRef = adminDb
    .collection("workshops")
    .doc(WORKSHOP_ID)
    .collection("invoices")
    .doc("INV-UNPAID");
  const paidRef = adminDb
    .collection("workshops")
    .doc(WORKSHOP_ID)
    .collection("invoices")
    .doc("INV-PAID");

  await assertSucceeds(unpaidRef.set(baseInvoice("UNPAID", [])));
  await assertSucceeds(
    paidRef.set(baseInvoice("PAID", [{ id: "PAY-1", amount: 1000, method: "CASH", dateMillis: Date.now() - 3000, recordedByName: "Admin", referenceNote: "", advance: false }]))
  );

  // MEMBER cannot delete unpaid invoice
  await assertFails(
    mechDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("invoices")
      .doc("INV-UNPAID")
      .delete()
  );
  // Workshop ADMIN can delete UNPAID invoice, but cannot delete PAID invoice
  await assertSucceeds(unpaidRef.delete());
  await assertFails(paidRef.delete());
  // Global admin can override deletion of PAID invoice
  await assertSucceeds(
    globalAdminDb
      .collection("workshops")
      .doc(WORKSHOP_ID)
      .collection("invoices")
      .doc("INV-PAID")
      .delete()
  );
});
