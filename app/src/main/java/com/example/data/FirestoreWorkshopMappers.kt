package com.example.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

/**
 * Native Firestore Map/List serialization and deserialization for all PushpaRaj Automobiles entities.
 * Every key strictly mirrors /firestore.rules and /firebase-blueprint.json (no JSON stringification,
 * no "is"-prefix boolean keys, null optional values stripped via filterValues).
 */
object FirestoreWorkshopMappers {

    // --- Safe primitive extractors ---

    private fun Map<*, *>.str(key: String, default: String = ""): String =
        (this[key] as? String) ?: default

    private fun Map<*, *>.strOrNull(key: String): String? =
        (this[key] as? String)?.takeIf { it.isNotEmpty() }

    private fun Map<*, *>.intVal(key: String, default: Int = 0): Int =
        (this[key] as? Number)?.toInt() ?: default

    private fun Map<*, *>.longVal(key: String, default: Long = 0L): Long =
        (this[key] as? Number)?.toLong() ?: default

    private fun Map<*, *>.longOrNull(key: String): Long? =
        (this[key] as? Number)?.toLong()

    private fun Map<*, *>.doubleVal(key: String, default: Double = 0.0): Double =
        (this[key] as? Number)?.toDouble() ?: default

    private fun Map<*, *>.doubleOrNull(key: String): Double? =
        (this[key] as? Number)?.toDouble()

    private fun Map<*, *>.boolVal(key: String, default: Boolean = false): Boolean =
        (this[key] as? Boolean) ?: default

    private fun Map<*, *>.mapList(key: String): List<Map<*, *>> =
        (this[key] as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == raw } ?: default

    // --- Workshop Settings / Staff / Suppliers ---

    fun settingsToMap(settings: WorkshopSettings, nextJobSeq: Int, nextInvoiceSeq: Int): Map<String, Any> = mapOf(
        "workshopName" to settings.workshopName,
        "workshopAddress" to settings.workshopAddress,
        "contactNumber" to settings.contactNumber,
        "gstin" to settings.gstin,
        "gstEnabled" to settings.gstEnabled,
        "defaultGstPercent" to settings.defaultGstPercent,
        "defaultGstType" to settings.defaultGstType.name,
        "extraCostTolerancePercent" to settings.extraCostTolerancePercent,
        "nextJobSequence" to nextJobSeq,
        "nextInvoiceSequence" to nextInvoiceSeq
    )

    fun mapToSettings(map: Map<*, *>?): Triple<WorkshopSettings, Int, Int> {
        if (map == null) return Triple(WorkshopSettings(), 101, 1)
        val settings = WorkshopSettings(
            workshopName = map.str("workshopName", "PushpaRaj Automobiles"),
            workshopAddress = map.str("workshopAddress", "Plot 42, Jubilee Hills Road, Hyderabad, Telangana 500033"),
            contactNumber = map.str("contactNumber", "+91 98480 12345"),
            gstin = map.str("gstin", "36AABCA4821M1Z5"),
            gstEnabled = map.boolVal("gstEnabled", true),
            defaultGstPercent = map.doubleVal("defaultGstPercent", 18.0),
            defaultGstType = enumOrDefault(map.strOrNull("defaultGstType"), GstType.CGST_SGST),
            extraCostTolerancePercent = map.doubleVal("extraCostTolerancePercent", 10.0)
        )
        return Triple(
            settings,
            map.intVal("nextJobSequence", 101),
            map.intVal("nextInvoiceSequence", 1)
        )
    }

    fun staffToMap(staff: StaffAccount): Map<String, Any> = mapOf(
        "id" to staff.id,
        "name" to staff.name,
        "role" to staff.role.name,
        "pin" to staff.pin,
        "phone" to staff.phone,
        "active" to staff.active
    )

    fun mapToStaff(map: Map<*, *>): StaffAccount = StaffAccount(
        id = map.str("id"),
        name = map.str("name", "Staff"),
        role = enumOrDefault(map.strOrNull("role"), UserRole.MECHANIC),
        pin = map.str("pin", "3456"),
        phone = map.str("phone"),
        active = map.boolVal("active", true)
    )

    fun supplierToMap(supplier: Supplier): Map<String, Any> = mapOf(
        "id" to supplier.id,
        "name" to supplier.name,
        "phone" to supplier.phone,
        "city" to supplier.city
    )

    fun mapToSupplier(map: Map<*, *>): Supplier = Supplier(
        id = map.str("id"),
        name = map.str("name"),
        phone = map.str("phone"),
        city = map.str("city")
    )

    // --- Customer ---

    fun customerCreateMap(customer: Customer, ownerId: String, memberUids: List<String>): Map<String, Any> = mapOf(
        "ownerId" to ownerId,
        "memberUids" to memberUids,
        "name" to customer.name.take(120).ifBlank { "Customer" },
        "phone" to customer.phone.take(32),
        "createdAtMillis" to customer.createdAt,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun customerUpdateMap(customer: Customer, memberUids: List<String>): Map<String, Any> = mapOf(
        "name" to customer.name.take(120).ifBlank { "Customer" },
        "phone" to customer.phone.take(32),
        "memberUids" to memberUids,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun docToCustomer(doc: DocumentSnapshot): Customer? {
        val data = doc.data ?: return null
        return Customer(
            id = doc.id,
            name = data.str("name"),
            phone = data.str("phone"),
            createdAt = data.longVal("createdAtMillis", System.currentTimeMillis())
        )
    }

    // --- Vehicle ---

    fun vehicleCreateMap(vehicle: Vehicle, ownerId: String, memberUids: List<String>): Map<String, Any> = mapOf(
        "ownerId" to ownerId,
        "memberUids" to memberUids,
        "customerId" to vehicle.customerId,
        "registrationNumber" to vehicle.registrationNumber.take(40).ifBlank { "UNKNOWN" },
        "model" to vehicle.model.take(80).ifBlank { "Vehicle" },
        "brand" to vehicle.brand.take(60),
        "fuelType" to vehicle.fuelType.take(32),
        "color" to vehicle.color.take(40),
        "odometer" to vehicle.odometer.take(32),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun vehicleUpdateMap(vehicle: Vehicle, memberUids: List<String>): Map<String, Any> = mapOf(
        "registrationNumber" to vehicle.registrationNumber.take(40).ifBlank { "UNKNOWN" },
        "model" to vehicle.model.take(80).ifBlank { "Vehicle" },
        "brand" to vehicle.brand.take(60),
        "fuelType" to vehicle.fuelType.take(32),
        "color" to vehicle.color.take(40),
        "odometer" to vehicle.odometer.take(32),
        "memberUids" to memberUids,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun docToVehicle(doc: DocumentSnapshot): Vehicle? {
        val data = doc.data ?: return null
        return Vehicle(
            id = doc.id,
            customerId = data.str("customerId"),
            registrationNumber = data.str("registrationNumber"),
            model = data.str("model"),
            brand = data.str("brand"),
            fuelType = data.str("fuelType"),
            color = data.str("color"),
            odometer = data.str("odometer")
        )
    }

    // --- Nested Job/Invoice Item Mappers ---

    private fun photoToMap(p: JobPhoto): Map<String, Any> = mapOf(
        "id" to p.id,
        "category" to p.category.name,
        "uri" to p.uri,
        "uploadedBy" to p.uploadedBy,
        "uploadedAt" to p.uploadedAt,
        "caption" to p.caption
    )

    private fun mapToPhoto(m: Map<*, *>): JobPhoto = JobPhoto(
        id = m.str("id"),
        category = enumOrDefault(m.strOrNull("category"), PhotoCategory.VEHICLE_EXTERIOR),
        uri = m.str("uri"),
        uploadedBy = m.str("uploadedBy"),
        uploadedAt = m.longVal("uploadedAt"),
        caption = m.str("caption")
    )

    private fun labourToMap(l: LabourItem): Map<String, Any> = mapOf(
        "id" to l.id,
        "description" to l.description,
        "quantity" to l.quantity,
        "unitPrice" to l.unitPrice,
        "taxApplicable" to l.taxApplicable
    )

    private fun mapToLabour(m: Map<*, *>): LabourItem = LabourItem(
        id = m.str("id"),
        description = m.str("description"),
        quantity = m.doubleVal("quantity", 1.0),
        unitPrice = m.doubleVal("unitPrice"),
        taxApplicable = m.boolVal("taxApplicable", true)
    )

    private fun estimatePartToMap(p: EstimatePartItem): Map<String, Any> = buildMap {
        put("id", p.id)
        p.partId?.let { put("partId", it) }
        put("partName", p.partName)
        put("quantity", p.quantity)
        put("unitSellingPrice", p.unitSellingPrice)
        put("unitPurchasePrice", p.unitPurchasePrice)
        put("taxApplicable", p.taxApplicable)
    }

    private fun mapToEstimatePart(m: Map<*, *>): EstimatePartItem = EstimatePartItem(
        id = m.str("id"),
        partId = m.strOrNull("partId"),
        partName = m.str("partName"),
        quantity = m.intVal("quantity", 1),
        unitSellingPrice = m.doubleVal("unitSellingPrice"),
        unitPurchasePrice = m.doubleVal("unitPurchasePrice"),
        taxApplicable = m.boolVal("taxApplicable", true)
    )

    private fun estimateToMap(e: EstimateRevision): Map<String, Any> = buildMap {
        put("id", e.id)
        put("versionNumber", e.versionNumber)
        put("labourItems", e.labourItems.map(::labourToMap))
        put("partItems", e.partItems.map(::estimatePartToMap))
        put("additionalCharges", e.additionalCharges)
        put("additionalChargesTaxable", e.additionalChargesTaxable)
        put("gstEnabled", e.gstEnabled)
        put("gstType", e.gstType.name)
        put("gstPercent", e.gstPercent)
        put("taxableAmount", e.taxableAmount)
        put("cgstAmount", e.cgstAmount)
        put("sgstAmount", e.sgstAmount)
        put("igstAmount", e.igstAmount)
        put("totalAmount", e.totalAmount)
        put("approvalStatus", e.approvalStatus.name)
        e.approvedAmount?.let { put("approvedAmount", it) }
        e.recordedByStaffName?.let { put("recordedByStaffName", it) }
        e.recordedAt?.let { put("recordedAt", it) }
        put("customerNotes", e.customerNotes)
        put("createdByName", e.createdByName)
        put("createdAt", e.createdAt)
        put("revisionReason", e.revisionReason)
    }

    private fun mapToEstimate(m: Map<*, *>): EstimateRevision = EstimateRevision(
        id = m.str("id"),
        versionNumber = m.intVal("versionNumber", 1),
        labourItems = m.mapList("labourItems").map(::mapToLabour),
        partItems = m.mapList("partItems").map(::mapToEstimatePart),
        additionalCharges = m.doubleVal("additionalCharges"),
        additionalChargesTaxable = m.boolVal("additionalChargesTaxable", true),
        gstEnabled = m.boolVal("gstEnabled", true),
        gstType = enumOrDefault(m.strOrNull("gstType"), GstType.CGST_SGST),
        gstPercent = m.doubleVal("gstPercent", 18.0),
        taxableAmount = m.doubleVal("taxableAmount"),
        cgstAmount = m.doubleVal("cgstAmount"),
        sgstAmount = m.doubleVal("sgstAmount"),
        igstAmount = m.doubleVal("igstAmount"),
        totalAmount = m.doubleVal("totalAmount"),
        approvalStatus = enumOrDefault(m.strOrNull("approvalStatus"), ApprovalStatus.PENDING),
        approvedAmount = m.doubleOrNull("approvedAmount"),
        recordedByStaffName = m.strOrNull("recordedByStaffName"),
        recordedAt = m.longOrNull("recordedAt"),
        customerNotes = m.str("customerNotes"),
        createdByName = m.str("createdByName"),
        createdAt = m.longVal("createdAt"),
        revisionReason = m.str("revisionReason")
    )

    private fun timelineToMap(t: JobTimelineEvent): Map<String, Any> = mapOf(
        "id" to t.id,
        "timestamp" to t.timestamp,
        "title" to t.title,
        "subtitle" to t.subtitle,
        "actorName" to t.actorName
    )

    private fun mapToTimeline(m: Map<*, *>): JobTimelineEvent = JobTimelineEvent(
        id = m.str("id"),
        timestamp = m.longVal("timestamp"),
        title = m.str("title"),
        subtitle = m.str("subtitle"),
        actorName = m.str("actorName")
    )

    private fun paymentToMap(p: PaymentEntry): Map<String, Any> = mapOf(
        "id" to p.id,
        "amount" to p.amount,
        "method" to p.method.name,
        "dateMillis" to p.dateMillis,
        "recordedByName" to p.recordedByName,
        "referenceNote" to p.referenceNote,
        "advance" to p.isAdvance
    )

    private fun mapToPayment(m: Map<*, *>): PaymentEntry = PaymentEntry(
        id = m.str("id"),
        amount = m.doubleVal("amount"),
        method = enumOrDefault(m.strOrNull("method"), PaymentMethod.CASH),
        dateMillis = m.longVal("dateMillis"),
        recordedByName = m.str("recordedByName"),
        referenceNote = m.str("referenceNote"),
        isAdvance = m.boolVal("advance", m.boolVal("isAdvance", false))
    )

    // --- Job ---

    fun jobCreateMap(job: Job, ownerId: String, memberUids: List<String>): Map<String, Any> = buildMap {
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("customerId", job.customerId)
        put("vehicleId", job.vehicleId)
        put("createdAtMillis", job.createdAt)
        put("status", job.status.name)
        job.assignedMechanicId?.takeIf { it.isNotBlank() }?.let { put("assignedMechanicId", it) }
        put("complaintNotes", job.complaintNotes.take(2000))
        put("inspectionNotes", job.inspectionNotes.take(2000))
        put("requireBeforeAfterPhotos", job.requireBeforeAfterPhotos)
        put("mechanicSubmittedCompletion", job.mechanicSubmittedCompletion)
        put("adminApprovedCompletion", job.adminApprovedCompletion)
        put("photos", job.photos.take(40).map(::photoToMap))
        put("estimates", job.estimates.take(20).map(::estimateToMap))
        put("timeline", job.timeline.takeLast(150).map(::timelineToMap))
        job.cancellationReason?.takeIf { it.isNotBlank() }?.let { put("cancellationReason", it.take(500)) }
        job.cancelledByName?.takeIf { it.isNotBlank() }?.let { put("cancelledByName", it.take(100)) }
        job.cancelledAt?.let { put("cancelledAt", it) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun jobUpdateMap(job: Job, memberUids: List<String>): Map<String, Any> = buildMap {
        put("status", job.status.name)
        job.assignedMechanicId?.takeIf { it.isNotBlank() }?.let { put("assignedMechanicId", it) }
        put("complaintNotes", job.complaintNotes.take(2000))
        put("inspectionNotes", job.inspectionNotes.take(2000))
        put("requireBeforeAfterPhotos", job.requireBeforeAfterPhotos)
        put("mechanicSubmittedCompletion", job.mechanicSubmittedCompletion)
        put("adminApprovedCompletion", job.adminApprovedCompletion)
        put("photos", job.photos.take(40).map(::photoToMap))
        put("estimates", job.estimates.take(20).map(::estimateToMap))
        put("timeline", job.timeline.takeLast(150).map(::timelineToMap))
        job.cancellationReason?.takeIf { it.isNotBlank() }?.let { put("cancellationReason", it.take(500)) }
        job.cancelledByName?.takeIf { it.isNotBlank() }?.let { put("cancelledByName", it.take(100)) }
        job.cancelledAt?.let { put("cancelledAt", it) }
        put("memberUids", memberUids)
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun docToJob(doc: DocumentSnapshot): Job? {
        val data = doc.data ?: return null
        return Job(
            id = doc.id,
            customerId = data.str("customerId"),
            vehicleId = data.str("vehicleId"),
            createdAt = data.longVal("createdAtMillis", System.currentTimeMillis()),
            status = enumOrDefault(data.strOrNull("status"), JobStatus.ASSIGNED),
            assignedMechanicId = data.strOrNull("assignedMechanicId"),
            complaintNotes = data.str("complaintNotes"),
            inspectionNotes = data.str("inspectionNotes"),
            requireBeforeAfterPhotos = data.boolVal("requireBeforeAfterPhotos", true),
            mechanicSubmittedCompletion = data.boolVal("mechanicSubmittedCompletion", false),
            adminApprovedCompletion = data.boolVal("adminApprovedCompletion", false),
            photos = data.mapList("photos").map(::mapToPhoto),
            estimates = data.mapList("estimates").map(::mapToEstimate),
            timeline = data.mapList("timeline").map(::mapToTimeline),
            cancellationReason = data.strOrNull("cancellationReason"),
            cancelledByName = data.strOrNull("cancelledByName"),
            cancelledAt = data.longOrNull("cancelledAt")
        )
    }

    // --- InventoryPart ---

    fun inventoryCreateMap(part: InventoryPart, ownerId: String, memberUids: List<String>): Map<String, Any> = mapOf(
        "ownerId" to ownerId,
        "memberUids" to memberUids,
        "name" to part.name.take(120).ifBlank { "Part" },
        "code" to part.code.take(48).ifBlank { "PART" },
        "category" to part.category.take(60).ifBlank { "General" },
        "purchasePrice" to part.purchasePrice.coerceAtLeast(0.0),
        "sellingPrice" to part.sellingPrice.coerceAtLeast(0.0),
        "availableStock" to part.availableStock.coerceAtLeast(0),
        "minStockLevel" to part.minStockLevel.coerceAtLeast(0),
        "supplierId" to part.supplierId.take(128),
        "supplierName" to part.supplierName.take(120),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun inventoryUpdateMap(part: InventoryPart, memberUids: List<String>): Map<String, Any> = mapOf(
        "name" to part.name.take(120).ifBlank { "Part" },
        "code" to part.code.take(48).ifBlank { "PART" },
        "category" to part.category.take(60).ifBlank { "General" },
        "purchasePrice" to part.purchasePrice.coerceAtLeast(0.0),
        "sellingPrice" to part.sellingPrice.coerceAtLeast(0.0),
        "availableStock" to part.availableStock.coerceAtLeast(0),
        "minStockLevel" to part.minStockLevel.coerceAtLeast(0),
        "supplierId" to part.supplierId.take(128),
        "supplierName" to part.supplierName.take(120),
        "memberUids" to memberUids,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun docToInventoryPart(doc: DocumentSnapshot): InventoryPart? {
        val data = doc.data ?: return null
        return InventoryPart(
            id = doc.id,
            name = data.str("name"),
            code = data.str("code"),
            category = data.str("category", "General"),
            purchasePrice = data.doubleVal("purchasePrice"),
            sellingPrice = data.doubleVal("sellingPrice"),
            availableStock = data.intVal("availableStock"),
            minStockLevel = data.intVal("minStockLevel"),
            supplierId = data.str("supplierId"),
            supplierName = data.str("supplierName")
        )
    }

    // --- PartRequest (uses "customPart" to avoid Firestore "is"-prefix trap) ---

    fun partRequestCreateMap(req: PartRequest, ownerId: String, memberUids: List<String>): Map<String, Any> = buildMap {
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("jobId", req.jobId)
        put("partId", req.partId)
        put("partName", req.partName.take(120).ifBlank { "Part" })
        put("partCode", req.partCode.take(48).ifBlank { "CUSTOM" })
        put("quantityRequested", req.quantityRequested.coerceAtLeast(1))
        put("quantityIssued", req.quantityIssued.coerceAtLeast(0))
        put("quantityUsed", req.quantityUsed.coerceAtLeast(0))
        put("quantityReturned", req.quantityReturned.coerceAtLeast(0))
        put("unitSellingPrice", req.unitSellingPrice.coerceAtLeast(0.0))
        put("unitPurchasePrice", req.unitPurchasePrice.coerceAtLeast(0.0))
        put("status", req.status.name)
        put("requestedByName", req.requestedByName.take(100).ifBlank { "Staff" })
        put("requestedAt", req.requestedAt)
        req.approvedByName?.takeIf { it.isNotBlank() }?.let { put("approvedByName", it.take(100)) }
        req.issuedAt?.let { put("issuedAt", it) }
        put("notes", req.notes.take(500))
        put("customPart", req.isCustomPart)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun partRequestUpdateMap(req: PartRequest, memberUids: List<String>): Map<String, Any> = buildMap {
        put("partId", req.partId)
        put("partCode", req.partCode.take(48).ifBlank { "CUSTOM" })
        put("quantityIssued", req.quantityIssued.coerceAtLeast(0))
        put("quantityUsed", req.quantityUsed.coerceAtLeast(0))
        put("quantityReturned", req.quantityReturned.coerceAtLeast(0))
        put("unitSellingPrice", req.unitSellingPrice.coerceAtLeast(0.0))
        put("unitPurchasePrice", req.unitPurchasePrice.coerceAtLeast(0.0))
        put("status", req.status.name)
        req.approvedByName?.takeIf { it.isNotBlank() }?.let { put("approvedByName", it.take(100)) }
        req.issuedAt?.let { put("issuedAt", it) }
        put("notes", req.notes.take(500))
        put("customPart", req.isCustomPart)
        put("memberUids", memberUids)
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun docToPartRequest(doc: DocumentSnapshot): PartRequest? {
        val data = doc.data ?: return null
        return PartRequest(
            id = doc.id,
            jobId = data.str("jobId"),
            partId = data.str("partId"),
            partName = data.str("partName"),
            partCode = data.str("partCode"),
            quantityRequested = data.intVal("quantityRequested", 1),
            quantityIssued = data.intVal("quantityIssued"),
            quantityUsed = data.intVal("quantityUsed"),
            quantityReturned = data.intVal("quantityReturned"),
            unitSellingPrice = data.doubleVal("unitSellingPrice"),
            unitPurchasePrice = data.doubleVal("unitPurchasePrice"),
            status = enumOrDefault(data.strOrNull("status"), PartRequestStatus.REQUESTED),
            requestedByName = data.str("requestedByName", "Staff"),
            requestedAt = data.longVal("requestedAt"),
            approvedByName = data.strOrNull("approvedByName"),
            issuedAt = data.longOrNull("issuedAt"),
            notes = data.str("notes"),
            isCustomPart = data.boolVal("customPart", false)
        )
    }

    // --- StockMovement ---

    fun stockMovementCreateMap(m: StockMovement, ownerId: String, memberUids: List<String>): Map<String, Any> = buildMap {
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("partId", m.partId)
        put("partName", m.partName.take(120).ifBlank { "Part" })
        put("type", m.type.name)
        put("quantityDelta", m.quantityDelta)
        m.jobId?.takeIf { it.isNotBlank() }?.let { put("jobId", it.take(128)) }
        put("note", m.note.take(500))
        put("timestamp", m.timestamp)
        put("actorName", m.actorName.take(100).ifBlank { "Staff" })
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun docToStockMovement(doc: DocumentSnapshot): StockMovement? {
        val data = doc.data ?: return null
        return StockMovement(
            id = doc.id,
            partId = data.str("partId"),
            partName = data.str("partName"),
            type = enumOrDefault(data.strOrNull("type"), StockMovementType.ADJUSTMENT),
            quantityDelta = data.intVal("quantityDelta"),
            jobId = data.strOrNull("jobId"),
            note = data.str("note"),
            timestamp = data.longVal("timestamp"),
            actorName = data.str("actorName", "Staff")
        )
    }

    // --- Invoice ---

    fun invoiceCreateMap(
        inv: Invoice,
        customerId: String,
        vehicleId: String,
        ownerId: String,
        memberUids: List<String>
    ): Map<String, Any> = mapOf(
        "ownerId" to ownerId,
        "memberUids" to memberUids,
        "jobId" to inv.jobId,
        "customerId" to customerId.ifBlank { "UNKNOWN" },
        "vehicleId" to vehicleId.ifBlank { "UNKNOWN" },
        "createdAtMillis" to inv.createdAt,
        "labourItems" to inv.labourItems.take(50).map(::labourToMap),
        "partItems" to inv.partItems.take(50).map(::estimatePartToMap),
        "additionalCharges" to inv.additionalCharges.coerceAtLeast(0.0),
        "additionalChargesTaxable" to inv.additionalChargesTaxable,
        "discount" to inv.discount.coerceAtLeast(0.0),
        "gstEnabled" to inv.gstEnabled,
        "gstType" to inv.gstType.name,
        "gstPercent" to inv.gstPercent.coerceIn(0.0, 100.0),
        "taxableAmount" to inv.taxableAmount.coerceAtLeast(0.0),
        "cgstAmount" to inv.cgstAmount.coerceAtLeast(0.0),
        "sgstAmount" to inv.sgstAmount.coerceAtLeast(0.0),
        "igstAmount" to inv.igstAmount.coerceAtLeast(0.0),
        "grandTotal" to inv.grandTotal.coerceAtLeast(0.0),
        "payments" to inv.payments.take(50).map(::paymentToMap),
        "paymentStatus" to inv.paymentStatus.name,
        "notes" to inv.notes.take(500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun invoiceUpdateMap(inv: Invoice, memberUids: List<String>): Map<String, Any> = mapOf(
        "labourItems" to inv.labourItems.take(50).map(::labourToMap),
        "partItems" to inv.partItems.take(50).map(::estimatePartToMap),
        "additionalCharges" to inv.additionalCharges.coerceAtLeast(0.0),
        "additionalChargesTaxable" to inv.additionalChargesTaxable,
        "discount" to inv.discount.coerceAtLeast(0.0),
        "gstEnabled" to inv.gstEnabled,
        "gstType" to inv.gstType.name,
        "gstPercent" to inv.gstPercent.coerceIn(0.0, 100.0),
        "taxableAmount" to inv.taxableAmount.coerceAtLeast(0.0),
        "cgstAmount" to inv.cgstAmount.coerceAtLeast(0.0),
        "sgstAmount" to inv.sgstAmount.coerceAtLeast(0.0),
        "igstAmount" to inv.igstAmount.coerceAtLeast(0.0),
        "grandTotal" to inv.grandTotal.coerceAtLeast(0.0),
        "payments" to inv.payments.take(50).map(::paymentToMap),
        "paymentStatus" to inv.paymentStatus.name,
        "notes" to inv.notes.take(500),
        "memberUids" to memberUids,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun docToInvoice(doc: DocumentSnapshot): Invoice? {
        val data = doc.data ?: return null
        return Invoice(
            id = doc.id,
            jobId = data.str("jobId"),
            createdAt = data.longVal("createdAtMillis", System.currentTimeMillis()),
            labourItems = data.mapList("labourItems").map(::mapToLabour),
            partItems = data.mapList("partItems").map(::mapToEstimatePart),
            additionalCharges = data.doubleVal("additionalCharges"),
            additionalChargesTaxable = data.boolVal("additionalChargesTaxable", true),
            discount = data.doubleVal("discount"),
            gstEnabled = data.boolVal("gstEnabled", true),
            gstType = enumOrDefault(data.strOrNull("gstType"), GstType.CGST_SGST),
            gstPercent = data.doubleVal("gstPercent", 18.0),
            taxableAmount = data.doubleVal("taxableAmount"),
            cgstAmount = data.doubleVal("cgstAmount"),
            sgstAmount = data.doubleVal("sgstAmount"),
            igstAmount = data.doubleVal("igstAmount"),
            grandTotal = data.doubleVal("grandTotal"),
            payments = data.mapList("payments").map(::mapToPayment),
            notes = data.str("notes")
        )
    }

    // --- Notification (uses "read" to avoid Firestore "is"-prefix trap) ---

    fun notificationCreateMap(n: WorkshopNotification, ownerId: String, memberUids: List<String>): Map<String, Any> = buildMap {
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("targetRole", n.targetRole.name)
        put("title", n.title.take(120).ifBlank { "Alert" })
        put("message", n.message.take(500).ifBlank { "Update" })
        n.jobId?.takeIf { it.isNotBlank() }?.let { put("jobId", it.take(128)) }
        put("timestamp", n.timestamp)
        put("read", n.isRead)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun notificationUpdateMap(n: WorkshopNotification, memberUids: List<String>): Map<String, Any> = mapOf(
        "read" to n.isRead,
        "memberUids" to memberUids,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun docToNotification(doc: DocumentSnapshot): WorkshopNotification? {
        val data = doc.data ?: return null
        return WorkshopNotification(
            id = doc.id,
            targetRole = enumOrDefault(data.strOrNull("targetRole"), UserRole.ADMIN),
            title = data.str("title"),
            message = data.str("message"),
            jobId = data.strOrNull("jobId"),
            timestamp = data.longVal("timestamp"),
            isRead = data.boolVal("read", false)
        )
    }
}
