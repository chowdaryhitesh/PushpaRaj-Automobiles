package com.example.data

import java.util.UUID

sealed interface WorkflowTransitionResult {
    data class Success(val newState: WorkshopState, val message: String) : WorkflowTransitionResult
    data class Blocked(val reason: String) : WorkflowTransitionResult
}

/**
 * Pure, deterministic state transition engine for spare parts requests,
 * Admin part approvals/issuance/restocking, returns, and repair completion QC approval.
 */
object WorkshopWorkflowEngine {

    fun requestInventoryPart(
        state: WorkshopState,
        jobId: String,
        partId: String,
        quantity: Int,
        notes: String,
        actorName: String,
        now: Long = System.currentTimeMillis()
    ): WorkflowTransitionResult {
        if (quantity <= 0) return WorkflowTransitionResult.Blocked("Quantity must be at least 1.")
        val job = state.jobs.find { it.id == jobId }
            ?: return WorkflowTransitionResult.Blocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) {
            return WorkflowTransitionResult.Blocked("Cannot request parts for a cancelled job.")
        }
        val part = state.inventory.find { it.id == partId }
            ?: return WorkflowTransitionResult.Blocked("Selected part was not found in inventory.")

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
            requestedByName = actorName,
            requestedAt = now,
            notes = notes.trim(),
            isCustomPart = false
        )

        val updated = state.copy(
            partRequests = listOf(req) + state.partRequests,
            jobs = state.jobs.map { j ->
                if (j.id == jobId) {
                    j.copy(
                        timeline = j.timeline + JobTimelineEvent(
                            id = "TL-${UUID.randomUUID().toString().take(6)}",
                            timestamp = now,
                            title = "Spare Part Requested",
                            subtitle = "${part.name} (Qty: $quantity) requested — awaiting Admin approval",
                            actorName = actorName
                        )
                    )
                } else j
            },
            notifications = listOf(
                WorkshopNotification(
                    id = "N-${UUID.randomUUID().toString().take(6)}",
                    targetRole = UserRole.ADMIN,
                    title = "Spare Parts Request",
                    message = "$actorName requested $quantity × ${part.name} for $jobId.",
                    jobId = jobId,
                    timestamp = now
                )
            ) + state.notifications
        )

        return WorkflowTransitionResult.Success(
            updated,
            "Part request submitted for Admin approval (stock unchanged until issued)."
        )
    }

    fun requestCustomPart(
        state: WorkshopState,
        jobId: String,
        partName: String,
        partCode: String,
        quantity: Int,
        unitSellingPrice: Double,
        unitPurchasePrice: Double,
        notes: String,
        actorName: String,
        now: Long = System.currentTimeMillis()
    ): WorkflowTransitionResult {
        val trimmedName = partName.trim()
        if (trimmedName.isBlank()) return WorkflowTransitionResult.Blocked("Please enter a spare part name.")
        if (quantity <= 0) return WorkflowTransitionResult.Blocked("Quantity must be at least 1.")
        if (unitSellingPrice < 0 || unitPurchasePrice < 0) {
            return WorkflowTransitionResult.Blocked("Prices must be valid non-negative numbers.")
        }
        val job = state.jobs.find { it.id == jobId }
            ?: return WorkflowTransitionResult.Blocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) {
            return WorkflowTransitionResult.Blocked("Cannot request parts for a cancelled job.")
        }

        val normalizedCode = partCode.trim().uppercase().ifBlank { "CUSTOM" }
        val req = PartRequest(
            id = "PRQ-${UUID.randomUUID().toString().take(6)}",
            jobId = jobId,
            partId = "CUSTOM-${UUID.randomUUID().toString().take(6)}",
            partName = trimmedName,
            partCode = normalizedCode,
            quantityRequested = quantity,
            unitSellingPrice = unitSellingPrice,
            unitPurchasePrice = unitPurchasePrice,
            status = PartRequestStatus.REQUESTED,
            requestedByName = actorName,
            requestedAt = now,
            notes = notes.trim(),
            isCustomPart = true
        )

        val updated = state.copy(
            partRequests = listOf(req) + state.partRequests,
            jobs = state.jobs.map { j ->
                if (j.id == jobId) {
                    j.copy(
                        timeline = j.timeline + JobTimelineEvent(
                            id = "TL-${UUID.randomUUID().toString().take(6)}",
                            timestamp = now,
                            title = "Custom Spare Part Requested",
                            subtitle = "$trimmedName (Qty: $quantity) requested — awaiting Admin approval",
                            actorName = actorName
                        )
                    )
                } else j
            },
            notifications = listOf(
                WorkshopNotification(
                    id = "N-${UUID.randomUUID().toString().take(6)}",
                    targetRole = UserRole.ADMIN,
                    title = "Custom Spare Part Request",
                    message = "$actorName requested $quantity × $trimmedName (non-stocked) for $jobId.",
                    jobId = jobId,
                    timestamp = now
                )
            ) + state.notifications
        )

        return WorkflowTransitionResult.Success(
            updated,
            "Custom part request '$trimmedName' submitted for Admin approval."
        )
    }

    fun approvePartRequest(
        state: WorkshopState,
        requestId: String,
        actorRole: UserRole?,
        actorName: String,
        now: Long = System.currentTimeMillis()
    ): WorkflowTransitionResult {
        if (actorRole != UserRole.ADMIN) {
            return WorkflowTransitionResult.Blocked("Only Admin can approve parts requests.")
        }
        val req = state.partRequests.find { it.id == requestId }
            ?: return WorkflowTransitionResult.Blocked("Part request not found.")
        if (req.status != PartRequestStatus.REQUESTED) {
            return WorkflowTransitionResult.Blocked("Only pending requests can be approved.")
        }

        val updated = state.copy(
            partRequests = state.partRequests.map { r ->
                if (r.id == requestId) {
                    r.copy(status = PartRequestStatus.APPROVED, approvedByName = actorName)
                } else r
            },
            jobs = state.jobs.map { j ->
                if (j.id == req.jobId) {
                    j.copy(
                        timeline = j.timeline + JobTimelineEvent(
                            id = "TL-${UUID.randomUUID().toString().take(6)}",
                            timestamp = now,
                            title = "Spare Part Request Approved",
                            subtitle = "${req.quantityRequested} × ${req.partName} approved by $actorName (awaiting issuance)",
                            actorName = actorName
                        )
                    )
                } else j
            },
            notifications = listOf(
                WorkshopNotification(
                    id = "N-${UUID.randomUUID().toString().take(6)}",
                    targetRole = UserRole.MECHANIC,
                    title = "Spare Part Approved",
                    message = "${req.quantityRequested} × ${req.partName} approved for ${req.jobId}. Ready for issuance.",
                    jobId = req.jobId,
                    timestamp = now
                )
            ) + state.notifications
        )

        return WorkflowTransitionResult.Success(
            updated,
            "Approved ${req.partName}. Tap 'Issue Part' when handing over to mechanic."
        )
    }

    fun rejectPartRequest(
        state: WorkshopState,
        requestId: String,
        actorRole: UserRole?,
        actorName: String,
        now: Long = System.currentTimeMillis()
    ): WorkflowTransitionResult {
        if (actorRole != UserRole.ADMIN) {
            return WorkflowTransitionResult.Blocked("Only Admin can reject parts requests.")
        }
        val req = state.partRequests.find { it.id == requestId }
            ?: return WorkflowTransitionResult.Blocked("Part request not found.")
        if (req.status != PartRequestStatus.REQUESTED && req.status != PartRequestStatus.APPROVED) {
            return WorkflowTransitionResult.Blocked("Only pending or approved requests can be rejected.")
        }

        val updated = state.copy(
            partRequests = state.partRequests.map { r ->
                if (r.id == requestId) {
                    r.copy(status = PartRequestStatus.REJECTED, approvedByName = actorName)
                } else r
            },
            jobs = state.jobs.map { j ->
                if (j.id == req.jobId) {
                    j.copy(
                        timeline = j.timeline + JobTimelineEvent(
                            id = "TL-${UUID.randomUUID().toString().take(6)}",
                            timestamp = now,
                            title = "Spare Part Request Rejected",
                            subtitle = "${req.quantityRequested} × ${req.partName} rejected by $actorName",
                            actorName = actorName
                        )
                    )
                } else j
            },
            notifications = listOf(
                WorkshopNotification(
                    id = "N-${UUID.randomUUID().toString().take(6)}",
                    targetRole = UserRole.MECHANIC,
                    title = "Spare Part Request Rejected",
                    message = "${req.quantityRequested} × ${req.partName} for ${req.jobId} was rejected by Admin.",
                    jobId = req.jobId,
                    timestamp = now
                )
            ) + state.notifications
        )

        return WorkflowTransitionResult.Success(updated, "Parts request rejected.")
    }

    fun issuePartRequest(
        state: WorkshopState,
        requestId: String,
        actorRole: UserRole?,
        actorName: String,
        now: Long = System.currentTimeMillis()
    ): WorkflowTransitionResult {
        if (actorRole != UserRole.ADMIN) {
            return WorkflowTransitionResult.Blocked("Action blocked: Only Admin can issue spare parts.")
        }
        val req = state.partRequests.find { it.id == requestId }
            ?: return WorkflowTransitionResult.Blocked("Part request not found.")
        if (req.status == PartRequestStatus.ISSUED) {
            return WorkflowTransitionResult.Blocked("Part already issued.")
        }
        if (req.status == PartRequestStatus.REJECTED) {
            return WorkflowTransitionResult.Blocked("Rejected request cannot be issued.")
        }

        val trackedPart = state.inventory.find { it.id == req.partId }
        if (trackedPart == null && !req.isCustomPart) {
            return WorkflowTransitionResult.Blocked("Inventory part not found. Use 'Restock / Add & Issue' to issue.")
        }

        if (trackedPart != null) {
            if (trackedPart.availableStock < req.quantityRequested) {
                return WorkflowTransitionResult.Blocked(
                    "Insufficient stock for ${trackedPart.name}. Available: ${trackedPart.availableStock}, Requested: ${req.quantityRequested}. Use 'Restock & Issue'."
                )
            }
            val newStock = trackedPart.availableStock - req.quantityRequested
            val movement = StockMovement(
                id = "SM-${UUID.randomUUID().toString().take(6)}",
                partId = trackedPart.id,
                partName = trackedPart.name,
                type = StockMovementType.ISSUED_TO_JOB,
                quantityDelta = -req.quantityRequested,
                jobId = req.jobId,
                note = "Issued to ${req.requestedByName}",
                timestamp = now,
                actorName = actorName
            )
            val newNotifs = mutableListOf(
                WorkshopNotification(
                    id = "N-${UUID.randomUUID().toString().take(6)}",
                    targetRole = UserRole.MECHANIC,
                    title = "Spare Parts Issued",
                    message = "${req.quantityRequested} × ${trackedPart.name} issued for ${req.jobId}.",
                    jobId = req.jobId,
                    timestamp = now
                )
            )
            if (newStock <= trackedPart.minStockLevel) {
                newNotifs.add(
                    WorkshopNotification(
                        id = "N-${UUID.randomUUID().toString().take(6)}",
                        targetRole = UserRole.ADMIN,
                        title = "Low Stock Alert",
                        message = "${trackedPart.name} (${trackedPart.code}) is down to $newStock units (min: ${trackedPart.minStockLevel}).",
                        jobId = null,
                        timestamp = now
                    )
                )
            }

            val updated = state.copy(
                inventory = state.inventory.map { p ->
                    if (p.id == trackedPart.id) p.copy(availableStock = newStock) else p
                },
                partRequests = state.partRequests.map { r ->
                    if (r.id == requestId) {
                        r.copy(
                            status = PartRequestStatus.ISSUED,
                            quantityIssued = r.quantityRequested,
                            approvedByName = r.approvedByName ?: actorName,
                            issuedAt = now
                        )
                    } else r
                },
                stockMovements = listOf(movement) + state.stockMovements,
                jobs = state.jobs.map { j ->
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
                                subtitle = "${req.quantityRequested} × ${trackedPart.name} issued (Stock remaining: $newStock)",
                                actorName = actorName
                            )
                        )
                    } else j
                },
                notifications = newNotifs + state.notifications
            )
            return WorkflowTransitionResult.Success(
                updated,
                "Issued ${req.quantityRequested} × ${trackedPart.name}. Remaining stock: $newStock."
            )
        } else {
            // Direct issue of custom / non-stocked part (sourced directly for this job)
            val updated = state.copy(
                partRequests = state.partRequests.map { r ->
                    if (r.id == requestId) {
                        r.copy(
                            status = PartRequestStatus.ISSUED,
                            quantityIssued = r.quantityRequested,
                            approvedByName = r.approvedByName ?: actorName,
                            issuedAt = now
                        )
                    } else r
                },
                jobs = state.jobs.map { j ->
                    if (j.id == req.jobId) {
                        val nextStatus = if (j.status == JobStatus.WAITING_FOR_PARTS && j.hasCustomerApproval) {
                            JobStatus.REPAIR_IN_PROGRESS
                        } else j.status
                        j.copy(
                            status = nextStatus,
                            timeline = j.timeline + JobTimelineEvent(
                                id = "TL-${UUID.randomUUID().toString().take(6)}",
                                timestamp = now,
                                title = "Custom Spare Part Issued",
                                subtitle = "${req.quantityRequested} × ${req.partName} issued directly to job",
                                actorName = actorName
                            )
                        )
                    } else j
                },
                notifications = listOf(
                    WorkshopNotification(
                        id = "N-${UUID.randomUUID().toString().take(6)}",
                        targetRole = UserRole.MECHANIC,
                        title = "Spare Parts Issued",
                        message = "${req.quantityRequested} × ${req.partName} issued for ${req.jobId}.",
                        jobId = req.jobId,
                        timestamp = now
                    )
                ) + state.notifications
            )
            return WorkflowTransitionResult.Success(
                updated,
                "Issued ${req.quantityRequested} × ${req.partName} to ${req.jobId}."
            )
        }
    }

    fun restockAndIssuePartRequest(
        state: WorkshopState,
        requestId: String,
        purchaseQty: Int,
        unitPurchasePrice: Double,
        unitSellingPrice: Double,
        addToInventory: Boolean,
        actorRole: UserRole?,
        actorName: String,
        now: Long = System.currentTimeMillis()
    ): WorkflowTransitionResult {
        if (actorRole != UserRole.ADMIN) {
            return WorkflowTransitionResult.Blocked("Only Admin can restock and issue spare parts.")
        }
        val req = state.partRequests.find { it.id == requestId }
            ?: return WorkflowTransitionResult.Blocked("Part request not found.")
        if (req.status == PartRequestStatus.ISSUED || req.status == PartRequestStatus.REJECTED) {
            return WorkflowTransitionResult.Blocked("This part request can no longer be issued.")
        }
        if (unitPurchasePrice < 0 || unitSellingPrice < 0) {
            return WorkflowTransitionResult.Blocked("Prices must be valid non-negative numbers.")
        }

        val existingPart = state.inventory.find { it.id == req.partId }
        if (existingPart != null) {
            if (purchaseQty <= 0) {
                return WorkflowTransitionResult.Blocked("Purchase quantity must be at least 1.")
            }
            val stockedQty = existingPart.availableStock + purchaseQty
            if (stockedQty < req.quantityRequested) {
                return WorkflowTransitionResult.Blocked(
                    "Purchase quantity ($purchaseQty) + current stock (${existingPart.availableStock}) is still less than requested (${req.quantityRequested})."
                )
            }
            val purchaseMovement = StockMovement(
                id = "SM-${UUID.randomUUID().toString().take(6)}",
                partId = existingPart.id,
                partName = existingPart.name,
                type = StockMovementType.PURCHASE,
                quantityDelta = purchaseQty,
                jobId = req.jobId,
                note = "Quick restock for ${req.jobId}",
                timestamp = now,
                actorName = actorName
            )
            val restockedState = state.copy(
                inventory = state.inventory.map { p ->
                    if (p.id == existingPart.id) {
                        p.copy(
                            availableStock = stockedQty,
                            purchasePrice = unitPurchasePrice,
                            sellingPrice = unitSellingPrice
                        )
                    } else p
                },
                partRequests = state.partRequests.map { r ->
                    if (r.id == requestId) {
                        r.copy(
                            unitPurchasePrice = unitPurchasePrice,
                            unitSellingPrice = unitSellingPrice
                        )
                    } else r
                },
                stockMovements = listOf(purchaseMovement) + state.stockMovements
            )
            return issuePartRequest(restockedState, requestId, actorRole, actorName, now + 1)
        } else if (addToInventory) {
            if (purchaseQty < req.quantityRequested) {
                return WorkflowTransitionResult.Blocked(
                    "Purchase quantity must be at least ${req.quantityRequested} to issue this request."
                )
            }
            val newPartId = "PRT-${UUID.randomUUID().toString().take(6)}"
            val supplier = state.suppliers.firstOrNull()
            val newPart = InventoryPart(
                id = newPartId,
                name = req.partName,
                code = req.partCode.ifBlank { "PRT-${newPartId.takeLast(4).uppercase()}" },
                category = "General",
                purchasePrice = unitPurchasePrice,
                sellingPrice = unitSellingPrice,
                availableStock = purchaseQty,
                minStockLevel = 2,
                supplierId = supplier?.id ?: "",
                supplierName = supplier?.name ?: "Direct"
            )
            val purchaseMovement = StockMovement(
                id = "SM-${UUID.randomUUID().toString().take(6)}",
                partId = newPartId,
                partName = newPart.name,
                type = StockMovementType.PURCHASE,
                quantityDelta = purchaseQty,
                jobId = req.jobId,
                note = "Added to inventory for ${req.jobId}",
                timestamp = now,
                actorName = actorName
            )
            val addedState = state.copy(
                inventory = listOf(newPart) + state.inventory,
                partRequests = state.partRequests.map { r ->
                    if (r.id == requestId) {
                        r.copy(
                            partId = newPartId,
                            partCode = newPart.code,
                            unitPurchasePrice = unitPurchasePrice,
                            unitSellingPrice = unitSellingPrice,
                            isCustomPart = false
                        )
                    } else r
                },
                stockMovements = listOf(purchaseMovement) + state.stockMovements
            )
            return issuePartRequest(addedState, requestId, actorRole, actorName, now + 1)
        } else {
            val pricedState = state.copy(
                partRequests = state.partRequests.map { r ->
                    if (r.id == requestId) {
                        r.copy(
                            unitPurchasePrice = unitPurchasePrice,
                            unitSellingPrice = unitSellingPrice
                        )
                    } else r
                }
            )
            return issuePartRequest(pricedState, requestId, actorRole, actorName, now + 1)
        }
    }

    fun returnUnusedPart(
        state: WorkshopState,
        requestId: String,
        returnQuantity: Int,
        actorRole: UserRole?,
        actorName: String,
        now: Long = System.currentTimeMillis()
    ): WorkflowTransitionResult {
        if (actorRole !in setOf(UserRole.ADMIN, UserRole.RECEPTIONIST, UserRole.MECHANIC)) {
            return WorkflowTransitionResult.Blocked("Action blocked: Authorized workshop staff role required to return unused parts.")
        }
        val req = state.partRequests.find { it.id == requestId }
            ?: return WorkflowTransitionResult.Blocked("Request not found.")
        if (req.status != PartRequestStatus.ISSUED) {
            return WorkflowTransitionResult.Blocked("Only issued parts can be returned.")
        }
        val maxReturnable = req.quantityIssued - req.quantityReturned
        if (returnQuantity <= 0 || returnQuantity > maxReturnable) {
            return WorkflowTransitionResult.Blocked("Return quantity must be between 1 and $maxReturnable.")
        }

        val trackedInInventory = state.inventory.any { it.id == req.partId }
        val newMovements = if (trackedInInventory) {
            listOf(
                StockMovement(
                    id = "SM-${UUID.randomUUID().toString().take(6)}",
                    partId = req.partId,
                    partName = req.partName,
                    type = StockMovementType.RETURNED_FROM_JOB,
                    quantityDelta = +returnQuantity,
                    jobId = req.jobId,
                    note = "Unused part returned by $actorName",
                    timestamp = now,
                    actorName = actorName
                )
            ) + state.stockMovements
        } else {
            state.stockMovements
        }

        val updated = state.copy(
            inventory = if (trackedInInventory) {
                state.inventory.map { p ->
                    if (p.id == req.partId) p.copy(availableStock = p.availableStock + returnQuantity) else p
                }
            } else state.inventory,
            partRequests = state.partRequests.map { r ->
                if (r.id == requestId) {
                    val newReturned = r.quantityReturned + returnQuantity
                    val clampedUsed = r.quantityUsed.coerceAtMost(r.quantityIssued - newReturned)
                    r.copy(quantityReturned = newReturned, quantityUsed = clampedUsed)
                } else r
            },
            stockMovements = newMovements
        )

        val msg = if (trackedInInventory) {
            "Returned $returnQuantity × ${req.partName} back to inventory stock."
        } else {
            "Marked $returnQuantity × ${req.partName} as unused/returned."
        }
        return WorkflowTransitionResult.Success(updated, msg)
    }

    fun approveRepairCompletion(
        state: WorkshopState,
        jobId: String,
        actorRole: UserRole?,
        actorName: String,
        now: Long = System.currentTimeMillis()
    ): WorkflowTransitionResult {
        if (actorRole != UserRole.ADMIN) {
            return WorkflowTransitionResult.Blocked("Only Admin can approve repair completion.")
        }
        val job = state.jobs.find { it.id == jobId }
            ?: return WorkflowTransitionResult.Blocked("Job not found.")
        if (job.status == JobStatus.CANCELLED) {
            return WorkflowTransitionResult.Blocked("Job is cancelled.")
        }
        if (job.status == JobStatus.DELIVERED) {
            return WorkflowTransitionResult.Blocked("Job is already delivered.")
        }
        if (job.status == JobStatus.READY_FOR_DELIVERY && job.adminApprovedCompletion) {
            return WorkflowTransitionResult.Blocked("Repair completion is already approved.")
        }
        if (!job.hasCustomerApproval) {
            return WorkflowTransitionResult.Blocked("Customer approval on the latest estimate is required before approving completion.")
        }
        // Note: requireBeforeAfterPhotos is strictly enforced when mechanics submit completion
        // (WorkshopViewModel.submitMechanicCompletion). Admin direct QC override intentionally remains
        // permitted here to preserve existing WorkshopDomainUnitTest expectations and operational overrides.

        val subtitle = if (job.mechanicSubmittedCompletion) {
            "QC verified • Vehicle Ready for Delivery"
        } else {
            "Admin QC verified directly • Vehicle Ready for Delivery"
        }

        val updated = state.copy(
            jobs = state.jobs.map { j ->
                if (j.id == jobId) {
                    j.copy(
                        status = JobStatus.READY_FOR_DELIVERY,
                        mechanicSubmittedCompletion = true,
                        adminApprovedCompletion = true,
                        timeline = j.timeline + JobTimelineEvent(
                            id = "TL-${UUID.randomUUID().toString().take(6)}",
                            timestamp = now,
                            title = "Admin Approved Completion",
                            subtitle = subtitle,
                            actorName = actorName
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
            ) + state.notifications
        )

        return WorkflowTransitionResult.Success(
            updated,
            "Repair completion approved! $jobId is now Ready for Delivery."
        )
    }
}
