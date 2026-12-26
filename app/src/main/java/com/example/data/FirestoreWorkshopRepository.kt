package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

data class UserProfileDoc(
    val userId: String,
    val displayName: String,
    val email: String?,
    val activeWorkshopId: String?
)

data class WorkshopSummary(
    val workshopId: String,
    val workshopName: String,
    val joinCode: String,
    val memberCount: Int,
    val ownerId: String
)

data class KnownDocIds(
    val customers: Set<String> = emptySet(),
    val vehicles: Set<String> = emptySet(),
    val jobs: Set<String> = emptySet(),
    val inventory: Set<String> = emptySet(),
    val partRequests: Set<String> = emptySet(),
    val stockMovements: Set<String> = emptySet(),
    val invoices: Set<String> = emptySet(),
    val notifications: Set<String> = emptySet()
)

data class CloudWorkshopSnapshot(
    val workshopId: String,
    val joinCode: String,
    val ownerId: String,
    val memberUids: List<String>,
    val state: WorkshopState,
    val knownDocIds: KnownDocIds,
    val isFromCache: Boolean,
    val workshopExists: Boolean
)

class FirestoreWorkshopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth
    )

    companion object {
        private const val JOIN_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private const val JOIN_CODE_SUFFIX_LENGTH = 8
        private const val MAX_STAFF_COUNT = 25
        private const val MAX_SUPPLIERS_COUNT = 100
        private val secureRandom = SecureRandom()
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    private fun workshopDoc(workshopId: String): DocumentReference =
        db.collection("workshops").document(workshopId)

    // --- User Profile ---

    suspend fun ensureUserProfile(user: FirebaseUser): Result<UserProfileDoc> {
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            val cleanName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Workshop Staff").take(80)
            val cleanEmail = user.email?.take(160)

            if (!snap.exists()) {
                val createPayload = buildMap<String, Any> {
                    put("userId", user.uid)
                    put("displayName", cleanName)
                    if (!cleanEmail.isNullOrBlank()) put("email", cleanEmail)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
                Result.success(UserProfileDoc(user.uid, cleanName, cleanEmail, null))
            } else {
                val activeWorkshop = (snap.get("activeWorkshopId") as? String)?.takeIf { it.isNotBlank() }
                val updatePayload = buildMap<String, Any> {
                    put("displayName", cleanName)
                    if (!cleanEmail.isNullOrBlank()) put("email", cleanEmail)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updatePayload).await()
                Result.success(UserProfileDoc(user.uid, cleanName, cleanEmail, activeWorkshop))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfileDoc?> {
        return db.collection("users").document(uid).snapshots().map { snap ->
            if (!snap.exists()) return@map null
            UserProfileDoc(
                userId = snap.getString("userId") ?: uid,
                displayName = snap.getString("displayName") ?: "Workshop Staff",
                email = snap.getString("email"),
                activeWorkshopId = snap.getString("activeWorkshopId")?.takeIf { it.isNotBlank() }
            )
        }
    }

    suspend fun setActiveWorkshop(uid: String, workshopId: String?): Result<Unit> {
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "activeWorkshopId" to workshopId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Workshop Discovery, Creation & Joining ---

    fun observeMyWorkshops(uid: String): Flow<List<WorkshopSummary>> {
        return db.collection("workshops")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.map { doc ->
                    val members = (doc.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    WorkshopSummary(
                        workshopId = doc.id,
                        workshopName = doc.getString("workshopName") ?: "PushpaRaj Automobiles",
                        joinCode = doc.getString("joinCode") ?: doc.id,
                        memberCount = members.size,
                        ownerId = doc.getString("ownerId") ?: ""
                    )
                }.sortedBy { it.workshopName }
            }
    }

    suspend fun createWorkshop(workshopName: String): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = workshopName.trim().ifBlank { "PushpaRaj Automobiles" }.take(100)
        val seed = WorkshopSeedData.createInitialState()
        val settings = seed.settings.copy(workshopName = cleanName)

        val codeSuffix = (1..JOIN_CODE_SUFFIX_LENGTH)
            .map { JOIN_CODE_CHARS[secureRandom.nextInt(JOIN_CODE_CHARS.length)] }
            .joinToString("")
        val workshopId = "PRA-$codeSuffix"
        val path = "workshops/$workshopId"

        return try {
            val payload = mapOf(
                "ownerId" to uid,
                "workshopName" to cleanName,
                "joinCode" to workshopId,
                "memberUids" to listOf(uid),
                "memberRoles" to mapOf(uid to "ADMIN"),
                "settings" to FirestoreWorkshopMappers.settingsToMap(
                    settings = settings,
                    nextJobSeq = seed.nextJobSequence,
                    nextInvoiceSeq = seed.nextInvoiceSequence
                ),
                "staff" to seed.staff.take(MAX_STAFF_COUNT).map(FirestoreWorkshopMappers::staffToMap),
                "suppliers" to emptyList<Map<String, Any>>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            workshopDoc(workshopId).set(payload).await()
            setActiveWorkshop(uid, workshopId)
            Result.success(workshopId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinWorkshop(rawCode: String): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val normalized = rawCode.trim().uppercase()
        if (!normalized.matches(Regex("^[A-Z0-9_\\-]{4,32}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid Workshop Sync Code (e.g. PRA-4821)."))
        }
        val path = "workshops/$normalized"
        return try {
            // Assign least-privilege MEMBER role on join; workshop owner/ADMIN can promote in memberRoles.
            workshopDoc(normalized).update(
                "memberUids", FieldValue.arrayUnion(uid),
                FieldPath.of("memberRoles", uid), "MEMBER",
                "updatedAt", FieldValue.serverTimestamp()
            ).await()
            setActiveWorkshop(uid, normalized)
            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(
                IllegalStateException(
                    "Could not join workshop '$normalized'. Verify the Sync Code with your Admin and try again.",
                    e
                )
            )
        }
    }

    // --- Real-Time Multi-Device Workshop Observation ---

    private data class RootMeta(
        val exists: Boolean,
        val joinCode: String,
        val ownerId: String,
        val memberUids: List<String>,
        val settings: WorkshopSettings,
        val staff: List<StaffAccount>,
        val suppliers: List<Supplier>,
        val nextJobSeq: Int,
        val nextInvoiceSeq: Int,
        val isFromCache: Boolean
    )

    private data class CoreCollections(
        val customers: List<Customer>,
        val vehicles: List<Vehicle>,
        val jobs: List<Job>,
        val inventory: List<InventoryPart>
    )

    private data class WorkflowCollections(
        val partRequests: List<PartRequest>,
        val stockMovements: List<StockMovement>,
        val invoices: List<Invoice>,
        val notifications: List<WorkshopNotification>
    )

    fun observeWorkshopState(workshopId: String, uid: String): Flow<CloudWorkshopSnapshot> {
        val rootRef = workshopDoc(workshopId)
        val defaultSeed = WorkshopSeedData.createInitialState()

        val rootFlow = rootRef.snapshots().map { doc ->
            if (!doc.exists()) {
                RootMeta(
                    exists = false,
                    joinCode = workshopId,
                    ownerId = "",
                    memberUids = listOf(uid),
                    settings = defaultSeed.settings,
                    staff = defaultSeed.staff,
                    suppliers = emptyList(),
                    nextJobSeq = defaultSeed.nextJobSequence,
                    nextInvoiceSeq = defaultSeed.nextInvoiceSequence,
                    isFromCache = doc.metadata.isFromCache
                )
            } else {
                val (settings, nextJobSeq, nextInvSeq) =
                    FirestoreWorkshopMappers.mapToSettings(doc.get("settings") as? Map<*, *>)
                val staffRaw = (doc.get("staff") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                val staff = staffRaw.map(FirestoreWorkshopMappers::mapToStaff).ifEmpty { defaultSeed.staff }
                val suppliersRaw = (doc.get("suppliers") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                val suppliers = suppliersRaw.map(FirestoreWorkshopMappers::mapToSupplier)
                val memberUids = (doc.get("memberUids") as? List<*>)?.mapNotNull { it as? String }
                    ?.ifEmpty { listOf(uid) } ?: listOf(uid)

                RootMeta(
                    exists = true,
                    joinCode = doc.getString("joinCode") ?: workshopId,
                    ownerId = doc.getString("ownerId") ?: uid,
                    memberUids = memberUids,
                    settings = settings,
                    staff = staff,
                    suppliers = suppliers,
                    nextJobSeq = nextJobSeq,
                    nextInvoiceSeq = nextInvSeq,
                    isFromCache = doc.metadata.isFromCache
                )
            }
        }

        val customersFlow = rootRef.collection("customers")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull(FirestoreWorkshopMappers::docToCustomer)
                    .sortedByDescending { it.createdAt }
            }

        val vehiclesFlow = rootRef.collection("vehicles")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull(FirestoreWorkshopMappers::docToVehicle)
                    .sortedBy { it.registrationNumber }
            }

        val jobsFlow = rootRef.collection("jobs")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull(FirestoreWorkshopMappers::docToJob)
                    .sortedByDescending { it.createdAt }
            }

        val inventoryFlow = rootRef.collection("inventory")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull(FirestoreWorkshopMappers::docToInventoryPart)
                    .sortedBy { it.name.lowercase() }
            }

        val partRequestsFlow = rootRef.collection("part_requests")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull(FirestoreWorkshopMappers::docToPartRequest)
                    .sortedByDescending { it.requestedAt }
            }

        val stockMovementsFlow = rootRef.collection("stock_movements")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull(FirestoreWorkshopMappers::docToStockMovement)
                    .sortedByDescending { it.timestamp }
            }

        val invoicesFlow = rootRef.collection("invoices")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull(FirestoreWorkshopMappers::docToInvoice)
                    .sortedByDescending { it.createdAt }
            }

        val notificationsFlow = rootRef.collection("notifications")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull(FirestoreWorkshopMappers::docToNotification)
                    .sortedByDescending { it.timestamp }
            }

        val coreFlow = combine(customersFlow, vehiclesFlow, jobsFlow, inventoryFlow) { c, v, j, inv ->
            CoreCollections(c, v, j, inv)
        }

        val workflowFlow = combine(partRequestsFlow, stockMovementsFlow, invoicesFlow, notificationsFlow) { pr, sm, inv, notif ->
            WorkflowCollections(pr, sm, inv, notif)
        }

        return combine(rootFlow, coreFlow, workflowFlow) { root, core, wf ->
            val maxJobNum = core.jobs.mapNotNull { it.id.substringAfterLast("-").toIntOrNull() }.maxOrNull() ?: 100
            val maxInvNum = wf.invoices.mapNotNull { it.id.substringAfterLast("-").toIntOrNull() }.maxOrNull() ?: 0

            val state = WorkshopState(
                settings = root.settings,
                staff = root.staff,
                customers = core.customers,
                vehicles = core.vehicles,
                jobs = core.jobs,
                suppliers = root.suppliers,
                inventory = core.inventory,
                partRequests = wf.partRequests,
                stockMovements = wf.stockMovements,
                invoices = wf.invoices,
                notifications = wf.notifications,
                nextJobSequence = maxOf(root.nextJobSeq, maxJobNum + 1),
                nextInvoiceSequence = maxOf(root.nextInvoiceSeq, maxInvNum + 1)
            )
            CloudWorkshopSnapshot(
                workshopId = workshopId,
                joinCode = root.joinCode,
                ownerId = root.ownerId,
                memberUids = root.memberUids,
                state = state,
                knownDocIds = KnownDocIds(
                    customers = core.customers.map { it.id }.toSet(),
                    vehicles = core.vehicles.map { it.id }.toSet(),
                    jobs = core.jobs.map { it.id }.toSet(),
                    inventory = core.inventory.map { it.id }.toSet(),
                    partRequests = wf.partRequests.map { it.id }.toSet(),
                    stockMovements = wf.stockMovements.map { it.id }.toSet(),
                    invoices = wf.invoices.map { it.id }.toSet(),
                    notifications = wf.notifications.map { it.id }.toSet()
                ),
                isFromCache = root.isFromCache,
                workshopExists = root.exists
            )
        }
    }

    // --- Incremental Multi-Device Write Diff ---

    private sealed class BatchOp {
        data class SetDoc(val ref: DocumentReference, val data: Map<String, Any>) : BatchOp()
        data class UpdateDoc(val ref: DocumentReference, val data: Map<String, Any>) : BatchOp()
        data class DeleteDoc(val ref: DocumentReference) : BatchOp()
    }

    private suspend fun commitOps(ops: List<BatchOp>) {
        if (ops.isEmpty()) return
        ops.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { op ->
                when (op) {
                    is BatchOp.SetDoc -> batch.set(op.ref, op.data)
                    is BatchOp.UpdateDoc -> batch.update(op.ref, op.data)
                    is BatchOp.DeleteDoc -> batch.delete(op.ref)
                }
            }
            batch.commit().await()
        }
    }

    suspend fun syncStateDiff(
        workshopId: String,
        previous: WorkshopState,
        next: WorkshopState,
        knownIds: KnownDocIds,
        memberUids: List<String>
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val effectiveMembers = (memberUids + uid).distinct()
        val rootRef = workshopDoc(workshopId)
        val ops = mutableListOf<BatchOp>()

        // 1. Workshop root (settings, staff, suppliers, sequences)
        if (previous.settings != next.settings ||
            previous.staff != next.staff ||
            previous.suppliers != next.suppliers ||
            previous.nextJobSequence != next.nextJobSequence ||
            previous.nextInvoiceSequence != next.nextInvoiceSequence
        ) {
            ops.add(
                BatchOp.UpdateDoc(
                    rootRef,
                    mapOf(
                        "workshopName" to next.settings.workshopName.trim().ifBlank { "PushpaRaj Automobiles" }.take(100),
                        "settings" to FirestoreWorkshopMappers.settingsToMap(
                            next.settings,
                            next.nextJobSequence,
                            next.nextInvoiceSequence
                        ),
                        "staff" to next.staff.take(MAX_STAFF_COUNT).map(FirestoreWorkshopMappers::staffToMap),
                        "suppliers" to next.suppliers.take(MAX_SUPPLIERS_COUNT).map(FirestoreWorkshopMappers::supplierToMap),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
        }

        // 2. Customers
        val prevCustomers = previous.customers.associateBy { it.id }
        next.customers.forEach { item ->
            if (prevCustomers[item.id] != item) {
                val ref = rootRef.collection("customers").document(item.id)
                if (item.id in knownIds.customers) {
                    ops.add(BatchOp.UpdateDoc(ref, FirestoreWorkshopMappers.customerUpdateMap(item, effectiveMembers)))
                } else {
                    ops.add(BatchOp.SetDoc(ref, FirestoreWorkshopMappers.customerCreateMap(item, uid, effectiveMembers)))
                }
            }
        }

        // 3. Vehicles
        val prevVehicles = previous.vehicles.associateBy { it.id }
        next.vehicles.forEach { item ->
            if (prevVehicles[item.id] != item) {
                val ref = rootRef.collection("vehicles").document(item.id)
                if (item.id in knownIds.vehicles) {
                    ops.add(BatchOp.UpdateDoc(ref, FirestoreWorkshopMappers.vehicleUpdateMap(item, effectiveMembers)))
                } else {
                    ops.add(BatchOp.SetDoc(ref, FirestoreWorkshopMappers.vehicleCreateMap(item, uid, effectiveMembers)))
                }
            }
        }

        // 4. Jobs
        val prevJobs = previous.jobs.associateBy { it.id }
        next.jobs.forEach { item ->
            if (prevJobs[item.id] != item) {
                val ref = rootRef.collection("jobs").document(item.id)
                if (item.id in knownIds.jobs) {
                    ops.add(BatchOp.UpdateDoc(ref, FirestoreWorkshopMappers.jobUpdateMap(item, effectiveMembers)))
                } else {
                    ops.add(BatchOp.SetDoc(ref, FirestoreWorkshopMappers.jobCreateMap(item, uid, effectiveMembers)))
                }
            }
        }

        // 5. Inventory
        val prevInv = previous.inventory.associateBy { it.id }
        next.inventory.forEach { item ->
            if (prevInv[item.id] != item) {
                val ref = rootRef.collection("inventory").document(item.id)
                if (item.id in knownIds.inventory) {
                    ops.add(BatchOp.UpdateDoc(ref, FirestoreWorkshopMappers.inventoryUpdateMap(item, effectiveMembers)))
                } else {
                    ops.add(BatchOp.SetDoc(ref, FirestoreWorkshopMappers.inventoryCreateMap(item, uid, effectiveMembers)))
                }
            }
        }

        // 6. Part Requests
        val prevReq = previous.partRequests.associateBy { it.id }
        next.partRequests.forEach { item ->
            if (prevReq[item.id] != item) {
                val ref = rootRef.collection("part_requests").document(item.id)
                if (item.id in knownIds.partRequests) {
                    ops.add(BatchOp.UpdateDoc(ref, FirestoreWorkshopMappers.partRequestUpdateMap(item, effectiveMembers)))
                } else {
                    ops.add(BatchOp.SetDoc(ref, FirestoreWorkshopMappers.partRequestCreateMap(item, uid, effectiveMembers)))
                }
            }
        }

        // 7. Stock Movements (append-only ledger)
        val prevMov = previous.stockMovements.associateBy { it.id }
        next.stockMovements.forEach { item ->
            if (prevMov[item.id] == null && item.id !in knownIds.stockMovements) {
                val ref = rootRef.collection("stock_movements").document(item.id)
                ops.add(BatchOp.SetDoc(ref, FirestoreWorkshopMappers.stockMovementCreateMap(item, uid, effectiveMembers)))
            }
        }

        // 8. Invoices
        val prevInvoices = previous.invoices.associateBy { it.id }
        val jobsById = next.jobs.associateBy { it.id }
        next.invoices.forEach { item ->
            if (prevInvoices[item.id] != item) {
                val ref = rootRef.collection("invoices").document(item.id)
                if (item.id in knownIds.invoices) {
                    ops.add(BatchOp.UpdateDoc(ref, FirestoreWorkshopMappers.invoiceUpdateMap(item, effectiveMembers)))
                } else {
                    val job = jobsById[item.jobId]
                    ops.add(
                        BatchOp.SetDoc(
                            ref,
                            FirestoreWorkshopMappers.invoiceCreateMap(
                                inv = item,
                                customerId = job?.customerId ?: "UNKNOWN",
                                vehicleId = job?.vehicleId ?: "UNKNOWN",
                                ownerId = uid,
                                memberUids = effectiveMembers
                            )
                        )
                    )
                }
            }
        }

        // 9. Notifications
        val prevNotifs = previous.notifications.associateBy { it.id }
        next.notifications.forEach { item ->
            if (prevNotifs[item.id] != item) {
                val ref = rootRef.collection("notifications").document(item.id)
                if (item.id in knownIds.notifications) {
                    ops.add(BatchOp.UpdateDoc(ref, FirestoreWorkshopMappers.notificationUpdateMap(item, effectiveMembers)))
                } else {
                    ops.add(BatchOp.SetDoc(ref, FirestoreWorkshopMappers.notificationCreateMap(item, uid, effectiveMembers)))
                }
            }
        }

        return try {
            commitOps(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "workshops/$workshopId")
            Result.failure(e)
        }
    }

    /**
     * When a new stakeholder joins the workshop, existing member devices automatically
     * backfill memberUids on historical subcollection documents so the new device sees
     * all past jobs, customers, inventory, part requests, and invoices.
     */
    suspend fun backfillMemberUids(workshopId: String, memberUids: List<String>): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (memberUids.size <= 1) return Result.success(Unit)
        val rootRef = workshopDoc(workshopId)
        val subcollections = listOf(
            "customers", "vehicles", "jobs", "inventory",
            "part_requests", "stock_movements", "invoices", "notifications"
        )
        return try {
            val ops = mutableListOf<BatchOp>()
            for (col in subcollections) {
                val snap = rootRef.collection(col)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                for (doc in snap.documents) {
                    val existingMembers = (doc.get("memberUids") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.toSet() ?: emptySet()
                    if (!existingMembers.containsAll(memberUids)) {
                        ops.add(
                            BatchOp.UpdateDoc(
                                doc.reference,
                                mapOf(
                                    "memberUids" to FieldValue.arrayUnion(*memberUids.toTypedArray()),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        )
                    }
                }
            }
            commitOps(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "workshops/$workshopId")
            Result.failure(e)
        }
    }

    suspend fun clearWorkshopData(workshopId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val rootRef = workshopDoc(workshopId)
        // stock_movements is intentionally excluded because firestore.rules enforces an append-only audit ledger.
        val subcollections = listOf(
            "customers", "vehicles", "jobs", "inventory",
            "part_requests", "invoices", "notifications"
        )
        return try {
            val ops = mutableListOf<BatchOp>()
            for (col in subcollections) {
                val snap = rootRef.collection(col)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                snap.documents.forEach { doc ->
                    ops.add(BatchOp.DeleteDoc(doc.reference))
                }
            }
            val fresh = WorkshopSeedData.createInitialState()
            ops.add(
                BatchOp.UpdateDoc(
                    rootRef,
                    mapOf(
                        "workshopName" to fresh.settings.workshopName,
                        "settings" to FirestoreWorkshopMappers.settingsToMap(
                            fresh.settings,
                            fresh.nextJobSequence,
                            fresh.nextInvoiceSequence
                        ),
                        "staff" to fresh.staff.take(MAX_STAFF_COUNT).map(FirestoreWorkshopMappers::staffToMap),
                        "suppliers" to emptyList<Map<String, Any>>(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            commitOps(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "workshops/$workshopId")
            Result.failure(e)
        }
    }
}
