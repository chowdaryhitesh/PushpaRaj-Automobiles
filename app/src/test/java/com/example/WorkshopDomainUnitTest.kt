package com.example

import com.example.data.*
import org.junit.Assert.*
import org.junit.Test

class WorkshopDomainUnitTest {

    @Test
    fun freshInitialStateHasDefaultPinsAndZeroSampleRecords() {
        val state = WorkshopSeedData.createInitialState()
        assertEquals("PushpaRaj Automobiles", state.settings.workshopName)
        assertEquals(5, state.staff.size)

        val admins = state.staff.filter { it.role == UserRole.ADMIN }
        val receptionists = state.staff.filter { it.role == UserRole.RECEPTIONIST }
        val mechanics = state.staff.filter { it.role == UserRole.MECHANIC }
        assertEquals(1, admins.size)
        assertEquals(1, receptionists.size)
        assertEquals(3, mechanics.size)

        assertEquals("1234", admins[0].pin)
        assertEquals("2345", receptionists[0].pin)
        assertEquals(listOf("3456", "4567", "5678"), mechanics.map { it.pin })

        // Verify legacy 3-staff rosters automatically upgrade to 1 Admin, 1 Receptionist, 3 Mechanics
        val legacy = listOf(
            StaffAccount("STF-1", "Owner", UserRole.ADMIN, "1234", ""),
            StaffAccount("STF-2", "Desk", UserRole.RECEPTIONIST, "2345", ""),
            StaffAccount("STF-3", "Raju", UserRole.MECHANIC, "3456", "")
        )
        val upgraded = WorkshopSeedData.ensureRequiredStaffRoster(legacy)
        assertEquals(5, upgraded.size)
        assertEquals(3, upgraded.count { it.role == UserRole.MECHANIC })
        assertEquals("Raju", upgraded.first { it.id == "STF-3" }.name)
        assertEquals(5, upgraded.map { it.pin }.toSet().size)

        assertTrue(state.customers.isEmpty())
        assertTrue(state.vehicles.isEmpty())
        assertTrue(state.jobs.isEmpty())
        assertTrue(state.inventory.isEmpty())
        assertTrue(state.suppliers.isEmpty())
        assertTrue(state.invoices.isEmpty())
        assertTrue(state.notifications.isEmpty())
    }

    @Test
    fun additionalCostToleranceEnforcesMaxPermittedLimit() {
        // Exact spec example: ₹5,000 approved + 10% tolerance = ₹5,500 max permitted
        val within = WorkshopCalculations.checkAdditionalCostTolerance(
            approvedAmount = 5000.0,
            tolerancePercent = 10.0,
            proposedAmount = 5400.0
        )
        assertEquals(5500.0, within.maxPermittedAmount, 0.01)
        assertFalse(within.isExceeded)
        assertEquals(0.0, within.excessAmount, 0.01)

        val exceeded = WorkshopCalculations.checkAdditionalCostTolerance(
            approvedAmount = 5000.0,
            tolerancePercent = 10.0,
            proposedAmount = 5800.0
        )
        assertTrue(exceeded.isExceeded)
        assertEquals(300.0, exceeded.excessAmount, 0.01)
    }

    @Test
    fun configurableGstCalculatesCgstSgstIgstAndSelectiveTaxability() {
        val labour = listOf(
            LabourItem("L1", "General Service", 1.0, 2000.0, taxApplicable = true),
            LabourItem("L2", "Non-taxable Wash Voucher", 1.0, 500.0, taxApplicable = false)
        )
        val parts = listOf(
            EstimatePartItem("P1", "PRT-1", "Engine Oil", 1, 2000.0, 1450.0, taxApplicable = true)
        )

        // Intra-State CGST + SGST @ 18% (only on ₹4,000 taxable items, NOT ₹500 non-taxable)
        val intra = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = labour,
            partItems = parts,
            additionalCharges = 0.0,
            additionalChargesTaxable = true,
            discount = 0.0,
            gstEnabled = true,
            gstType = GstType.CGST_SGST,
            gstPercent = 18.0
        )
        assertEquals(4000.0, intra.taxableAmount, 0.01)
        assertEquals(360.0, intra.cgstAmount, 0.01)
        assertEquals(360.0, intra.sgstAmount, 0.01)
        assertEquals(0.0, intra.igstAmount, 0.01)
        assertEquals(5220.0, intra.grandTotal, 0.01)

        // Inter-State IGST @ 18%
        val inter = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = labour,
            partItems = parts,
            additionalCharges = 0.0,
            additionalChargesTaxable = true,
            discount = 0.0,
            gstEnabled = true,
            gstType = GstType.IGST,
            gstPercent = 18.0
        )
        assertEquals(0.0, inter.cgstAmount, 0.01)
        assertEquals(0.0, inter.sgstAmount, 0.01)
        assertEquals(720.0, inter.igstAmount, 0.01)
        assertEquals(5220.0, inter.grandTotal, 0.01)

        // GST Disabled
        val noGst = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = labour,
            partItems = parts,
            additionalCharges = 0.0,
            additionalChargesTaxable = true,
            discount = 0.0,
            gstEnabled = false,
            gstType = GstType.CGST_SGST,
            gstPercent = 18.0
        )
        assertEquals(0.0, noGst.totalTax, 0.01)
        assertEquals(4500.0, noGst.grandTotal, 0.01)
    }

    @Test
    fun freshBusinessOverviewStartsAtZeroAndFormatsInr() {
        val state = WorkshopSeedData.createInitialState()
        val overview = WorkshopCalculations.calculateBusinessOverview(state)
        assertEquals(0.0, overview.todaysRevenue, 0.01)
        assertEquals(0.0, overview.monthlyRevenue, 0.01)
        assertEquals(0.0, overview.outstandingPayments, 0.01)
        assertEquals(0.0, overview.sparePartsPurchaseCost, 0.01)
        assertEquals(0.0, overview.estimatedGrossProfit, 0.01)

        assertEquals("₹5,500", WorkshopCalculations.formatInr(5500.0))
        assertEquals("₹1,25,000", WorkshopCalculations.formatInr(125000.0))
    }

    @Test
    fun viewModelHasCloudRepositoryConstructorAndStateSerializesCleanly() {
        val ctor = com.example.viewmodel.WorkshopViewModel::class.java
            .getConstructor(
                FirestoreWorkshopRepository::class.java,
                String::class.java,
                String::class.java
            )
        assertNotNull(ctor)

        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val adapter = moshi.adapter(WorkshopState::class.java)
        val initial = WorkshopSeedData.createInitialState()
        val json = adapter.toJson(initial)
        assertTrue(json.isNotBlank())
        val restored = adapter.fromJson(json)
        assertNotNull(restored)
        assertEquals(initial.jobs.size, restored!!.jobs.size)
        assertEquals(initial.inventory.size, restored.inventory.size)
    }

    private fun stateWithApprovedJob(status: JobStatus = JobStatus.REPAIR_IN_PROGRESS, approved: Boolean = true): WorkshopState {
        val base = WorkshopSeedData.createInitialState()
        val estimate = EstimateRevision(
            id = "EST-1",
            versionNumber = 1,
            labourItems = listOf(LabourItem("L1", "Brake Service", 1.0, 1500.0, true)),
            partItems = emptyList(),
            additionalCharges = 0.0,
            additionalChargesTaxable = true,
            gstEnabled = true,
            gstType = GstType.CGST_SGST,
            gstPercent = 18.0,
            taxableAmount = 1500.0,
            cgstAmount = 135.0,
            sgstAmount = 135.0,
            igstAmount = 0.0,
            totalAmount = 1770.0,
            approvalStatus = if (approved) ApprovalStatus.APPROVED else ApprovalStatus.PENDING,
            approvedAmount = if (approved) 1770.0 else null,
            createdByName = "Rajesh Sharma",
            createdAt = 1000L
        )
        val job = Job(
            id = "JOB-1001",
            customerId = "CUS-1",
            vehicleId = "VEH-1",
            createdAt = 1000L,
            status = status,
            estimates = listOf(estimate)
        )
        return base.copy(jobs = listOf(job))
    }

    @Test
    fun customPartRequestWorksWithEmptyInventoryAndAdminCanAddAndIssue() {
        val state = stateWithApprovedJob(status = JobStatus.WAITING_FOR_PARTS, approved = true)
        assertTrue(state.inventory.isEmpty())

        val reqRes = WorkshopWorkflowEngine.requestCustomPart(
            state = state,
            jobId = "JOB-1001",
            partName = "Front Brake Pad Set",
            partCode = "BP-01",
            quantity = 2,
            unitSellingPrice = 1200.0,
            unitPurchasePrice = 850.0,
            notes = "Urgent for front wheel",
            actorName = "Suresh Kumar",
            now = 2000L
        )
        assertTrue(reqRes is WorkflowTransitionResult.Success)
        val afterReq = (reqRes as WorkflowTransitionResult.Success).newState
        assertEquals(1, afterReq.partRequests.size)
        val req = afterReq.partRequests.first()
        assertTrue(req.isCustomPart)
        assertEquals(PartRequestStatus.REQUESTED, req.status)

        // Admin approves only first -> mechanic notified, timeline updated
        val approveRes = WorkshopWorkflowEngine.approvePartRequest(
            state = afterReq,
            requestId = req.id,
            actorRole = UserRole.ADMIN,
            actorName = "Rajesh Sharma",
            now = 3000L
        )
        assertTrue(approveRes is WorkflowTransitionResult.Success)
        val afterApprove = (approveRes as WorkflowTransitionResult.Success).newState
        assertEquals(PartRequestStatus.APPROVED, afterApprove.partRequests.first().status)
        assertTrue(afterApprove.notifications.any { it.targetRole == UserRole.MECHANIC && it.title == "Spare Part Approved" })

        // Admin adds custom part to inventory with 4 units and issues 2 units
        val issueRes = WorkshopWorkflowEngine.restockAndIssuePartRequest(
            state = afterApprove,
            requestId = req.id,
            purchaseQty = 4,
            unitPurchasePrice = 800.0,
            unitSellingPrice = 1250.0,
            addToInventory = true,
            actorRole = UserRole.ADMIN,
            actorName = "Rajesh Sharma",
            now = 4000L
        )
        assertTrue(issueRes is WorkflowTransitionResult.Success)
        val afterIssue = (issueRes as WorkflowTransitionResult.Success).newState
        assertEquals(PartRequestStatus.ISSUED, afterIssue.partRequests.first().status)
        assertEquals(2, afterIssue.partRequests.first().quantityIssued)
        assertEquals(1, afterIssue.inventory.size)
        assertEquals(2, afterIssue.inventory.first().availableStock)
        assertEquals(JobStatus.REPAIR_IN_PROGRESS, afterIssue.jobs.first().status)
    }

    @Test
    fun inventoryPartStockDeductsOnlyOnIssueAndRestockHandlesOutOfStock() {
        val part = InventoryPart(
            id = "PRT-1",
            name = "Engine Oil 5W-30",
            code = "EO-5W30",
            category = "Oils",
            purchasePrice = 1400.0,
            sellingPrice = 1900.0,
            availableStock = 1,
            minStockLevel = 2,
            supplierId = "",
            supplierName = "Direct"
        )
        val state = stateWithApprovedJob().copy(inventory = listOf(part))

        val reqRes = WorkshopWorkflowEngine.requestInventoryPart(
            state = state,
            jobId = "JOB-1001",
            partId = "PRT-1",
            quantity = 3,
            notes = "Full flush",
            actorName = "Suresh Kumar",
            now = 2000L
        )
        val afterReq = (reqRes as WorkflowTransitionResult.Success).newState
        assertEquals(1, afterReq.inventory.first().availableStock) // unchanged on request

        val reqId = afterReq.partRequests.first().id
        val directIssue = WorkshopWorkflowEngine.issuePartRequest(
            state = afterReq,
            requestId = reqId,
            actorRole = UserRole.ADMIN,
            actorName = "Rajesh Sharma",
            now = 3000L
        )
        assertTrue(directIssue is WorkflowTransitionResult.Blocked) // only 1 in stock, 3 needed

        // Restock +4 (total 5) and issue 3 -> 2 remaining
        val restockIssue = WorkshopWorkflowEngine.restockAndIssuePartRequest(
            state = afterReq,
            requestId = reqId,
            purchaseQty = 4,
            unitPurchasePrice = 1400.0,
            unitSellingPrice = 1900.0,
            addToInventory = false,
            actorRole = UserRole.ADMIN,
            actorName = "Rajesh Sharma",
            now = 4000L
        )
        assertTrue(restockIssue is WorkflowTransitionResult.Success)
        val afterIssue = (restockIssue as WorkflowTransitionResult.Success).newState
        assertEquals(2, afterIssue.inventory.first().availableStock)
        assertEquals(PartRequestStatus.ISSUED, afterIssue.partRequests.first().status)

        // Return 1 unused -> stock goes back to 3, net consumed = 2
        val returnRes = WorkshopWorkflowEngine.returnUnusedPart(
            state = afterIssue,
            requestId = reqId,
            returnQuantity = 1,
            actorName = "Suresh Kumar",
            now = 5000L
        )
        val afterReturn = (returnRes as WorkflowTransitionResult.Success).newState
        assertEquals(3, afterReturn.inventory.first().availableStock)
        assertEquals(2, afterReturn.partRequests.first().netConsumedQuantity)
    }

    @Test
    fun adminRepairCompletionApprovalEnforcesRoleAndCustomerApproval() {
        val unapprovedState = stateWithApprovedJob(status = JobStatus.WAITING_FOR_APPROVAL, approved = false)
        val blockedUnapproved = WorkshopWorkflowEngine.approveRepairCompletion(
            state = unapprovedState,
            jobId = "JOB-1001",
            actorRole = UserRole.ADMIN,
            actorName = "Rajesh Sharma"
        )
        assertTrue(blockedUnapproved is WorkflowTransitionResult.Blocked)

        val approvedState = stateWithApprovedJob(status = JobStatus.REPAIR_IN_PROGRESS, approved = true)
        val blockedNonAdmin = WorkshopWorkflowEngine.approveRepairCompletion(
            state = approvedState,
            jobId = "JOB-1001",
            actorRole = UserRole.MECHANIC,
            actorName = "Suresh Kumar"
        )
        assertTrue(blockedNonAdmin is WorkflowTransitionResult.Blocked)

        val ok = WorkshopWorkflowEngine.approveRepairCompletion(
            state = approvedState,
            jobId = "JOB-1001",
            actorRole = UserRole.ADMIN,
            actorName = "Rajesh Sharma",
            now = 6000L
        )
        assertTrue(ok is WorkflowTransitionResult.Success)
        val readyState = (ok as WorkflowTransitionResult.Success).newState
        assertEquals(JobStatus.READY_FOR_DELIVERY, readyState.jobs.first().status)
        assertTrue(readyState.jobs.first().adminApprovedCompletion)
        assertTrue(readyState.notifications.any { it.targetRole == UserRole.RECEPTIONIST && it.jobId == "JOB-1001" })
    }
}
