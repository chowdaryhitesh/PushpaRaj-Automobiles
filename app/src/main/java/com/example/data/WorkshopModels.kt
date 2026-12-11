package com.example.data

import com.squareup.moshi.JsonClass

enum class UserRole(val displayName: String, val shortLabel: String) {
    ADMIN("Admin / Owner", "Admin"),
    RECEPTIONIST("Receptionist / Staff", "Receptionist"),
    MECHANIC("Mechanic / Technician", "Mechanic")
}

@JsonClass(generateAdapter = true)
data class StaffAccount(
    val id: String,
    val name: String,
    val role: UserRole,
    val pin: String,
    val phone: String = "",
    val active: Boolean = true
)

@JsonClass(generateAdapter = true)
data class Customer(
    val id: String,
    val name: String,
    val phone: String,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class Vehicle(
    val id: String,
    val customerId: String,
    val registrationNumber: String,
    val model: String,
    val brand: String = "",
    val fuelType: String = "",
    val color: String = "",
    val odometer: String = ""
)

enum class JobStatus(val label: String, val stepIndex: Int) {
    ASSIGNED("Assigned", 0),
    INSPECTION("Inspection", 1),
    WAITING_FOR_APPROVAL("Waiting for Approval", 2),
    REPAIR_IN_PROGRESS("Repair in Progress", 3),
    WAITING_FOR_PARTS("Waiting for Parts", 4),
    REPAIR_COMPLETED("Repair Completed", 5),
    READY_FOR_DELIVERY("Ready for Delivery", 6),
    DELIVERED("Delivered", 7),
    CANCELLED("Cancelled", -1);

    companion object {
        val workflowSteps: List<JobStatus> = listOf(
            ASSIGNED,
            INSPECTION,
            WAITING_FOR_APPROVAL,
            REPAIR_IN_PROGRESS,
            WAITING_FOR_PARTS,
            REPAIR_COMPLETED,
            READY_FOR_DELIVERY,
            DELIVERED
        )
    }
}

enum class PhotoCategory(val label: String, val isRepairCategory: Boolean) {
    INSPECTION_CHECKLIST("Inspection Checklist", false),
    VEHICLE_EXTERIOR("Vehicle Exterior", false),
    DAMAGE_PHOTOS("Damage Photos", false),
    DASHBOARD_ODOMETER("Dashboard / Odometer", false),
    REPAIR_BEFORE("Repair Before", true),
    REPAIR_AFTER("Repair After", true),
    REPAIR_PROGRESS("Repair Progress", true)
}

@JsonClass(generateAdapter = true)
data class JobPhoto(
    val id: String,
    val category: PhotoCategory,
    val uri: String, // "drawable:img_..." or local file/content URI
    val uploadedBy: String,
    val uploadedAt: Long,
    val caption: String = ""
)

@JsonClass(generateAdapter = true)
data class LabourItem(
    val id: String,
    val description: String,
    val quantity: Double = 1.0,
    val unitPrice: Double,
    val taxApplicable: Boolean = true
) {
    val lineTotal: Double get() = quantity * unitPrice
}

@JsonClass(generateAdapter = true)
data class EstimatePartItem(
    val id: String,
    val partId: String? = null,
    val partName: String,
    val quantity: Int = 1,
    val unitSellingPrice: Double,
    val unitPurchasePrice: Double = 0.0,
    val taxApplicable: Boolean = true
) {
    val lineTotal: Double get() = quantity * unitSellingPrice
}

enum class ApprovalStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    REVISION_REQUESTED("Revision Requested")
}

enum class GstType(val label: String) {
    CGST_SGST("Intra-State (CGST + SGST)"),
    IGST("Inter-State (IGST)")
}

@JsonClass(generateAdapter = true)
data class EstimateRevision(
    val id: String,
    val versionNumber: Int,
    val labourItems: List<LabourItem>,
    val partItems: List<EstimatePartItem>,
    val additionalCharges: Double = 0.0,
    val additionalChargesTaxable: Boolean = true,
    val gstEnabled: Boolean = true,
    val gstType: GstType = GstType.CGST_SGST,
    val gstPercent: Double = 18.0,
    val taxableAmount: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val igstAmount: Double,
    val totalAmount: Double,
    val approvalStatus: ApprovalStatus = ApprovalStatus.PENDING,
    val approvedAmount: Double? = null,
    val recordedByStaffName: String? = null,
    val recordedAt: Long? = null,
    val customerNotes: String = "",
    val createdByName: String,
    val createdAt: Long,
    val revisionReason: String = ""
)

@JsonClass(generateAdapter = true)
data class JobTimelineEvent(
    val id: String,
    val timestamp: Long,
    val title: String,
    val subtitle: String = "",
    val actorName: String
)

@JsonClass(generateAdapter = true)
data class Job(
    val id: String,
    val customerId: String,
    val vehicleId: String,
    val createdAt: Long,
    val status: JobStatus,
    val assignedMechanicId: String? = null,
    val complaintNotes: String = "",
    val inspectionNotes: String = "",
    val requireBeforeAfterPhotos: Boolean = true,
    val mechanicSubmittedCompletion: Boolean = false,
    val adminApprovedCompletion: Boolean = false,
    val photos: List<JobPhoto> = emptyList(),
    val estimates: List<EstimateRevision> = emptyList(),
    val timeline: List<JobTimelineEvent> = emptyList(),
    val cancellationReason: String? = null,
    val cancelledByName: String? = null,
    val cancelledAt: Long? = null
) {
    val latestEstimate: EstimateRevision? get() = estimates.maxByOrNull { it.versionNumber }
    val originalApprovedEstimate: EstimateRevision?
        get() = estimates.filter { it.approvalStatus == ApprovalStatus.APPROVED }.minByOrNull { it.versionNumber }
    val latestApprovedEstimate: EstimateRevision?
        get() = estimates.filter { it.approvalStatus == ApprovalStatus.APPROVED }.maxByOrNull { it.versionNumber }
    val hasCustomerApproval: Boolean
        get() = latestEstimate?.approvalStatus == ApprovalStatus.APPROVED
}

@JsonClass(generateAdapter = true)
data class Supplier(
    val id: String,
    val name: String,
    val phone: String,
    val city: String
)

@JsonClass(generateAdapter = true)
data class InventoryPart(
    val id: String,
    val name: String,
    val code: String,
    val category: String,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val availableStock: Int,
    val minStockLevel: Int,
    val supplierId: String,
    val supplierName: String
) {
    val isLowStock: Boolean get() = availableStock <= minStockLevel
}

enum class PartRequestStatus(val label: String) {
    REQUESTED("Requested"),
    APPROVED("Approved"),
    ISSUED("Issued"),
    REJECTED("Rejected")
}

@JsonClass(generateAdapter = true)
data class PartRequest(
    val id: String,
    val jobId: String,
    val partId: String,
    val partName: String,
    val partCode: String,
    val quantityRequested: Int,
    val quantityIssued: Int = 0,
    val quantityUsed: Int = 0,
    val quantityReturned: Int = 0,
    val unitSellingPrice: Double,
    val unitPurchasePrice: Double,
    val status: PartRequestStatus = PartRequestStatus.REQUESTED,
    val requestedByName: String,
    val requestedAt: Long,
    val approvedByName: String? = null,
    val issuedAt: Long? = null,
    val notes: String = "",
    val isCustomPart: Boolean = false
) {
    val netConsumedQuantity: Int
        get() = if (status == PartRequestStatus.ISSUED) {
            (quantityIssued - quantityReturned).coerceAtLeast(0)
        } else 0

    val unusedReturnableQuantity: Int
        get() = if (status == PartRequestStatus.ISSUED) {
            (quantityIssued - quantityUsed - quantityReturned).coerceAtLeast(0)
        } else 0
}

enum class StockMovementType(val label: String) {
    PURCHASE("Purchase"),
    ISSUED_TO_JOB("Issued to Job"),
    RETURNED_FROM_JOB("Returned"),
    ADJUSTMENT("Adjustment")
}

@JsonClass(generateAdapter = true)
data class StockMovement(
    val id: String,
    val partId: String,
    val partName: String,
    val type: StockMovementType,
    val quantityDelta: Int,
    val jobId: String? = null,
    val note: String = "",
    val timestamp: Long,
    val actorName: String
)

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    CARD("Card"),
    BANK_TRANSFER("Bank Transfer")
}

enum class PaymentStatus(val label: String) {
    UNPAID("Unpaid"),
    PARTIALLY_PAID("Partially Paid"),
    PAID("Paid")
}

@JsonClass(generateAdapter = true)
data class PaymentEntry(
    val id: String,
    val amount: Double,
    val method: PaymentMethod,
    val dateMillis: Long,
    val recordedByName: String,
    val referenceNote: String = "",
    val isAdvance: Boolean = false
)

@JsonClass(generateAdapter = true)
data class Invoice(
    val id: String,
    val jobId: String,
    val createdAt: Long,
    val labourItems: List<LabourItem>,
    val partItems: List<EstimatePartItem>,
    val additionalCharges: Double = 0.0,
    val additionalChargesTaxable: Boolean = true,
    val discount: Double = 0.0,
    val gstEnabled: Boolean = true,
    val gstType: GstType = GstType.CGST_SGST,
    val gstPercent: Double = 18.0,
    val taxableAmount: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val igstAmount: Double,
    val grandTotal: Double,
    val payments: List<PaymentEntry> = emptyList(),
    val notes: String = ""
) {
    val amountReceived: Double get() = payments.sumOf { it.amount }
    val outstandingBalance: Double get() = (grandTotal - amountReceived).coerceAtLeast(0.0)
    val paymentStatus: PaymentStatus
        get() = when {
            amountReceived <= 0.01 -> PaymentStatus.UNPAID
            outstandingBalance <= 0.5 -> PaymentStatus.PAID
            else -> PaymentStatus.PARTIALLY_PAID
        }
}

@JsonClass(generateAdapter = true)
data class WorkshopNotification(
    val id: String,
    val targetRole: UserRole,
    val title: String,
    val message: String,
    val jobId: String? = null,
    val timestamp: Long,
    val isRead: Boolean = false
)

@JsonClass(generateAdapter = true)
data class WorkshopSettings(
    val workshopName: String = "PushpaRaj Automobiles",
    val workshopAddress: String = "Plot 42, Jubilee Hills Road, Hyderabad, Telangana 500033",
    val contactNumber: String = "+91 98480 12345",
    val gstin: String = "36AABCA4821M1Z5",
    val gstEnabled: Boolean = true,
    val defaultGstPercent: Double = 18.0,
    val defaultGstType: GstType = GstType.CGST_SGST,
    val extraCostTolerancePercent: Double = 10.0
)

@JsonClass(generateAdapter = true)
data class WorkshopState(
    val settings: WorkshopSettings,
    val staff: List<StaffAccount>,
    val customers: List<Customer>,
    val vehicles: List<Vehicle>,
    val jobs: List<Job>,
    val suppliers: List<Supplier>,
    val inventory: List<InventoryPart>,
    val partRequests: List<PartRequest>,
    val stockMovements: List<StockMovement>,
    val invoices: List<Invoice>,
    val notifications: List<WorkshopNotification>,
    val nextJobSequence: Int = 110,
    val nextInvoiceSequence: Int = 42
)
