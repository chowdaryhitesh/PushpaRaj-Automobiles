package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

sealed class ActionResult {
    data class Success(val message: String) : ActionResult()
    data class Blocked(val reason: String) : ActionResult()
}

class WorkshopViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val repository: WorkshopRepository =
        WorkshopRepository(WorkshopDatabase.getInstance(application).snapshotDao())

    private val _state = MutableStateFlow(WorkshopSeedData.createInitialState())
    val state: StateFlow<WorkshopState> = _state.asStateFlow()

    private val _currentUser = MutableStateFlow<StaffAccount?>(null)
    val currentUser: StateFlow<StaffAccount?> = _currentUser.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    private val _feedback = MutableSharedFlow<ActionResult>(extraBufferCapacity = 8)
    val feedback: SharedFlow<ActionResult> = _feedback.asSharedFlow()

    init {
        viewModelScope.launch {
            runCatching { repository.loadOrSeed() }
                .onSuccess { loaded -> _state.value = loaded }
            _isLoaded.value = true
        }
    }

    private fun updateState(transform: (WorkshopState) -> WorkshopState) {
        val updated = transform(_state.value)
        _state.value = updated
        viewModelScope.launch {
            repository.save(updated)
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
            ) ?: Customer("CUST-${UUID.randomUUID().toString().take(6)}", customerName.trim(), customerPhone.trim(), now)
        } else {
            val matchedByPhone = if (customerPhone.isNotBlank()) {
                current.customers.find { it.phone.filter { c -> c.isDigit() } == customerPhone.filter { c -> c.isDigit() } }
            } else null
            matchedByPhone ?: Customer("CUST-${UUID.randomUUID().toString().take(6)}", customerName.trim(), customerPhone.trim(), now)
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
                id = "VEH-${UUID.randomUUID().toString().take(6)}",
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

        val jobId = "JOB-2026-${current.nextJobSequence}"
        val photos = draftPhotos.mapIndexed { idx, (cat, uri) ->
            JobPhoto(
                id = "PH-${UUID.randomUUID().toString().take(6)}-$idx",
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
                id = "TL-${UUID.randomUUID().toString().take(6)}",
                timestamp = now,
                title = "Walk-in Job Created",
                subtitle = "${vehicle.model} (${vehicle.registrationNumber}) checked in by $actor",
                actorName = actor
            )
        )
        if (mechanic != null) {
            timeline.add(
                JobTimelineEvent(
                    id = "TL-${UUID.randomUUID().toString().take(6)}",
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
                id = "N-${UUID.randomUUID().toString().take(6)}",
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
                    id = "N-${UUID.randomUUID().toString().take(6)}",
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
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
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
                        id = "N-${UUID.randomUUID().toString().take(6)}",
                        targetRole = UserRole.MECHANIC,
                        title = actionTitle,
                        message = "$jobId has been assigned to ${mechanic.name}.",
                        jobId = jobId,
                        timestamp = now
                    ),
                    WorkshopNotification(
                        id = "N-${UUID.randomUUID().toString().take(6)}",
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
            id = "PH-${UUID.randomUUID().toString().take(6)}",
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
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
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
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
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
                        id = "N-${UUID.randomUUID().toString().take(6)}",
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
        val approved = job.latestApprovedEstimate?.approvedAmount ?: return null
        val proposed = approved + additionalExpenseAmount
        return WorkshopCalculations.checkAdditionalCostTolerance(
            approvedAmount = approved,
            tolerancePercent = _state.value.settings.extraCostTolerancePercent,
            proposedAmount = proposed
        )
    }

    fun applyMinorAdditionalChargeWithinTolerance(jobId: String, description: String, amount: Double): ActionResult {
        if (actorRole() != UserRole.ADMIN) {
            return emitBlocked("Only Admin can record additional workshop charges.")
        }
        val job = _state.value.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        val latestApproved = job.latestApprovedEstimate
            ?: return emitBlocked("No approved estimate found for this job.")
        val check = WorkshopCalculations.checkAdditionalCostTolerance(
            approvedAmount = latestApproved.approvedAmount ?: latestApproved.totalAmount,
            tolerancePercent = _state.value.settings.extraCostTolerancePercent,
            proposedAmount = (latestApproved.approvedAmount ?: latestApproved.totalAmount) + amount
        )
        if (check.isExceeded) {
            return emitBlocked(
                "Blocked: Proposed total (${WorkshopCalculations.formatInr(check.proposedAmount)}) exceeds the ${check.tolerancePercent.toInt()}% extra-cost tolerance limit of ${WorkshopCalculations.formatInr(check.maxPermittedAmount)}. Create a Revised Estimate for renewed customer approval."
            )
        }
        val now = System.currentTimeMillis()
        val updatedLabour = latestApproved.labourItems + LabourItem(
            id = "L-${UUID.randomUUID().toString().take(6)}",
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
        val updatedRevision = latestApproved.copy(
            labourItems = updatedLabour,
            taxableAmount = calc.taxableAmount,
            cgstAmount = calc.cgstAmount,
            sgstAmount = calc.sgstAmount,
            igstAmount = calc.igstAmount,
            totalAmount = calc.grandTotal
        )
        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            estimates = j.estimates.map { if (it.id == latestApproved.id) updatedRevision else it },
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
                                timestamp = now,
                                title = "Additional Charge Within Tolerance",
                                subtitle = "+${WorkshopCalculations.formatInr(amount)} ($description) • Within ${check.tolerancePercent.toInt()}% limit",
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
                id = "N-${UUID.randomUUID().toString().take(6)}",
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
                    id = "N-${UUID.randomUUID().toString().take(6)}",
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
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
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
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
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
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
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
                        id = "N-${UUID.randomUUID().toString().take(6)}",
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

    fun approveRepairCompletion(jobId: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) {
            return emitBlocked("Only Admin can approve repair completion.")
        }
        val job = _state.value.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) return emitBlocked("Job is cancelled.")
        if (!job.hasCustomerApproval) return emitBlocked("Customer approval is required first.")

        val now = System.currentTimeMillis()
        updateState { st ->
            st.copy(
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            status = JobStatus.READY_FOR_DELIVERY,
                            mechanicSubmittedCompletion = true,
                            adminApprovedCompletion = true,
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
                                timestamp = now,
                                title = "Admin Approved Completion",
                                subtitle = "QC verified • Vehicle Ready for Delivery",
                                actorName = actorName()
                            )
                        )
                    } else j
                },
                notifications = listOf(
                    WorkshopNotification(
                        id = "N-${UUID.randomUUID().toString().take(6)}",
                        targetRole = UserRole.RECEPTIONIST,
                        title = "Vehicle Ready for Delivery",
                        message = "$jobId passed Admin QC and is Ready for Delivery.",
                        jobId = jobId,
                        timestamp = now
                    )
                ) + st.notifications
            )
        }
        emitSuccess("Repair completion approved! $jobId is now Ready for Delivery.")
        return ActionResult.Success("Approved")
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
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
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
        if (quantity <= 0) return emitBlocked("Quantity must be at least 1.")
        val current = _state.value
        val job = current.jobs.find { it.id == jobId } ?: return emitBlocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) return emitBlocked("Cannot request parts for a cancelled job.")
        val part = current.inventory.find { it.id == partId } ?: return emitBlocked("Part not found.")

        val now = System.currentTimeMillis()
        val req = PartRequest(
            id = "PRQ-${UUID.randomUUID().toString().take(6)}",
            jobId = jobId,
            partId = part.id,
            partName = part.name,
            partCode = part.code,
            quantityRequested = quantity,
            unitSellingPrice = part.sellingPrice,
            unitPurchasePrice = part.purchasePrice,
            status = PartRequestStatus.REQUESTED,
            requestedByName = actorName(),
            requestedAt = now,
            notes = notes.trim()
        )

        // Note: NO stock deduction here! Stock is strictly deducted when Admin issues the part.
        updateState { st ->
            st.copy(
                partRequests = listOf(req) + st.partRequests,
                jobs = st.jobs.map { j ->
                    if (j.id == jobId) {
                        j.copy(
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
                                timestamp = now,
                                title = "Spare Part Requested",
                                subtitle = "${part.name} (Qty: $quantity) requested — awaiting Admin approval",
                                actorName = actorName()
                            )
                        )
                    } else j
                },
                notifications = listOf(
                    WorkshopNotification(
                        id = "N-${UUID.randomUUID().toString().take(6)}",
                        targetRole = UserRole.ADMIN,
                        title = "Spare Parts Request",
                        message = "${actorName()} requested $quantity × ${part.name} for $jobId.",
                        jobId = jobId,
                        timestamp = now
                    )
                ) + st.notifications
            )
        }
        emitSuccess("Part request submitted for Admin approval (stock unchanged until issued).")
        return ActionResult.Success("Requested")
    }

    fun approvePartRequest(requestId: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) return emitBlocked("Only Admin can approve parts requests.")
        updateState { st ->
            st.copy(
                partRequests = st.partRequests.map { r ->
                    if (r.id == requestId && r.status == PartRequestStatus.REQUESTED) {
                        r.copy(status = PartRequestStatus.APPROVED, approvedByName = actorName())
                    } else r
                }
            )
        }
        emitSuccess("Parts request approved. Tap 'Issue Part' to deduct stock and hand over to mechanic.")
        return ActionResult.Success("Approved")
    }

    fun rejectPartRequest(requestId: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) return emitBlocked("Only Admin can reject parts requests.")
        updateState { st ->
            st.copy(
                partRequests = st.partRequests.map { r ->
                    if (r.id == requestId && (r.status == PartRequestStatus.REQUESTED || r.status == PartRequestStatus.APPROVED)) {
                        r.copy(status = PartRequestStatus.REJECTED, approvedByName = actorName())
                    } else r
                }
            )
        }
        emitSuccess("Parts request rejected.")
        return ActionResult.Success("Rejected")
    }

    fun issuePartRequest(requestId: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) {
            return emitBlocked("Action blocked: Only Admin can issue inventory parts.")
        }
        val current = _state.value
        val req = current.partRequests.find { it.id == requestId } ?: return emitBlocked("Request not found.")
        if (req.status == PartRequestStatus.ISSUED) return emitBlocked("Part already issued.")
        if (req.status == PartRequestStatus.REJECTED) return emitBlocked("Rejected request cannot be issued.")

        val part = current.inventory.find { it.id == req.partId } ?: return emitBlocked("Inventory part not found.")
        if (part.availableStock < req.quantityRequested) {
            return emitBlocked("Insufficient stock for ${part.name}. Available: ${part.availableStock}, Requested: ${req.quantityRequested}.")
        }

        val now = System.currentTimeMillis()
        val newStock = part.availableStock - req.quantityRequested
        val movement = StockMovement(
            id = "SM-${UUID.randomUUID().toString().take(6)}",
            partId = part.id,
            partName = part.name,
            type = StockMovementType.ISSUED_TO_JOB,
            quantityDelta = -req.quantityRequested,
            jobId = req.jobId,
            note = "Issued to ${req.requestedByName}",
            timestamp = now,
            actorName = actorName()
        )

        val newNotifs = mutableListOf(
            WorkshopNotification(
                id = "N-${UUID.randomUUID().toString().take(6)}",
                targetRole = UserRole.MECHANIC,
                title = "Spare Parts Issued",
                message = "${req.quantityRequested} × ${part.name} issued for ${req.jobId}.",
                jobId = req.jobId,
                timestamp = now
            )
        )
        if (newStock <= part.minStockLevel) {
            newNotifs.add(
                WorkshopNotification(
                    id = "N-${UUID.randomUUID().toString().take(6)}",
                    targetRole = UserRole.ADMIN,
                    title = "Low Stock Alert",
                    message = "${part.name} (${part.code}) is down to $newStock units (min: ${part.minStockLevel}).",
                    jobId = null,
                    timestamp = now
                )
            )
        }

        updateState { st ->
            st.copy(
                inventory = st.inventory.map { p ->
                    if (p.id == part.id) p.copy(availableStock = newStock) else p
                },
                partRequests = st.partRequests.map { r ->
                    if (r.id == requestId) {
                        r.copy(
                            status = PartRequestStatus.ISSUED,
                            quantityIssued = r.quantityRequested,
                            approvedByName = r.approvedByName ?: actorName(),
                            issuedAt = now
                        )
                    } else r
                },
                stockMovements = listOf(movement) + st.stockMovements,
                jobs = st.jobs.map { j ->
                    if (j.id == req.jobId) {
                        val nextStatus = if (j.status == JobStatus.WAITING_FOR_PARTS && j.hasCustomerApproval) {
                            JobStatus.REPAIR_IN_PROGRESS
                        } else j.status
                        j.copy(
                            status = nextStatus,
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
                                timestamp = now,
                                title = "Spare Part Issued",
                                subtitle = "${req.quantityRequested} × ${part.name} issued (Stock deducted to $newStock)",
                                actorName = actorName()
                            )
                        )
                    } else j
                },
                notifications = newNotifs + st.notifications
            )
        }
        emitSuccess("Issued ${req.quantityRequested} × ${part.name}. Remaining stock: $newStock.")
        return ActionResult.Success("Issued")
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
        val current = _state.value
        val req = current.partRequests.find { it.id == requestId } ?: return emitBlocked("Request not found.")
        if (req.status != PartRequestStatus.ISSUED) return emitBlocked("Only issued parts can be returned.")
        val maxReturnable = req.quantityIssued - req.quantityReturned
        if (returnQuantity <= 0 || returnQuantity > maxReturnable) {
            return emitBlocked("Return quantity must be between 1 and $maxReturnable.")
        }
        val now = System.currentTimeMillis()
        val movement = StockMovement(
            id = "SM-${UUID.randomUUID().toString().take(6)}",
            partId = req.partId,
            partName = req.partName,
            type = StockMovementType.RETURNED_FROM_JOB,
            quantityDelta = +returnQuantity,
            jobId = req.jobId,
            note = "Unused part returned by ${actorName()}",
            timestamp = now,
            actorName = actorName()
        )
        updateState { st ->
            st.copy(
                inventory = st.inventory.map { p ->
                    if (p.id == req.partId) p.copy(availableStock = p.availableStock + returnQuantity) else p
                },
                partRequests = st.partRequests.map { r ->
                    if (r.id == requestId) {
                        val newReturned = r.quantityReturned + returnQuantity
                        val clampedUsed = r.quantityUsed.coerceAtMost(r.quantityIssued - newReturned)
                        r.copy(quantityReturned = newReturned, quantityUsed = clampedUsed)
                    } else r
                },
                stockMovements = listOf(movement) + st.stockMovements
            )
        }
        emitSuccess("Returned $returnQuantity × ${req.partName} back to inventory stock.")
        return ActionResult.Success("Returned")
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

        val supplier = _state.value.suppliers.find { it.id == supplierId } ?: _state.value.suppliers.firstOrNull()
        val id = existingId ?: "PRT-${UUID.randomUUID().toString().take(6)}"
        val part = InventoryPart(
            id = id,
            name = name.trim(),
            code = code.trim().uppercase(),
            category = category.trim().ifBlank { "General" },
            purchasePrice = purchasePrice,
            sellingPrice = sellingPrice,
            availableStock = availableStock.coerceAtLeast(0),
            minStockLevel = minStockLevel.coerceAtLeast(0),
            supplierId = supplier?.id ?: "",
            supplierName = supplier?.name ?: "Direct"
        )

        updateState { st ->
            val exists = st.inventory.any { it.id == id }
            st.copy(
                inventory = if (exists) st.inventory.map { if (it.id == id) part else it } else listOf(part) + st.inventory
            )
        }
        emitSuccess(if (existingId != null) "${part.name} updated." else "${part.name} added to inventory.")
        return ActionResult.Success("Saved")
    }

    fun recordStockEntry(partId: String, delta: Int, type: StockMovementType, note: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) return emitBlocked("Only Admin can record purchases or stock adjustments.")
        val part = _state.value.inventory.find { it.id == partId } ?: return emitBlocked("Part not found.")
        val newStock = (part.availableStock + delta).coerceAtLeast(0)
        val now = System.currentTimeMillis()
        val movement = StockMovement(
            id = "SM-${UUID.randomUUID().toString().take(6)}",
            partId = part.id,
            partName = part.name,
            type = type,
            quantityDelta = delta,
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
        emitSuccess("${type.label} recorded for ${part.name}. New stock: $newStock.")
        return ActionResult.Success("Recorded")
    }

    fun addSupplier(name: String, phone: String, city: String): ActionResult {
        if (actorRole() != UserRole.ADMIN) return emitBlocked("Only Admin can add suppliers.")
        if (name.isBlank()) return emitBlocked("Supplier name is required.")
        val sup = Supplier("SUP-${UUID.randomUUID().toString().take(6)}", name.trim(), phone.trim(), city.trim())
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
        val invoiceId = existing?.id ?: "INV-2026-${current.nextInvoiceSequence.toString().padStart(4, '0')}"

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
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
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
        if (amount > inv.outstandingBalance + 1.0) {
            return emitBlocked("Payment exceeds outstanding balance of ${WorkshopCalculations.formatInr(inv.outstandingBalance, true)}.")
        }

        val now = System.currentTimeMillis()
        val entry = PaymentEntry(
            id = "PAY-${UUID.randomUUID().toString().take(6)}",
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
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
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

        val id = existingId ?: "STF-${UUID.randomUUID().toString().take(6)}"
        val account = StaffAccount(id = id, name = name.trim(), role = role, pin = pin, phone = phone.trim(), active = true)
        updateState { st ->
            val exists = st.staff.any { it.id == id }
            st.copy(staff = if (exists) st.staff.map { if (it.id == id) account else it } else st.staff + account)
        }
        if (_currentUser.value?.id == id) {
            _currentUser.value = account
        }
        emitSuccess("Staff account ${account.name} saved (PIN: $pin).")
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
        viewModelScope.launch {
            val fresh = repository.resetToDemoData()
            _state.value = fresh
            val currentRole = _currentUser.value?.role
            if (currentRole != null) {
                _currentUser.value = fresh.staff.firstOrNull { it.role == currentRole }
            }
            emitSuccess("All workshop data cleared. Fresh database ready.")
        }
    }

    // Helper lookup functions for UI
    fun getCustomer(id: String): Customer? = _state.value.customers.find { it.id == id }
    fun getVehicle(id: String): Vehicle? = _state.value.vehicles.find { it.id == id }
    fun getStaff(id: String?): StaffAccount? = id?.let { sid -> _state.value.staff.find { it.id == sid } }
    fun getInvoiceForJob(jobId: String): Invoice? = _state.value.invoices.find { it.jobId == jobId }
    fun getPartRequestsForJob(jobId: String): List<PartRequest> = _state.value.partRequests.filter { it.jobId == jobId }
}
