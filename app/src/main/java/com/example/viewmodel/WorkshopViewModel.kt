package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed class ActionResult {
    data class Success(val message: String) : ActionResult()
    data class Blocked(val reason: String) : ActionResult()
}

sealed interface CloudSyncStatus {
    data object Loading : CloudSyncStatus
    data class Live(val isFromCache: Boolean) : CloudSyncStatus
    data class Error(val message: String) : CloudSyncStatus
}

data class WorkshopSyncMeta(
    val workshopId: String,
    val joinCode: String,
    val memberCount: Int = 1,
    val status: CloudSyncStatus = CloudSyncStatus.Loading
)

class WorkshopViewModel(
    private val repository: FirestoreWorkshopRepository,
    val currentUserId: String,
    val workshopId: String
) : ViewModel() {

    private val _state = MutableStateFlow(WorkshopSeedData.createInitialState())
    val state: StateFlow<WorkshopState> = _state.asStateFlow()

    private val _currentUser = MutableStateFlow<StaffAccount?>(null)
    val currentUser: StateFlow<StaffAccount?> = _currentUser.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    private val _syncMeta = MutableStateFlow(
        WorkshopSyncMeta(
            workshopId = workshopId,
            joinCode = workshopId,
            memberCount = 1,
            status = CloudSyncStatus.Loading
        )
    )
    val syncMeta: StateFlow<WorkshopSyncMeta> = _syncMeta.asStateFlow()

    private val _feedback = MutableSharedFlow<ActionResult>(extraBufferCapacity = 8)
    val feedback: SharedFlow<ActionResult> = _feedback.asSharedFlow()

    private val knownIdsLock = Any()
    private val knownCustomers: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val knownVehicles: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val knownJobs: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val knownInventory: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val knownPartRequests: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val knownStockMovements: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val knownInvoices: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val knownNotifications: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile
    private var memberUids: List<String> = listOf(currentUserId)
    @Volatile
    private var lastBackfilledMemberSet: Set<String> = emptySet()
    private val writeMutex = Mutex()

    private fun shortId(prefix: String): String =
        "$prefix-${UUID.randomUUID().toString().replace("-", "").take(12)}"

    private fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    private fun snapshotKnownDocIds(): KnownDocIds = synchronized(knownIdsLock) {
        KnownDocIds(
            customers = knownCustomers.toSet(),
            vehicles = knownVehicles.toSet(),
            jobs = knownJobs.toSet(),
            inventory = knownInventory.toSet(),
            partRequests = knownPartRequests.toSet(),
            stockMovements = knownStockMovements.toSet(),
            invoices = knownInvoices.toSet(),
            notifications = knownNotifications.toSet()
        )
    }

    private fun replaceKnownDocIds(ids: KnownDocIds) {
        synchronized(knownIdsLock) {
            knownCustomers.clear(); knownCustomers.addAll(ids.customers)
            knownVehicles.clear(); knownVehicles.addAll(ids.vehicles)
            knownJobs.clear(); knownJobs.addAll(ids.jobs)
            knownInventory.clear(); knownInventory.addAll(ids.inventory)
            knownPartRequests.clear(); knownPartRequests.addAll(ids.partRequests)
            knownStockMovements.clear(); knownStockMovements.addAll(ids.stockMovements)
            knownInvoices.clear(); knownInvoices.addAll(ids.invoices)
            knownNotifications.clear(); knownNotifications.addAll(ids.notifications)
        }
    }

    private fun addKnownDocIds(state: WorkshopState) {
        synchronized(knownIdsLock) {
            knownCustomers.addAll(state.customers.map { it.id })
            knownVehicles.addAll(state.vehicles.map { it.id })
            knownJobs.addAll(state.jobs.map { it.id })
            knownInventory.addAll(state.inventory.map { it.id })
            knownPartRequests.addAll(state.partRequests.map { it.id })
            knownStockMovements.addAll(state.stockMovements.map { it.id })
            knownInvoices.addAll(state.invoices.map { it.id })
            knownNotifications.addAll(state.notifications.map { it.id })
        }
    }

    private fun clearKnownDocIds(preserveStockMovementIds: Set<String> = emptySet()) {
        synchronized(knownIdsLock) {
            knownCustomers.clear()
            knownVehicles.clear()
            knownJobs.clear()
            knownInventory.clear()
            knownPartRequests.clear()
            knownStockMovements.clear()
            knownStockMovements.addAll(preserveStockMovementIds)
            knownInvoices.clear()
            knownNotifications.clear()
        }
    }

    init {
        viewModelScope.launch {
            repository.observeWorkshopState(workshopId, currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError != null) {
                        handleFirestoreError(firestoreError, OperationType.LIST, "workshops/$workshopId")
                        _syncMeta.value = _syncMeta.value.copy(
                            status = CloudSyncStatus.Error(
                                firestoreError.message ?: "Unable to sync workshop data from cloud."
                            )
                        )
                        _isLoaded.value = true
                    } else if (error is CancellationException) {
                        throw error
                    } else {
                        handleFirestoreError(error, OperationType.LIST, "workshops/$workshopId")
                        _syncMeta.value = _syncMeta.value.copy(
                            status = CloudSyncStatus.Error(
                                error.message ?: "Cloud sync interrupted."
                            )
                        )
                        _isLoaded.value = true
                    }
                }
                .collect { snapshot ->
                    replaceKnownDocIds(snapshot.knownDocIds)
                    memberUids = snapshot.memberUids
                    val normalizedStaff = WorkshopSeedData.ensureRequiredStaffRoster(snapshot.state.staff)
                    val normalizedState = if (normalizedStaff != snapshot.state.staff) {
                        snapshot.state.copy(staff = normalizedStaff)
                    } else {
                        snapshot.state
                    }
                    _state.value = normalizedState
                    _syncMeta.value = WorkshopSyncMeta(
                        workshopId = snapshot.workshopId,
                        joinCode = snapshot.joinCode,
                        memberCount = snapshot.memberUids.size,
                        status = CloudSyncStatus.Live(isFromCache = snapshot.isFromCache)
                    )
                    _isLoaded.value = true

                    // Sync upgraded 5-staff roster (1 Admin, 1 Receptionist, 3 Mechanics) once for existing workshops
                    if (snapshot.workshopExists && normalizedStaff != snapshot.state.staff) {
                        launch {
                            writeMutex.withLock {
                                repository.syncStateDiff(
                                    workshopId = workshopId,
                                    previous = snapshot.state,
                                    next = normalizedState,
                                    knownIds = snapshotKnownDocIds(),
                                    memberUids = memberUids
                                )
                            }
                        }
                    }

                    // Keep currently logged-in staff account details in sync if edited remotely
                    val loggedIn = _currentUser.value
                    if (loggedIn != null) {
                        val updatedStaff = normalizedState.staff.find { it.id == loggedIn.id }
                        if (updatedStaff != null && updatedStaff != loggedIn) {
                            _currentUser.value = updatedStaff
                        }
                    }

                    // If new devices joined this workshop, ensure all historical docs include their UID
                    val currentSet = snapshot.memberUids.toSet()
                    if (snapshot.workshopExists && currentSet.size > 1 && currentSet != lastBackfilledMemberSet) {
                        lastBackfilledMemberSet = currentSet
                        launch {
                            repository.backfillMemberUids(workshopId, snapshot.memberUids)
                        }
                    }
                }
        }
    }

    private fun updateState(transform: (WorkshopState) -> WorkshopState) {
        val previous = _state.value
        val updated = transform(previous)
        _state.value = updated
        viewModelScope.launch {
            writeMutex.withLock {
                val res = repository.syncStateDiff(
                    workshopId = workshopId,
                    previous = previous,
                    next = updated,
                    knownIds = snapshotKnownDocIds(),
                    memberUids = memberUids
                )
                res.onSuccess {
                    addKnownDocIds(updated)
                }.onFailure { err ->
                    emitBlocked("Cloud sync failed: ${err.message ?: "Check internet connection."}")
                }
            }
        }
    }

    private fun emitSuccess(msg: String) {
        _feedback.tryEmit(ActionResult.Success(msg))
    }

    private fun emitBlocked(reason: String): ActionResult.Blocked {
        val result = ActionResult.Blocked(reason)
        _feedback.tryEmit(result)
        return result
    }

    private fun actorName(): String = _currentUser.value?.name ?: "Staff"
    private fun actorRole(): UserRole? = _currentUser.value?.role

    // --- Authentication & Role Switching ---

    fun loginWithPin(pin: String): StaffAccount? {
        val match = _state.value.staff.firstOrNull { it.active && it.pin == pin.trim() }
        if (match != null) {
            _currentUser.value = match
        }
        return match
    }

    fun switchToStaff(staffId: String) {
        val match = _state.value.staff.firstOrNull { it.active && it.id == staffId }
        if (match != null) {
            _currentUser.value = match
            emitSuccess("Switched to ${match.name} (${match.role.shortLabel})")
        }
    }

    fun switchToRole(role: UserRole) {
        val match = _state.value.staff.firstOrNull { it.active && it.role == role }
        if (match != null) {
            _currentUser.value = match
            emitSuccess("Switched to ${match.name} (${role.shortLabel})")
        }
    }

    fun logout() {
        _currentUser.value = null
    }

    // --- Walk-in Job Creation (Customer Reuse + Vehicle Auto-save + Multi-photo) ---

    fun createWalkInJob(
        existingCustomerId: String?,
        customerName: String,
        customerPhone: String,
        existingVehicleId: String?,
        regNumber: String,
        model: String,
        brand: String,
        fuelType: String,
        color: String,
        odometer: String,
        complaintNotes: String,
        inspectionNotes: String,
        draftPhotos: List<Pair<PhotoCategory, String>>,
        assignedMechanicId: String? = null
    ): Job? {
        if (customerName.isBlank() || regNumber.isBlank() || model.isBlank()) {
            emitBlocked("Customer name, vehicle registration number, and vehicle model are required.")
            return null
        }

        val now = System.currentTimeMillis()
        val current = _state.value
        val actor = actorName()

        // Reuse or create customer
        val customer = if (existingCustomerId != null) {
            current.customers.find { it.id == existingCustomerId }?.copy(
                name = customerName.trim(),
                phone = customerPhone.trim()
            ) ?: Customer("CUST-${UUID.randomUUID().toString().replace("-", "").take(12)}", customerName.trim(), customerPhone.trim(), now)
        } else {
            val matchedByPhone = if (customerPhone.isNotBlank()) {
                current.customers.find { it.phone.filter { c -> c.isDigit() } == customerPhone.filter { c -> c.isDigit() } }
            } else null
            matchedByPhone ?: Customer("CUST-${UUID.randomUUID().toString().replace("-", "").take(12)}", customerName.trim(), customerPhone.trim(), now)
        }

        val updatedCustomers = if (current.customers.any { it.id == customer.id }) {
            current.customers.map { if (it.id == customer.id) customer else it }
        } else {
            listOf(customer) + current.customers
        }

        // Reuse or create vehicle
        val normalizedReg = regNumber.trim().uppercase()
        val existingVehicle = existingVehicleId?.let { id -> current.vehicles.find { it.id == id } }
            ?: current.vehicles.find { it.registrationNumber.replace(" ", "").equals(normalizedReg.replace(" ", ""), ignoreCase = true) }

        val vehicle = if (existingVehicle != null) {
            existingVehicle.copy(
                customerId = customer.id,
                registrationNumber = normalizedReg,
                model = model.trim(),
                brand = brand.trim().ifBlank { existingVehicle.brand },
                fuelType = fuelType.trim().ifBlank { existingVehicle.fuelType },
                color = color.trim().ifBlank { existingVehicle.color },
                odometer = odometer.trim().ifBlank { existingVehicle.odometer }
            )
        } else {
            Vehicle(
                id = "VEH-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                customerId = customer.id,
                registrationNumber = normalizedReg,
                model = model.trim(),
                brand = brand.trim(),
                fuelType = fuelType.trim(),
                color = color.trim(),
                odometer = odometer.trim()
            )
        }

        val updatedVehicles = if (current.vehicles.any { it.id == vehicle.id }) {
            current.vehicles.map { if (it.id == vehicle.id) vehicle else it }
        } else {
            listOf(vehicle) + current.vehicles
        }

        val jobId = "JOB-${currentYear()}-${current.nextJobSequence}"
        val photos = draftPhotos.mapIndexed { idx, (cat, uri) ->
            JobPhoto(
                id = "PH-${UUID.randomUUID().toString().replace("-", "").take(12)}-$idx",
                category = cat,
                uri = uri,
                uploadedBy = actor,
                uploadedAt = now + idx * 1000L,
                caption = cat.label
            )
        }

        val initialStatus = if (photos.isNotEmpty()) JobStatus.INSPECTION else JobStatus.ASSIGNED
        val mechanic = assignedMechanicId?.let { mid -> current.staff.find { it.id == mid } }

        val timeline = mutableListOf(
            JobTimelineEvent(
                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                timestamp = now,
                title = "Walk-in Job Created",
                subtitle = "${vehicle.model} (${vehicle.registrationNumber}) checked in by $actor",
                actorName = actor
            )
        )
        if (mechanic != null) {
            timeline.add(
                JobTimelineEvent(
                    id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    timestamp = now + 500L,
                    title = "Mechanic Assigned",
                    subtitle = "Assigned to ${mechanic.name}",
                    actorName = actor
                )
            )
        }

        val newJob = Job(
            id = jobId,
            customerId = customer.id,
            vehicleId = vehicle.id,
            createdAt = now,
            status = initialStatus,
            assignedMechanicId = assignedMechanicId,
            complaintNotes = complaintNotes.trim(),
            inspectionNotes = inspectionNotes.trim(),
            requireBeforeAfterPhotos = true,
            photos = photos,
            timeline = timeline
        )

        val newNotifications = mutableListOf(
            WorkshopNotification(
                id = "N-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                targetRole = UserRole.ADMIN,
                title = "New Walk-in Job Created",
                message = "$jobId • ${customer.name} (${vehicle.model} - ${vehicle.registrationNumber}).",
                jobId = jobId,
                timestamp = now
            )
        )
        if (mechanic != null) {
            newNotifications.add(
                WorkshopNotification(
                    id = "N-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    targetRole = UserRole.MECHANIC,
                    title = "New Job Assigned",
                    message = "$jobId (${vehicle.model}) assigned to ${mechanic.name}.",
                    jobId = jobId,
                    timestamp = now
                )
            )
        }

        updateState {
            it.copy(
                customers = updatedCustomers,
                vehicles = updatedVehicles,
                jobs = listOf(newJob) + it.jobs,
                notifications = newNotifications + it.notifications,
                nextJobSequence = it.nextJobSequence + 1
            )
        }

        emitSuccess("Walk-in Job $jobId created successfully.")
        return newJob
    }

    // --- Manual Mechanic Assignment (Admin only) ---

    fun assignMechanic(jobId: String, mechanicId: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) {
            return emitBlocked("Only Admin can manually assign or reassign mechanics.")
        }
        val current = _state.value
        val job = current.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) {
            return emitBlocked("Cancelled jobs cannot be modified.")
        }
        val mechanic = current.staff.find { it.id == mechanicId && it.role == UserRole.MECHANIC }
            ?: return emitBlocked("Selected mechanic not found.")

        val now = System.currentTimeMillis()
        val isReassign = job.assignedMechanicId != null && job.assignedMechanicId != mechanicId
        val actionTitle = if (isReassign) "Mechanic Reassigned" else "Mechanic Assigned"

        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            assignedMechanicId = mechanicId,
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                timestamp = now,
                                title = actionTitle,
                                subtitle = "Manually assigned to ${mechanic.name}",
                                actorName = actorName()
                            )
                        )
                    } else j
                },
                notifications = listOf(
                    WorkshopNotification(
                        id = "N-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        targetRole = UserRole.MECHANIC,
                        title = actionTitle,
                        message = "$jobId has been assigned to ${mechanic.name}.",
                        jobId = jobId,
                        timestamp = now
                    ),
                    WorkshopNotification(
                        id = "N-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        targetRole = UserRole.RECEPTIONIST,
                        title = "Job Assignment Updated",
                        message = "$jobId assigned to ${mechanic.name}.",
                        jobId = jobId,
                        timestamp = now
                    )
                ) + st.notifications
            )
        }
        emitSuccess("${mechanic.name} assigned to $jobId.")
        return ActionResult.Success("Assigned")
    }

    // --- Photos Management ---

    fun addJobPhoto(jobId: String, category: PhotoCategory, uri: String, caption: String = ""): ActionResult {
        val job = _state.value.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) return emitBlocked("Cannot add photos to a cancelled job.")

        val now = System.currentTimeMillis()
        val photo = JobPhoto(
            id = "PH-${UUID.randomUUID().toString().replace("-", "").take(12)}",
            category = category,
            uri = uri,
            uploadedBy = actorName(),
            uploadedAt = now,
            caption = caption.ifBlank { category.label }
        )

        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            photos = j.photos + photo,
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                timestamp = now,
                                title = "${category.label} Photo Uploaded",
                                subtitle = caption.ifBlank { "Added by ${actorName()}" },
                                actorName = actorName()
                            )
                        )
                    } else j
                }
            )
        }
        emitSuccess("${category.label} photo added.")
        return ActionResult.Success("Added")
    }

    fun toggleBeforeAfterRequirement(jobId: String, required: Boolean): ActionResult {
        if (actorRole() != UserRole.ADMIN) {
            return emitBlocked("Only Admin can configure mandatory before/after photos.")
        }
        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) j.copy(requireBeforeAfterPhotos = required) else j
                }
            )
        }
        emitSuccess(if (required) "Before & After repair photos set as mandatory." else "Before & After photos set as optional.")
        return ActionResult.Success("Updated")
    }

    // --- Estimate Preparation, Revision & Additional Cost Tolerance ---

    fun saveEstimate(
        jobId: String,
        labourItems: List<LabourItem>,
        partItems: List<EstimatePartItem>,
        additionalCharges: Double,
        additionalChargesTaxable: Boolean,
        gstEnabled: Boolean,
        gstType: GstType,
        gstPercent: Double,
        revisionReason: String = ""
    ): ActionResult {
        if (actorRole() != UserRole.ADMIN) {
            return emitBlocked("Only Admin can prepare or revise estimates.")
        }
        val job = _state.value.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) return emitBlocked("Cancelled jobs cannot be estimated.")
        if (labourItems.isEmpty() && partItems.isEmpty() && additionalCharges <= 0.0) {
            return emitBlocked("Add at least one labour item, spare part, or charge.")
        }

        val calc = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = labourItems,
            partItems = partItems,
            additionalCharges = additionalCharges,
            additionalChargesTaxable = additionalChargesTaxable,
            discount = 0.0,
            gstEnabled = gstEnabled,
            gstType = gstType,
            gstPercent = gstPercent
        )

        val now = System.currentTimeMillis()
        val nextVersion = (job.estimates.maxOfOrNull { it.versionNumber } ?: 0) + 1
        val revision = EstimateRevision(
            id = "EST-$jobId-V$nextVersion",
            versionNumber = nextVersion,
            labourItems = labourItems,
            partItems = partItems,
            additionalCharges = additionalCharges,
            additionalChargesTaxable = additionalChargesTaxable,
            gstEnabled = gstEnabled,
            gstType = gstType,
            gstPercent = gstPercent,
            taxableAmount = calc.taxableAmount,
            cgstAmount = calc.cgstAmount,
            sgstAmount = calc.sgstAmount,
            igstAmount = calc.igstAmount,
            totalAmount = calc.grandTotal,
            approvalStatus = ApprovalStatus.PENDING,
            createdByName = actorName(),
            createdAt = now,
            revisionReason = revisionReason.trim()
        )

        val eventTitle = if (nextVersion == 1) "Estimate Prepared (v1)" else "Revised Estimate Prepared (v$nextVersion)"
        val eventSub = buildString {
            append("Total ${WorkshopCalculations.formatInr(calc.grandTotal, true)}")
            if (revisionReason.isNotBlank()) append(" • $revisionReason")
        }

        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            status = JobStatus.WAITING_FOR_APPROVAL,
                            estimates = j.estimates + revision,
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                timestamp = now,
                                title = eventTitle,
                                subtitle = eventSub,
                                actorName = actorName()
                            )
                        )
                    } else j
                },
                notifications = listOf(
                    WorkshopNotification(
                        id = "N-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        targetRole = UserRole.RECEPTIONIST,
                        title = eventTitle,
                        message = "$jobId estimate of ${WorkshopCalculations.formatInr(calc.grandTotal)} ready to discuss with customer.",
                        jobId = jobId,
                        timestamp = now
                    )
                ) + st.notifications
            )
        }
        emitSuccess("$eventTitle saved (${WorkshopCalculations.formatInr(calc.grandTotal)}). Waiting for customer approval.")
        return ActionResult.Success("Estimate saved")
    }

    fun checkToleranceForExtraExpense(jobId: String, additionalExpenseAmount: Double): ToleranceCheckResult? {
        val job = _state.value.jobs.find { it.id == jobId } ?: return null
        val latestApproved = job.latestApprovedEstimate ?: return null
        val baseApproved = latestApproved.approvedAmount ?: latestApproved.totalAmount
        val candidateLabour = latestApproved.labourItems + LabourItem(
            id = "PREVIEW-EXTRA",
            description = "Proposed extra charge",
            quantity = 1.0,
            unitPrice = additionalExpenseAmount.coerceAtLeast(0.0),
            taxApplicable = latestApproved.gstEnabled
        )
        val calc = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = candidateLabour,
            partItems = latestApproved.partItems,
            additionalCharges = latestApproved.additionalCharges,
            additionalChargesTaxable = latestApproved.additionalChargesTaxable,
            discount = 0.0,
            gstEnabled = latestApproved.gstEnabled,
            gstType = latestApproved.gstType,
            gstPercent = latestApproved.gstPercent
        )
        return WorkshopCalculations.checkAdditionalCostTolerance(
            approvedAmount = baseApproved,
            tolerancePercent = _state.value.settings.extraCostTolerancePercent,
            proposedAmount = calc.grandTotal
        )
    }

    fun applyMinorAdditionalChargeWithinTolerance(jobId: String, description: String, amount: Double): ActionResult {
        if (actorRole() != UserRole.ADMIN) {
            return emitBlocked("Only Admin can record additional workshop charges.")
        }
        if (amount <= 0.0 || amount.isNaN()) {
            return emitBlocked("Additional charge amount must be greater than ₹0.")
        }
        val job = _state.value.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        val latestApproved = job.latestApprovedEstimate
            ?: return emitBlocked("No approved estimate found for this job.")
        val baseApproved = latestApproved.approvedAmount ?: latestApproved.totalAmount
        val updatedLabour = latestApproved.labourItems + LabourItem(
            id = shortId("L"),
            description = description.ifBlank { "Additional minor repair work" },
            quantity = 1.0,
            unitPrice = amount,
            taxApplicable = latestApproved.gstEnabled
        )
        val calc = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = updatedLabour,
            partItems = latestApproved.partItems,
            additionalCharges = latestApproved.additionalCharges,
            additionalChargesTaxable = latestApproved.additionalChargesTaxable,
            discount = 0.0,
            gstEnabled = latestApproved.gstEnabled,
            gstType = latestApproved.gstType,
            gstPercent = latestApproved.gstPercent
        )
        // Evaluate tolerance against the final post-GST grand total so tax cannot push charges past the approved cap.
        val check = WorkshopCalculations.checkAdditionalCostTolerance(
            approvedAmount = baseApproved,
            tolerancePercent = _state.value.settings.extraCostTolerancePercent,
            proposedAmount = calc.grandTotal
        )
        if (check.isExceeded) {
            return emitBlocked(
                "Blocked: Proposed post-GST total (${WorkshopCalculations.formatInr(check.proposedAmount, true)}) exceeds the ${check.tolerancePercent.toInt()}% extra-cost tolerance limit of ${WorkshopCalculations.formatInr(check.maxPermittedAmount, true)}. Create a Revised Estimate for renewed customer approval."
            )
        }
        val now = System.currentTimeMillis()
        val updatedRevision = latestApproved.copy(
            labourItems = updatedLabour,
            taxableAmount = calc.taxableAmount,
            cgstAmount = calc.cgstAmount,
            sgstAmount = calc.sgstAmount,
            igstAmount = calc.igstAmount,
            totalAmount = calc.grandTotal,
            approvedAmount = baseApproved
        )
        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            estimates = j.estimates.map { if (it.id == latestApproved.id) updatedRevision else it },
                            timeline = j.timeline + JobTimelineEvent(
                                id = shortId("TL"),
                                timestamp = now,
                                title = "Additional Charge Within Tolerance",
                                subtitle = "+${WorkshopCalculations.formatInr(amount)} ($description) • Post-GST total ${WorkshopCalculations.formatInr(calc.grandTotal, true)} within ${check.tolerancePercent.toInt()}% limit",
                                actorName = actorName()
                            )
                        )
                    } else j
                }
            )
        }
        emitSuccess("Additional charge of ${WorkshopCalculations.formatInr(amount)} recorded within permitted tolerance.")
        return ActionResult.Success("Applied")
    }

    // --- Record Customer Approval Decision (Receptionist / Admin — NEVER Mechanic) ---

    fun recordCustomerDecision(
        jobId: String,
        decision: ApprovalStatus,
        notes: String
    ): ActionResult {
        if (actorRole() == UserRole.MECHANIC) {
            return emitBlocked("Mechanics are not permitted to record customer estimate approvals.")
        }
        val job = _state.value.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) return emitBlocked("Cancelled jobs cannot be updated.")
        val latest = job.latestEstimate ?: return emitBlocked("No estimate exists for this job yet.")

        val now = System.currentTimeMillis()
        val updatedEstimate = latest.copy(
            approvalStatus = decision,
            approvedAmount = if (decision == ApprovalStatus.APPROVED) latest.totalAmount else latest.approvedAmount,
            recordedByStaffName = actorName(),
            recordedAt = now,
            customerNotes = notes.trim()
        )

        val newStatus = when (decision) {
            ApprovalStatus.APPROVED -> JobStatus.REPAIR_IN_PROGRESS
            ApprovalStatus.REJECTED -> JobStatus.WAITING_FOR_APPROVAL
            ApprovalStatus.REVISION_REQUESTED -> JobStatus.WAITING_FOR_APPROVAL
            ApprovalStatus.PENDING -> JobStatus.WAITING_FOR_APPROVAL
        }

        val notifTitle = when (decision) {
            ApprovalStatus.APPROVED -> "Customer Approved Estimate"
            ApprovalStatus.REJECTED -> "Customer Rejected Estimate"
            ApprovalStatus.REVISION_REQUESTED -> "Customer Requested Estimate Revision"
            ApprovalStatus.PENDING -> "Estimate Pending"
        }

        val newNotifs = mutableListOf(
            WorkshopNotification(
                id = "N-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                targetRole = UserRole.ADMIN,
                title = notifTitle,
                message = "$jobId (v${latest.versionNumber}) marked ${decision.label} by ${actorName()}.",
                jobId = jobId,
                timestamp = now
            )
        )
        if (decision == ApprovalStatus.APPROVED) {
            newNotifs.add(
                WorkshopNotification(
                    id = "N-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    targetRole = UserRole.MECHANIC,
                    title = "Customer Approval Received",
                    message = "$jobId approved (${WorkshopCalculations.formatInr(latest.totalAmount)}). Repair work can begin.",
                    jobId = jobId,
                    timestamp = now
                )
            )
        }

        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            status = newStatus,
                            estimates = j.estimates.map { if (it.id == latest.id) updatedEstimate else it },
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                timestamp = now,
                                title = "$notifTitle (v${latest.versionNumber})",
                                subtitle = notes.ifBlank { "Decision recorded by ${actorName()}" },
                                actorName = actorName()
                            )
                        )
                    } else j
                },
                notifications = newNotifs + st.notifications
            )
        }
        emitSuccess("Customer decision '${decision.label}' recorded for $jobId.")
        return ActionResult.Success(decision.label)
    }

    // --- Job Status Updates with Strict Workflow Guards ---

    fun updateJobStatus(jobId: String, targetStatus: JobStatus): ActionResult {
        val role = actorRole() ?: return emitBlocked("Please sign in first.")
        val job = _state.value.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) {
            return emitBlocked("This job is Cancelled. Normal workflow actions are permanently disabled.")
        }

        // Guard 1: Customer approval mandatory before repair begins
        if (targetStatus in setOf(JobStatus.REPAIR_IN_PROGRESS, JobStatus.WAITING_FOR_PARTS, JobStatus.REPAIR_COMPLETED)) {
            if (!job.hasCustomerApproval) {
                return emitBlocked("Action blocked: Customer approval on the latest estimate is mandatory before repair work can proceed.")
            }
        }

        // Guard 2: Mechanic restrictions
        if (role == UserRole.MECHANIC) {
            if (targetStatus in setOf(JobStatus.READY_FOR_DELIVERY, JobStatus.DELIVERED)) {
                return emitBlocked("Action blocked: Admin QC approval is required before a job can move to Ready for Delivery or Delivered.")
            }
            if (targetStatus == JobStatus.REPAIR_COMPLETED) {
                return submitMechanicCompletion(jobId)
            }
        }

        // Guard 3: Admin approval required before Ready for Delivery
        if (targetStatus == JobStatus.READY_FOR_DELIVERY && !job.adminApprovedCompletion) {
            if (role == UserRole.ADMIN) {
                return approveRepairCompletion(jobId)
            }
            return emitBlocked("Action blocked: Only Admin can approve repair completion and move a job to Ready for Delivery.")
        }

        // Guard 4: Receptionist cannot jump into mechanic repair or completion approval
        if (role == UserRole.RECEPTIONIST && targetStatus !in setOf(JobStatus.INSPECTION, JobStatus.DELIVERED)) {
            return emitBlocked("Receptionist can check in vehicles and mark Ready vehicles as Delivered.")
        }

        val now = System.currentTimeMillis()
        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            status = targetStatus,
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                timestamp = now,
                                title = "Status Updated to ${targetStatus.label}",
                                subtitle = "Updated by ${actorName()}",
                                actorName = actorName()
                            )
                        )
                    } else j
                }
            )
        }
        emitSuccess("$jobId moved to ${targetStatus.label}.")
        return ActionResult.Success(targetStatus.label)
    }

    fun submitMechanicCompletion(jobId: String): ActionResult {
        val job = _state.value.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) return emitBlocked("Job is cancelled.")
        if (!job.hasCustomerApproval) {
            return emitBlocked("Action blocked: Customer approval is mandatory before repair completion.")
        }
        if (job.requireBeforeAfterPhotos) {
            val hasBefore = job.photos.any { it.category == PhotoCategory.REPAIR_BEFORE }
            val hasAfter = job.photos.any { it.category == PhotoCategory.REPAIR_AFTER }
            if (!hasBefore || !hasAfter) {
                val missing = buildList {
                    if (!hasBefore) add("Repair Before")
                    if (!hasAfter) add("Repair After")
                }.joinToString(" and ")
                return emitBlocked("Completion blocked: Admin requires Before & After photos for this job. Please upload $missing photo(s) first.")
            }
        }

        val now = System.currentTimeMillis()
        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            status = JobStatus.REPAIR_COMPLETED,
                            mechanicSubmittedCompletion = true,
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                timestamp = now,
                                title = "Repair Completion Submitted",
                                subtitle = "Submitted by ${actorName()} • Awaiting Admin QC approval",
                                actorName = actorName()
                            )
                        )
                    } else j
                },
                notifications = listOf(
                    WorkshopNotification(
                        id = "N-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        targetRole = UserRole.ADMIN,
                        title = "Repair Completion Submitted",
                        message = "${actorName()} completed $jobId. Review photos and approve for delivery.",
                        jobId = jobId,
                        timestamp = now
                    )
                ) + st.notifications
            )
        }
        emitSuccess("Repair completion submitted for Admin QC approval.")
        return ActionResult.Success("Submitted")
    }

    private fun applyTransition(result: WorkflowTransitionResult): ActionResult {
        return when (result) {
            is WorkflowTransitionResult.Blocked -> emitBlocked(result.reason)
            is WorkflowTransitionResult.Success -> {
                updateState { result.newState }
                emitSuccess(result.message)
                ActionResult.Success(result.message)
            }
        }
    }

    fun approveRepairCompletion(jobId: String): ActionResult {
        return applyTransition(
            WorkshopWorkflowEngine.approveRepairCompletion(
                state = _state.value,
                jobId = jobId,
                actorRole = actorRole(),
                actorName = actorName()
            )
        )
    }

    // --- Job Cancellation (Admin Only, Keeps History, Warns on Issued Parts) ---

    fun cancelJob(jobId: String, reason: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) {
            return emitBlocked("Only Admin can cancel a job.")
        }
        if (reason.isBlank()) {
            return emitBlocked("Please enter a cancellation reason.")
        }
        val job = _state.value.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) return emitBlocked("Job is already cancelled.")

        val now = System.currentTimeMillis()
        val issuedPartsCount = _state.value.partRequests
            .filter { it.jobId == jobId && it.status == PartRequestStatus.ISSUED && it.netConsumedQuantity > 0 }
            .sumOf { it.netConsumedQuantity }

        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            status = JobStatus.CANCELLED,
                            cancellationReason = reason.trim(),
                            cancelledByName = actorName(),
                            cancelledAt = now,
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                timestamp = now,
                                title = "Job Cancelled",
                                subtitle = "Reason: ${reason.trim()}",
                                actorName = actorName()
                            )
                        )
                    } else j
                }
            )
        }
        val msg = if (issuedPartsCount > 0) {
            "$jobId cancelled and preserved in history. Reminder: $issuedPartsCount issued part(s) should be returned/reconciled in Inventory."
        } else {
            "$jobId marked as Cancelled and preserved in history."
        }
        emitSuccess(msg)
        return ActionResult.Success(msg)
    }

    // --- Inventory & Parts Workflow (Stock Deducted ONLY on Admin Issue!) ---

    fun requestPartForJob(jobId: String, partId: String, quantity: Int, notes: String): ActionResult {
        return applyTransition(
            WorkshopWorkflowEngine.requestInventoryPart(
                state = _state.value,
                jobId = jobId,
                partId = partId,
                quantity = quantity,
                notes = notes,
                actorName = actorName()
            )
        )
    }

    fun requestCustomPartForJob(
        jobId: String,
        partName: String,
        partCode: String,
        quantity: Int,
        unitSellingPrice: Double,
        unitPurchasePrice: Double,
        notes: String
    ): ActionResult {
        return applyTransition(
            WorkshopWorkflowEngine.requestCustomPart(
                state = _state.value,
                jobId = jobId,
                partName = partName,
                partCode = partCode,
                quantity = quantity,
                unitSellingPrice = unitSellingPrice,
                unitPurchasePrice = unitPurchasePrice,
                notes = notes,
                actorName = actorName()
            )
        )
    }

    fun approvePartRequest(requestId: String): ActionResult {
        return applyTransition(
            WorkshopWorkflowEngine.approvePartRequest(
                state = _state.value,
                requestId = requestId,
                actorRole = actorRole(),
                actorName = actorName()
            )
        )
    }

    fun rejectPartRequest(requestId: String): ActionResult {
        return applyTransition(
            WorkshopWorkflowEngine.rejectPartRequest(
                state = _state.value,
                requestId = requestId,
                actorRole = actorRole(),
                actorName = actorName()
            )
        )
    }

    fun issuePartRequest(requestId: String): ActionResult {
        return applyTransition(
            WorkshopWorkflowEngine.issuePartRequest(
                state = _state.value,
                requestId = requestId,
                actorRole = actorRole(),
                actorName = actorName()
            )
        )
    }

    fun restockAndIssuePartRequest(
        requestId: String,
        purchaseQty: Int,
        unitPurchasePrice: Double,
        unitSellingPrice: Double,
        addToInventory: Boolean
    ): ActionResult {
        return applyTransition(
            WorkshopWorkflowEngine.restockAndIssuePartRequest(
                state = _state.value,
                requestId = requestId,
                purchaseQty = purchaseQty,
                unitPurchasePrice = unitPurchasePrice,
                unitSellingPrice = unitSellingPrice,
                addToInventory = addToInventory,
                actorRole = actorRole(),
                actorName = actorName()
            )
        )
    }

    fun recordPartUsage(requestId: String, usedQuantity: Int): ActionResult {
        val req = _state.value.partRequests.find { it.id == requestId } ?: return emitBlocked("Request not found.")
        if (req.status != PartRequestStatus.ISSUED) return emitBlocked("Only issued parts can have usage recorded.")
        val maxUsable = req.quantityIssued - req.quantityReturned
        if (usedQuantity < 0 || usedQuantity > maxUsable) {
            return emitBlocked("Used quantity must be between 0 and $maxUsable.")
        }
        updateState { st ->
            st.copy(
                partRequests = st.partRequests.map { r ->
                    if (r.id == requestId) r.copy(quantityUsed = usedQuantity) else r
                }
            )
        }
        emitSuccess("Recorded usage of $usedQuantity × ${req.partName}.")
        return ActionResult.Success("Updated")
    }

    fun returnUnusedPart(requestId: String, returnQuantity: Int): ActionResult {
        return applyTransition(
            WorkshopWorkflowEngine.returnUnusedPart(
                state = _state.value,
                requestId = requestId,
                returnQuantity = returnQuantity,
                actorRole = actorRole(),
                actorName = actorName()
            )
        )
    }

    fun saveInventoryPart(
        existingId: String?,
        name: String,
        code: String,
        category: String,
        purchasePrice: Double,
        sellingPrice: Double,
        availableStock: Int,
        minStockLevel: Int,
        supplierId: String
    ): ActionResult {
        if (actorRole() != UserRole.ADMIN) return emitBlocked("Only Admin can manage inventory items.")
        if (name.isBlank() || code.isBlank()) return emitBlocked("Part name and code are required.")
        if (purchasePrice < 0 || sellingPrice < 0) return emitBlocked("Prices must be valid positive numbers.")

        val currentState = _state.value
        val supplier = currentState.suppliers.find { it.id == supplierId } ?: currentState.suppliers.firstOrNull()
        val id = existingId ?: shortId("PRT")
        val previousPart = existingId?.let { targetId -> currentState.inventory.find { it.id == targetId } }
        val clampedStock = availableStock.coerceAtLeast(0)
        val part = InventoryPart(
            id = id,
            name = name.trim(),
            code = code.trim().uppercase(),
            category = category.trim().ifBlank { "General" },
            purchasePrice = purchasePrice,
            sellingPrice = sellingPrice,
            availableStock = clampedStock,
            minStockLevel = minStockLevel.coerceAtLeast(0),
            supplierId = supplier?.id ?: "",
            supplierName = supplier?.name ?: "Direct"
        )

        val stockDelta = if (previousPart != null) clampedStock - previousPart.availableStock else clampedStock
        val now = System.currentTimeMillis()
        val adjustmentMovement = if (stockDelta != 0) {
            StockMovement(
                id = shortId("SM"),
                partId = part.id,
                partName = part.name,
                type = StockMovementType.ADJUSTMENT,
                quantityDelta = stockDelta,
                jobId = null,
                note = if (previousPart != null) {
                    "Stock adjusted via inventory edit (${previousPart.availableStock} -> $clampedStock)"
                } else {
                    "Initial stock added via inventory"
                },
                timestamp = now,
                actorName = actorName()
            )
        } else null

        updateState { st ->
            val exists = st.inventory.any { it.id == id }
            st.copy(
                inventory = if (exists) st.inventory.map { if (it.id == id) part else it } else listOf(part) + st.inventory,
                stockMovements = if (adjustmentMovement != null) listOf(adjustmentMovement) + st.stockMovements else st.stockMovements
            )
        }
        emitSuccess(if (existingId != null) "${part.name} updated." else "${part.name} added to inventory.")
        return ActionResult.Success("Saved")
    }

    fun recordStockEntry(partId: String, delta: Int, type: StockMovementType, note: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) return emitBlocked("Only Admin can record purchases or stock adjustments.")
        val part = _state.value.inventory.find { it.id == partId } ?: return emitBlocked("Part not found.")
        val newStock = (part.availableStock + delta).coerceAtLeast(0)
        val actualDelta = newStock - part.availableStock
        val now = System.currentTimeMillis()
        val movement = StockMovement(
            id = shortId("SM"),
            partId = part.id,
            partName = part.name,
            type = type,
            quantityDelta = actualDelta,
            jobId = null,
            note = note.trim().ifBlank { type.label },
            timestamp = now,
            actorName = actorName()
        )
        updateState { st ->
            st.copy(
                inventory = st.inventory.map { if (it.id == partId) it.copy(availableStock = newStock) else it },
                stockMovements = listOf(movement) + st.stockMovements
            )
        }
        val deltaLabel = if (actualDelta >= 0) "+$actualDelta" else "$actualDelta"
        emitSuccess("${type.label} recorded for ${part.name} ($deltaLabel). New stock: $newStock.")
        return ActionResult.Success("Recorded")
    }

    fun addSupplier(name: String, phone: String, city: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) return emitBlocked("Only Admin can add suppliers.")
        if (name.isBlank()) return emitBlocked("Supplier name is required.")
        val sup = Supplier("SUP-${UUID.randomUUID().toString().replace("-", "").take(12)}", name.trim(), phone.trim(), city.trim())
        updateState { it.copy(suppliers = listOf(sup) + it.suppliers) }
        emitSuccess("Supplier ${sup.name} added.")
        return ActionResult.Success("Added")
    }

    // --- Invoice Generation & Manual Payment Tracking ---

    fun generateInvoiceForJob(
        jobId: String,
        labourItems: List<LabourItem>,
        partItems: List<EstimatePartItem>,
        additionalCharges: Double,
        additionalChargesTaxable: Boolean,
        discount: Double,
        gstEnabled: Boolean,
        gstType: GstType,
        gstPercent: Double,
        notes: String = ""
    ): Invoice? {
        if (actorRole() != UserRole.ADMIN) {
            emitBlocked("Only Admin can generate invoices.")
            return null
        }
        val current = _state.value
        val job = current.jobs.find { it.id == jobId }
        if (job == null || job.status == JobStatus.CANCELLED) {
            emitBlocked("Cannot generate invoice for a missing or cancelled job.")
            return null
        }
        if (!job.hasCustomerApproval) {
            emitBlocked("Customer approval on the latest estimate is required before generating an invoice.")
            return null
        }
        if (gstPercent.isNaN() || gstPercent !in 0.0..100.0) {
            emitBlocked("GST percentage must be between 0% and 100%.")
            return null
        }
        if (additionalCharges < 0.0 || discount < 0.0) {
            emitBlocked("Additional charges and discount must be non-negative.")
            return null
        }

        val calc = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = labourItems,
            partItems = partItems,
            additionalCharges = additionalCharges,
            additionalChargesTaxable = additionalChargesTaxable,
            discount = discount,
            gstEnabled = gstEnabled,
            gstType = gstType,
            gstPercent = gstPercent
        )

        val existing = current.invoices.find { it.jobId == jobId }
        val now = System.currentTimeMillis()
        val invoiceId = existing?.id ?: "INV-${currentYear()}-${current.nextInvoiceSequence.toString().padStart(4, '0')}"

        val invoice = Invoice(
            id = invoiceId,
            jobId = jobId,
            createdAt = existing?.createdAt ?: now,
            labourItems = labourItems,
            partItems = partItems,
            additionalCharges = additionalCharges,
            additionalChargesTaxable = additionalChargesTaxable,
            discount = discount,
            gstEnabled = gstEnabled,
            gstType = gstType,
            gstPercent = gstPercent,
            taxableAmount = calc.taxableAmount,
            cgstAmount = calc.cgstAmount,
            sgstAmount = calc.sgstAmount,
            igstAmount = calc.igstAmount,
            grandTotal = calc.grandTotal,
            payments = existing?.payments ?: emptyList(),
            notes = notes.trim()
        )

        updateState { st ->
            st.copy(
                invoices = if (existing != null) {
                    st.invoices.map { if (it.id == invoiceId) invoice else it }
                } else {
                    listOf(invoice) + st.invoices
                },
                nextInvoiceSequence = if (existing != null) st.nextInvoiceSequence else st.nextInvoiceSequence + 1,
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                timestamp = now,
                                title = "Invoice $invoiceId Generated",
                                subtitle = "Grand Total: ${WorkshopCalculations.formatInr(invoice.grandTotal, true)}",
                                actorName = actorName()
                            )
                        )
                    } else j
                }
            )
        }
        emitSuccess("Invoice $invoiceId generated (${WorkshopCalculations.formatInr(invoice.grandTotal, true)}).")
        return invoice
    }

    fun recordPayment(
        invoiceId: String,
        amount: Double,
        method: PaymentMethod,
        referenceNote: String,
        isAdvance: Boolean
    ): ActionResult {
        if (actorRole() == UserRole.MECHANIC) {
            return emitBlocked("Mechanics cannot record customer payments.")
        }
        if (amount <= 0.0) return emitBlocked("Enter a valid payment amount greater than ₹0.")
        val inv = _state.value.invoices.find { it.id == invoiceId } ?: return emitBlocked("Invoice not found.")
        if (amount > inv.outstandingBalance + 0.01) {
            return emitBlocked("Payment exceeds outstanding balance of ${WorkshopCalculations.formatInr(inv.outstandingBalance, true)}.")
        }

        val now = System.currentTimeMillis()
        val entry = PaymentEntry(
            id = "PAY-${UUID.randomUUID().toString().replace("-", "").take(12)}",
            amount = WorkshopCalculations.round2(amount),
            method = method,
            dateMillis = now,
            recordedByName = actorName(),
            referenceNote = referenceNote.trim(),
            isAdvance = isAdvance
        )

        updateState { st ->
            st.copy(
                invoices = st.invoices.map { i ->
                    if (i.id == invoiceId) i.copy(payments = i.payments + entry) else i
                },
                jobs = st.jobs.map { j ->
                    if (j.id == inv.jobId) {
                        j.copy(
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                timestamp = now,
                                title = "Payment Recorded (${method.label})",
                                subtitle = "${WorkshopCalculations.formatInr(amount, true)}${if (isAdvance) " (Advance)" else ""} • ${referenceNote.ifBlank { "Recorded by ${actorName()}" }}",
                                actorName = actorName()
                            )
                        )
                    } else j
                }
            )
        }
        emitSuccess("Payment of ${WorkshopCalculations.formatInr(amount, true)} recorded via ${method.label}.")
        return ActionResult.Success("Payment recorded")
    }

    // --- Settings, Staff & PINs, Notifications ---

    fun updateSettings(newSettings: WorkshopSettings): ActionResult {
        if (actorRole() != UserRole.ADMIN) return emitBlocked("Only Admin can update workshop settings.")
        updateState { it.copy(settings = newSettings) }
        emitSuccess("Workshop settings saved.")
        return ActionResult.Success("Saved")
    }

    fun saveStaffAccount(existingId: String?, name: String, role: UserRole, pin: String, phone: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) return emitBlocked("Only Admin can manage staff accounts and PINs.")
        if (name.isBlank() || pin.length != 4 || !pin.all { it.isDigit() }) {
            return emitBlocked("Enter a staff name and a valid 4-digit numeric PIN.")
        }
        val duplicatePin = _state.value.staff.any { it.pin == pin && it.id != existingId && it.active }
        if (duplicatePin) return emitBlocked("PIN $pin is already assigned to another staff member.")

        val id = existingId ?: "STF-${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val account = StaffAccount(id = id, name = name.trim(), role = role, pin = pin, phone = phone.trim(), active = true)
        updateState { st ->
            val exists = st.staff.any { it.id == id }
            st.copy(staff = if (exists) st.staff.map { if (it.id == id) account else it } else st.staff + account)
        }
        if (_currentUser.value?.id == id) {
            _currentUser.value = account
        }
        emitSuccess("Staff account ${account.name} saved.")
        return ActionResult.Success("Saved")
    }

    fun markNotificationRead(notificationId: String) {
        updateState { st ->
            st.copy(notifications = st.notifications.map { if (it.id == notificationId) it.copy(isRead = true) else it })
        }
    }

    fun markAllNotificationsRead(role: UserRole) {
        updateState { st ->
            st.copy(notifications = st.notifications.map { if (it.targetRole == role) it.copy(isRead = true) else it })
        }
    }

    fun resetDemoData() {
        if (actorRole() != UserRole.ADMIN) {
            emitBlocked("Only Admin can clear workshop data.")
            return
        }
        viewModelScope.launch {
            writeMutex.withLock {
                val res = repository.clearWorkshopData(workshopId)
                res.onSuccess {
                    val preservedMovements = _state.value.stockMovements
                    clearKnownDocIds(preservedMovements.map { it.id }.toSet())
                    val fresh = WorkshopSeedData.createInitialState().copy(stockMovements = preservedMovements)
                    _state.value = fresh
                    val currentRole = _currentUser.value?.role
                    if (currentRole != null) {
                        _currentUser.value = fresh.staff.firstOrNull { it.role == currentRole }
                    }
                    emitSuccess("Workshop operational cloud data cleared. Append-only stock audit logs retained.")
                }.onFailure { err ->
                    emitBlocked("Could not clear cloud data: ${err.message ?: "Try again."}")
                }
            }
        }
    }

    // Helper lookup functions for UI
    fun getCustomer(id: String): Customer? = _state.value.customers.find { it.id == id }
    fun getVehicle(id: String): Vehicle? = _state.value.vehicles.find { it.id == id }
    fun getStaff(id: String?): StaffAccount? = id?.let { sid -> _state.value.staff.find { it.id == sid } }
    fun getInvoiceForJob(jobId: String): Invoice? = _state.value.invoices.find { it.jobId == jobId }
    fun getPartRequestsForJob(jobId: String): List<PartRequest> = _state.value.partRequests.filter { it.jobId == jobId }
}
