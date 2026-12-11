package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.MediaHelper
import com.example.util.PdfDocumentGenerator
import com.example.viewmodel.WorkshopViewModel
import java.io.File

@Composable
fun JobDetailScreen(
    jobId: String,
    state: WorkshopState,
    currentUser: StaffAccount,
    viewModel: WorkshopViewModel,
    onBack: () -> Unit,
    onMessage: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val job = state.jobs.find { it.id == jobId }
    if (job == null) {
        Column(Modifier.fillMaxSize().background(CanvasBackground)) {
            IosTopBar(title = "Job Not Found", onBack = onBack)
        }
        return
    }

    val customer = viewModel.getCustomer(job.customerId)
    val vehicle = viewModel.getVehicle(job.vehicleId)
    val mechanic = viewModel.getStaff(job.assignedMechanicId)
    val invoice = viewModel.getInvoiceForJob(job.id)
    val partRequests = viewModel.getPartRequestsForJob(job.id)
    val mechanics = state.staff.filter { it.role == UserRole.MECHANIC && it.active }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Photos (${job.photos.size})", "Estimate", "Parts (${partRequests.size})", "Invoice")

    // Modals
    var showAssignDialog by remember { mutableStateOf(false) }
    var showEstimateDialog by remember { mutableStateOf(false) }
    var isRevisionEstimate by remember { mutableStateOf(false) }
    var showToleranceDialog by remember { mutableStateOf(false) }
    var showDecisionDialog by remember { mutableStateOf(false) }
    var showRequestPartDialog by remember { mutableStateOf(false) }
    var restockIssueReq by remember { mutableStateOf<PartRequest?>(null) }
    var showGenerateInvoiceDialog by remember { mutableStateOf(false) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<JobPhoto?>(null) }
    var previewPdf by remember { mutableStateOf<Pair<File, String>?>(null) }

    // Photo capture for Job Detail
    var uploadCategory by remember { mutableStateOf(if (currentUser.role == UserRole.MECHANIC) PhotoCategory.REPAIR_AFTER else PhotoCategory.INSPECTION_CHECKLIST) }
    var pendingCamFile by remember { mutableStateOf<File?>(null) }

    val takePicLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingCamFile
        if (ok && f != null && f.exists()) {
            viewModel.addJobPhoto(job.id, uploadCategory, Uri.fromFile(f).toString())
        }
    }
    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val (f, uri) = MediaHelper.createCameraOutputUri(context)
            pendingCamFile = f
            takePicLauncher.launch(uri)
        } else {
            onMessage("Camera permission denied.")
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            MediaHelper.persistPickedImage(context, uri)?.let { saved ->
                viewModel.addJobPhoto(job.id, uploadCategory, saved)
            }
        }
    }

    fun launchCameraForPhoto() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            val (f, uri) = MediaHelper.createCameraOutputUri(context)
            pendingCamFile = f
            takePicLauncher.launch(uri)
        } else {
            camPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
            .navigationBarsPadding()
    ) {
        IosTopBar(
            title = job.id,
            subtitle = "${vehicle?.model ?: ""} • ${vehicle?.registrationNumber ?: ""}",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        val file = PdfDocumentGenerator.generateJobCardPdf(context, state.settings, job, customer, vehicle, mechanic)
                        previewPdf = file to "Job Card ${job.id}"
                    },
                    modifier = Modifier.testTag("job_card_pdf_btn")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = "Job Card PDF", tint = DeepNavy)
                }
            }
        )

        // Scrollable Tab Bar
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = PureWhite,
            contentColor = DeepNavy,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    modifier = Modifier.testTag("job_tab_$idx"),
                    text = {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selectedTab == idx) DeepNavy else SlateSecondary
                        )
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                // TAB 0: OVERVIEW & WORKFLOW
                0 -> {
                    item {
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Workflow Progress", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                JobStatusBadge(job.status)
                            }
                            Spacer(Modifier.height(10.dp))
                            JobProgressStepper(job.status)
                            if (job.status == JobStatus.CANCELLED && !job.cancellationReason.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Reason: ${job.cancellationReason} (Cancelled by ${job.cancelledByName})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftRed
                                )
                            }
                        }
                    }

                    // Role-tailored Quick Action Bar
                    if (job.status != JobStatus.CANCELLED) {
                        item {
                            SectionCard {
                                Text("Role Actions (${currentUser.role.shortLabel})", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                Spacer(Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    when (currentUser.role) {
                                        UserRole.ADMIN -> {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { showAssignDialog = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("assign_mechanic_btn")
                                                ) {
                                                    Icon(Icons.Default.PersonAddAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(if (mechanic == null) "Assign Mech" else "Reassign")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        isRevisionEstimate = job.estimates.isNotEmpty()
                                                        showEstimateDialog = true
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("prepare_estimate_btn")
                                                ) {
                                                    Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(if (job.estimates.isEmpty()) "Estimate" else "Revise Est.")
                                                }
                                            }
                                            if (job.latestEstimate != null && !job.hasCustomerApproval) {
                                                Button(
                                                    onClick = { showDecisionDialog = true },
                                                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("admin_record_approval_btn")
                                                ) {
                                                    Icon(Icons.Default.ThumbUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("Record Customer Approval / Rejection")
                                                }
                                            }
                                            if (job.hasCustomerApproval &&
                                                job.status !in setOf(
                                                    JobStatus.READY_FOR_DELIVERY,
                                                    JobStatus.DELIVERED,
                                                    JobStatus.CANCELLED
                                                )
                                            ) {
                                                val hasBefore = job.photos.any { it.category == PhotoCategory.REPAIR_BEFORE }
                                                val hasAfter = job.photos.any { it.category == PhotoCategory.REPAIR_AFTER }
                                                val photosOk = !job.requireBeforeAfterPhotos || (hasBefore && hasAfter)

                                                // Stage shortcuts for Admin
                                                if (job.status != JobStatus.REPAIR_COMPLETED) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        if (job.status != JobStatus.REPAIR_IN_PROGRESS) {
                                                            OutlinedButton(
                                                                onClick = { viewModel.updateJobStatus(job.id, JobStatus.REPAIR_IN_PROGRESS) },
                                                                shape = RoundedCornerShape(10.dp),
                                                                modifier = Modifier.weight(1f)
                                                            ) { Text("Start Repair") }
                                                        }
                                                        OutlinedButton(
                                                            onClick = { showRequestPartDialog = true },
                                                            shape = RoundedCornerShape(10.dp),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .testTag("admin_overview_request_part_btn")
                                                        ) { Text("Request Part") }
                                                    }
                                                }

                                                // QC Readiness Checklist Banner
                                                Surface(
                                                    color = if (job.status == JobStatus.REPAIR_COMPLETED) SoftGreenBg else SubtleSurface,
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (job.status == JobStatus.REPAIR_COMPLETED) SoftGreen.copy(alpha = 0.4f) else BorderHairline
                                                    ),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Text(
                                                            if (job.status == JobStatus.REPAIR_COMPLETED) {
                                                                "Mechanic Submitted Completion — Ready for Admin QC"
                                                            } else {
                                                                "Admin QC Completion Checklist"
                                                            },
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = if (job.status == JobStatus.REPAIR_COMPLETED) SoftGreen else DeepNavy
                                                        )
                                                        Text(
                                                            "• Customer Estimate Approved: Yes",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = SoftGreen
                                                        )
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                text = if (!job.requireBeforeAfterPhotos) {
                                                                    "• Before/After Photos: Optional"
                                                                } else if (photosOk) {
                                                                    "• Before/After Photos: Uploaded"
                                                                } else {
                                                                    "• Before/After Photos: Missing"
                                                                },
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = if (photosOk) SoftGreen else SoftAmber
                                                            )
                                                            if (!photosOk) {
                                                                TextButton(
                                                                    onClick = { selectedTab = 1 },
                                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                                ) { Text("Open Photos", style = MaterialTheme.typography.labelMedium) }
                                                            }
                                                        }
                                                    }
                                                }

                                                Button(
                                                    onClick = { viewModel.approveRepairCompletion(job.id) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = SoftGreen),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("admin_approve_completion_btn")
                                                ) {
                                                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("Approve Completion → Ready for Delivery")
                                                }
                                            }
                                            if (job.status == JobStatus.READY_FOR_DELIVERY) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    if (invoice == null) {
                                                        Button(
                                                            onClick = { showGenerateInvoiceDialog = true },
                                                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                                            shape = RoundedCornerShape(10.dp),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .testTag("generate_invoice_btn")
                                                        ) { Text("Generate Invoice") }
                                                    }
                                                    OutlinedButton(
                                                        onClick = { viewModel.updateJobStatus(job.id, JobStatus.DELIVERED) },
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Mark Delivered") }
                                                }
                                            }
                                            if (job.status != JobStatus.DELIVERED) {
                                                TextButton(
                                                    onClick = { showCancelDialog = true },
                                                    colors = ButtonDefaults.textButtonColors(contentColor = SoftRed),
                                                    modifier = Modifier.testTag("cancel_job_btn")
                                                ) {
                                                    Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Cancel Job (Preserves History)")
                                                }
                                            }
                                        }

                                        UserRole.RECEPTIONIST -> {
                                            if (job.latestEstimate != null && job.latestEstimate?.approvalStatus != ApprovalStatus.APPROVED) {
                                                Button(
                                                    onClick = { showDecisionDialog = true },
                                                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("record_approval_btn")
                                                ) {
                                                    Text("Record Customer Approval / Rejection")
                                                }
                                            }
                                            if (job.status == JobStatus.READY_FOR_DELIVERY) {
                                                Button(
                                                    onClick = { viewModel.updateJobStatus(job.id, JobStatus.DELIVERED) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = SoftGreen),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Confirm Handover → Mark Delivered")
                                                }
                                            }
                                            if (invoice != null && invoice.outstandingBalance > 0.5) {
                                                OutlinedButton(
                                                    onClick = { showPaymentDialog = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Record Customer Payment (${WorkshopCalculations.formatInr(invoice.outstandingBalance)} due)")
                                                }
                                            }
                                        }

                                        UserRole.MECHANIC -> {
                                            if (!job.hasCustomerApproval) {
                                                Surface(color = SoftAmberBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                                    Text(
                                                        "Repair locked until customer approves the estimate.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = SoftAmber,
                                                        modifier = Modifier.padding(10.dp)
                                                    )
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { viewModel.updateJobStatus(job.id, JobStatus.REPAIR_IN_PROGRESS) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("mech_start_repair_btn")
                                                ) { Text("In Progress") }
                                                OutlinedButton(
                                                    onClick = { viewModel.updateJobStatus(job.id, JobStatus.WAITING_FOR_PARTS) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("Wait Parts") }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { showRequestPartDialog = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("mech_request_part_btn")
                                                ) { Text("Request Part") }
                                                Button(
                                                    onClick = { viewModel.submitMechanicCompletion(job.id) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("mech_submit_completion_btn")
                                                ) { Text("Submit Complete") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Customer & Vehicle Details
                    item {
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Customer & Vehicle", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                    Spacer(Modifier.height(6.dp))
                                    Text(customer?.name ?: "-", style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                    Text(customer?.phone ?: "-", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                }
                                if (!customer?.phone.isNullOrBlank()) {
                                    CallPhoneButton(phoneNumber = customer!!.phone)
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = DividerLight)
                            InfoPair("Registration", vehicle?.registrationNumber ?: "-")
                            InfoPair("Model & Brand", "${vehicle?.model ?: "-"} ${if (!vehicle?.brand.isNullOrBlank()) "(${vehicle?.brand})" else ""}")
                            InfoPair("Odometer / Fuel", "${vehicle?.odometer?.ifBlank { "-" } ?: "-"} • ${vehicle?.fuelType?.ifBlank { "-" } ?: "-"}")
                            InfoPair("Assigned Mechanic", mechanic?.name ?: "Not assigned yet")
                            InfoPair("Complaint", job.complaintNotes.ifBlank { "Routine walk-in service" })
                            if (job.inspectionNotes.isNotBlank()) {
                                InfoPair("Inspection", job.inspectionNotes)
                            }
                        }
                    }

                    // Job Timeline
                    item {
                        SectionCard {
                            Text("Job Activity Timeline", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Spacer(Modifier.height(10.dp))
                            job.timeline.reversed().forEachIndexed { idx, ev ->
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(20.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(if (idx == 0) DeepNavy else MutedSteelBlue.copy(alpha = 0.5f))
                                        )
                                        if (idx < job.timeline.lastIndex) {
                                            Box(
                                                modifier = Modifier
                                                    .width(2.dp)
                                                    .height(34.dp)
                                                    .background(DividerLight)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f).padding(bottom = 10.dp)) {
                                        Text(ev.title, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                        if (ev.subtitle.isNotBlank()) {
                                            Text(ev.subtitle, style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                        }
                                        Text(
                                            "${ev.actorName} • ${WorkshopCalculations.formatDateTime(ev.timestamp)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // TAB 1: INSPECTION & REPAIR PHOTO GALLERY
                1 -> {
                    item {
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Before & After Photo Rule", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                    Text(
                                        if (job.requireBeforeAfterPhotos) "Mandatory before mechanic can submit completion."
                                        else "Optional for this job.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateSecondary
                                    )
                                }
                                if (currentUser.role == UserRole.ADMIN) {
                                    Switch(
                                        checked = job.requireBeforeAfterPhotos,
                                        onCheckedChange = { viewModel.toggleBeforeAfterRequirement(job.id, it) }
                                    )
                                } else {
                                    StatusPill(
                                        if (job.requireBeforeAfterPhotos) "Mandatory" else "Optional",
                                        if (job.requireBeforeAfterPhotos) SoftAmber else SlateSecondary,
                                        if (job.requireBeforeAfterPhotos) SoftAmberBg else SoftSlateBg
                                    )
                                }
                            }
                        }
                    }

                    if (job.status != JobStatus.CANCELLED) {
                        item {
                            SectionCard {
                                Text("Add Photograph", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                Spacer(Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(PhotoCategory.entries) { cat ->
                                        FilterChip(
                                            selected = uploadCategory == cat,
                                            onClick = { uploadCategory = cat },
                                            label = { Text(cat.label) }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { launchCameraForPhoto() }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Camera")
                                    }
                                    OutlinedButton(
                                        onClick = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Gallery")
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        val demo = when (uploadCategory) {
                                            PhotoCategory.INSPECTION_CHECKLIST -> "drawable:img_inspection_checklist_1796963513292"
                                            PhotoCategory.DAMAGE_PHOTOS -> "drawable:img_damage_bumper_1796963514195"
                                            PhotoCategory.REPAIR_BEFORE, PhotoCategory.REPAIR_PROGRESS -> "drawable:img_engine_repair_1796963515125"
                                            else -> "drawable:img_vehicle_exterior_1796963514091"
                                        }
                                        viewModel.addJobPhoto(job.id, uploadCategory, demo)
                                    },
                                    modifier = Modifier.testTag("add_demo_job_photo_btn")
                                ) {
                                    Text("+ Attach Sample ${uploadCategory.label} Photo (Demo)")
                                }
                            }
                        }
                    }

                    val grouped = job.photos.groupBy { it.category }
                    if (grouped.isEmpty()) {
                        item { SectionCard { Text("No photographs uploaded yet.", color = SlateSecondary) } }
                    } else {
                        grouped.forEach { (cat, list) ->
                            item {
                                SectionCard {
                                    Text("${cat.label} (${list.size})", style = MaterialTheme.typography.titleSmall, color = DeepNavy)
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(list) { photo ->
                                            Column(
                                                modifier = Modifier
                                                    .width(140.dp)
                                                    .clickable { previewPhoto = photo }
                                            ) {
                                                WorkshopPhotoImage(
                                                    uri = photo.uri,
                                                    contentDescription = photo.caption,
                                                    modifier = Modifier
                                                        .size(140.dp, 100.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Text(photo.uploadedBy, style = MaterialTheme.typography.labelSmall, color = CharcoalText, maxLines = 1)
                                                Text(WorkshopCalculations.formatDateTime(photo.uploadedAt), style = MaterialTheme.typography.labelSmall, color = SlateMuted, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // TAB 2: ESTIMATE, APPROVAL & TOLERANCE GUARD
                2 -> {
                    item {
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Estimate & Approval", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                    Text(
                                        "Extra-cost tolerance: ${state.settings.extraCostTolerancePercent.toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateSecondary
                                    )
                                }
                                job.latestEstimate?.let { ApprovalBadge(it.approvalStatus) }
                            }

                            if (job.status != JobStatus.CANCELLED) {
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (currentUser.role == UserRole.ADMIN) {
                                        Button(
                                            onClick = {
                                                isRevisionEstimate = job.estimates.isNotEmpty()
                                                showEstimateDialog = true
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (job.estimates.isEmpty()) "Prepare Estimate" else "Create Revision")
                                        }
                                        if (job.latestApprovedEstimate != null) {
                                            OutlinedButton(
                                                onClick = { showToleranceDialog = true },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("check_tolerance_btn")
                                            ) {
                                                Text("Add Extra Cost")
                                            }
                                        }
                                    } else if (currentUser.role == UserRole.RECEPTIONIST && job.latestEstimate != null) {
                                        Button(
                                            onClick = { showDecisionDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("Record Customer Decision") }
                                    }
                                }
                                if (currentUser.role == UserRole.ADMIN && job.latestEstimate != null && job.latestEstimate?.approvalStatus != ApprovalStatus.APPROVED) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { showDecisionDialog = true },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Record Customer Approval / Rejection") }
                                }
                            }
                        }
                    }

                    // Show Tolerance Highlight Box if Approved Estimate Exists
                    job.latestApprovedEstimate?.let { approved ->
                        val base = approved.approvedAmount ?: approved.totalAmount
                        val maxPermitted = WorkshopCalculations.round2(base * (1.0 + state.settings.extraCostTolerancePercent / 100.0))
                        item {
                            Surface(
                                color = MutedBlueSoft,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MutedSteelBlue.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Additional Cost Tolerance Guard", style = MaterialTheme.typography.titleSmall, color = DeepNavy)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Approved Estimate: ${WorkshopCalculations.formatInr(base)}  •  Max Permitted (+${state.settings.extraCostTolerancePercent.toInt()}%): ${WorkshopCalculations.formatInr(maxPermitted)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                        color = DeepNavy
                                    )
                                    Text(
                                        "Any extra cost exceeding ${WorkshopCalculations.formatInr(maxPermitted)} is blocked and requires a revised estimate & renewed approval.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateSecondary
                                    )
                                }
                            }
                        }
                    }

                    // History of ALL Estimate Revisions (preserving original & revised approvals!)
                    if (job.estimates.isEmpty()) {
                        item { SectionCard { Text("No estimate prepared yet.", color = SlateSecondary) } }
                    } else {
                        items(job.estimates.reversed(), key = { it.id }) { rev ->
                            SectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Estimate v${rev.versionNumber}", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                    ApprovalBadge(rev.approvalStatus)
                                }
                                if (rev.revisionReason.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("Revision Reason: ${rev.revisionReason}", style = MaterialTheme.typography.bodySmall, color = SoftAmber)
                                }
                                Spacer(Modifier.height(8.dp))
                                rev.labourItems.forEach { l ->
                                    MoneyRow("Labour: ${l.description} (x${l.quantity})", l.lineTotal)
                                }
                                rev.partItems.forEach { p ->
                                    MoneyRow("Part: ${p.partName} (x${p.quantity})", p.lineTotal)
                                }
                                if (rev.additionalCharges > 0) {
                                    MoneyRow("Additional Charges", rev.additionalCharges)
                                }
                                if (rev.gstEnabled) {
                                    if (rev.gstType == GstType.CGST_SGST) {
                                        MoneyRow("CGST", rev.cgstAmount)
                                        MoneyRow("SGST", rev.sgstAmount)
                                    } else {
                                        MoneyRow("IGST", rev.igstAmount)
                                    }
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = BorderHairline)
                                MoneyRow("Total Estimated Amount", rev.totalAmount, highlight = true)

                                if (rev.recordedByStaffName != null) {
                                    Spacer(Modifier.height(8.dp))
                                    Surface(color = SubtleSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                "Recorded by ${rev.recordedByStaffName} • ${rev.recordedAt?.let { WorkshopCalculations.formatDateTime(it) } ?: ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SlateSecondary
                                            )
                                            if (rev.customerNotes.isNotBlank()) {
                                                Text("Notes: ${rev.customerNotes}", style = MaterialTheme.typography.bodySmall, color = CharcoalText)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // TAB 3: PARTS REQUESTS, ISSUANCE, USAGE & RETURN
                3 -> {
                    if (job.status != JobStatus.CANCELLED && (currentUser.role == UserRole.MECHANIC || currentUser.role == UserRole.ADMIN)) {
                        item {
                            Button(
                                onClick = { showRequestPartDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Request Spare Part for ${job.id}")
                            }
                        }
                    }

                    if (partRequests.isEmpty()) {
                        item { SectionCard { Text("No spare parts requested for this job yet.", color = SlateSecondary) } }
                    } else {
                        items(partRequests, key = { it.id }) { req ->
                            val invPart = state.inventory.find { it.id == req.partId }
                            PartRequestItemCard(
                                req = req,
                                inventoryPart = invPart,
                                currentUserRole = currentUser.role,
                                onApprove = { viewModel.approvePartRequest(req.id) },
                                onReject = { viewModel.rejectPartRequest(req.id) },
                                onIssue = { viewModel.issuePartRequest(req.id) },
                                onRestockAndIssue = { restockIssueReq = req },
                                onRecordUsed = { qty -> viewModel.recordPartUsage(req.id, qty) },
                                onReturnUnused = { qty -> viewModel.returnUnusedPart(req.id, qty) }
                            )
                        }
                    }
                }

                // TAB 4: INVOICE & PAYMENTS
                4 -> {
                    if (invoice == null) {
                        item {
                            SectionCard {
                                Text("No Invoice Generated Yet", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Admin can generate a GST invoice once repair work is ready.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateSecondary
                                )
                                if (currentUser.role == UserRole.ADMIN && job.status != JobStatus.CANCELLED) {
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = { showGenerateInvoiceDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Generate Invoice Now")
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            SectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(invoice.id, style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily), color = DeepNavy)
                                        Text(WorkshopCalculations.formatDate(invoice.createdAt), style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                    }
                                    PaymentStatusBadge(invoice.paymentStatus)
                                }
                                Spacer(Modifier.height(12.dp))
                                invoice.labourItems.forEach { MoneyRow("Labour: ${it.description}", it.lineTotal) }
                                invoice.partItems.forEach { MoneyRow("Part: ${it.partName} (x${it.quantity})", it.lineTotal) }
                                if (invoice.additionalCharges > 0) MoneyRow("Additional Charges", invoice.additionalCharges)
                                if (invoice.discount > 0) MoneyRow("Discount", -invoice.discount)
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = DividerLight)
                                MoneyRow("Taxable Amount", invoice.taxableAmount)
                                if (invoice.gstEnabled) {
                                    if (invoice.gstType == GstType.CGST_SGST) {
                                        MoneyRow("CGST (${invoice.gstPercent / 2}%)", invoice.cgstAmount)
                                        MoneyRow("SGST (${invoice.gstPercent / 2}%)", invoice.sgstAmount)
                                    } else {
                                        MoneyRow("IGST (${invoice.gstPercent}%)", invoice.igstAmount)
                                    }
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = BorderHairline)
                                MoneyRow("Grand Total", invoice.grandTotal, highlight = true)
                                MoneyRow("Amount Received", invoice.amountReceived)
                                MoneyRow("Outstanding Balance", invoice.outstandingBalance, highlight = true)

                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val pdf = PdfDocumentGenerator.generateInvoicePdf(context, state.settings, invoice, job, customer, vehicle)
                                            previewPdf = pdf to "Invoice ${invoice.id}"
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("invoice_pdf_btn")
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Invoice PDF")
                                    }
                                    if (currentUser.role != UserRole.MECHANIC && invoice.outstandingBalance > 0.5) {
                                        Button(
                                            onClick = { showPaymentDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("record_payment_btn")
                                        ) { Text("Record Payment") }
                                    }
                                }
                            }
                        }

                        // Payment History
                        item {
                            SectionCard {
                                Text("Payment History (${invoice.payments.size})", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                Spacer(Modifier.height(8.dp))
                                if (invoice.payments.isEmpty()) {
                                    Text("No payments recorded yet.", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                } else {
                                    invoice.payments.forEach { pay ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "${pay.method.label}${if (pay.isAdvance) " (Advance)" else ""}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = CharcoalText
                                                )
                                                Text(
                                                    "${WorkshopCalculations.formatDateTime(pay.dateMillis)} • ${pay.recordedByName}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SlateSecondary
                                                )
                                                if (pay.referenceNote.isNotBlank()) {
                                                    Text(pay.referenceNote, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                                }
                                            }
                                            Text(
                                                WorkshopCalculations.formatInr(pay.amount, true),
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                                color = SoftGreen
                                            )
                                        }
                                        HorizontalDivider(color = DividerLight)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // MANUAL MECHANIC ASSIGNMENT DIALOG
    if (showAssignDialog) {
        AlertDialog(
            onDismissRequest = { showAssignDialog = false },
            containerColor = PureWhite,
            title = { Text("Manual Mechanic Assignment", color = DeepNavy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select a mechanic manually based on current jobs:", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                    mechanics.forEach { mech ->
                        val assignedAll = state.jobs.filter { it.assignedMechanicId == mech.id && it.status != JobStatus.CANCELLED }
                        val active = assignedAll.count { it.status != JobStatus.DELIVERED }
                        val done = assignedAll.count { it.status == JobStatus.DELIVERED }
                        val selected = job.assignedMechanicId == mech.id
                        Surface(
                            color = if (selected) MutedBlueSoft else SubtleSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) DeepNavy else BorderHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.assignMechanic(job.id, mech.id)
                                    showAssignDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(mech.name, style = MaterialTheme.typography.titleSmall, color = DeepNavy)
                                    Text("Assigned: ${assignedAll.size} • Active: $active • Completed: $done", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                }
                                if (selected) StatusPill("Current", DeepNavy, PureWhite)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAssignDialog = false }) { Text("Close") } }
        )
    }

    if (showEstimateDialog) {
        EstimateBuilderDialog(
            settings = state.settings,
            inventory = state.inventory,
            existingEstimate = job.latestEstimate,
            isRevisionForTolerance = isRevisionEstimate,
            onDismiss = { showEstimateDialog = false },
            onSave = { labour, parts, addl, addlTax, gstEn, gstT, gstP, reason ->
                viewModel.saveEstimate(job.id, labour, parts, addl, addlTax, gstEn, gstT, gstP, reason)
                showEstimateDialog = false
            }
        )
    }

    if (showToleranceDialog && job.latestApprovedEstimate != null) {
        val approved = job.latestApprovedEstimate!!
        AdditionalCostToleranceDialog(
            approvedAmount = approved.approvedAmount ?: approved.totalAmount,
            tolerancePercent = state.settings.extraCostTolerancePercent,
            onDismiss = { showToleranceDialog = false },
            onApplyWithinTolerance = { desc, amt ->
                viewModel.applyMinorAdditionalChargeWithinTolerance(job.id, desc, amt)
                showToleranceDialog = false
            },
            onTriggerRevisedEstimate = {
                showToleranceDialog = false
                isRevisionEstimate = true
                showEstimateDialog = true
            }
        )
    }

    if (showDecisionDialog && job.latestEstimate != null) {
        RecordCustomerDecisionDialog(
            estimate = job.latestEstimate!!,
            customerPhone = customer?.phone.orEmpty(),
            onDismiss = { showDecisionDialog = false },
            onRecord = { decision, notes ->
                viewModel.recordCustomerDecision(job.id, decision, notes)
                showDecisionDialog = false
            }
        )
    }

    if (showRequestPartDialog) {
        RequestPartDialog(
            inventory = state.inventory,
            selectableJobs = null,
            onDismiss = { showRequestPartDialog = false },
            onSubmitInventory = { _, partId, qty, notes ->
                viewModel.requestPartForJob(job.id, partId, qty, notes)
                showRequestPartDialog = false
            },
            onSubmitCustom = { _, partName, partCode, qty, sellingPrice, notes ->
                viewModel.requestCustomPartForJob(job.id, partName, partCode, qty, sellingPrice, 0.0, notes)
                showRequestPartDialog = false
            }
        )
    }

    restockIssueReq?.let { req ->
        val invPart = state.inventory.find { it.id == req.partId }
        RestockAndIssuePartDialog(
            req = req,
            inventoryPart = invPart,
            onDismiss = { restockIssueReq = null },
            onConfirm = { purchaseQty, purchasePrice, sellingPrice, addToInventory ->
                viewModel.restockAndIssuePartRequest(
                    requestId = req.id,
                    purchaseQty = purchaseQty,
                    unitPurchasePrice = purchasePrice,
                    unitSellingPrice = sellingPrice,
                    addToInventory = addToInventory
                )
                restockIssueReq = null
            }
        )
    }

    if (showGenerateInvoiceDialog) {
        GenerateInvoiceDialog(
            settings = state.settings,
            job = job,
            issuedPartRequests = partRequests,
            onDismiss = { showGenerateInvoiceDialog = false },
            onGenerate = { labour, parts, addl, addlTax, disc, gstEn, gstT, gstP ->
                viewModel.generateInvoiceForJob(job.id, labour, parts, addl, addlTax, disc, gstEn, gstT, gstP)
                showGenerateInvoiceDialog = false
                selectedTab = 4
            }
        )
    }

    if (showPaymentDialog && invoice != null) {
        RecordPaymentDialog(
            invoice = invoice,
            onDismiss = { showPaymentDialog = false },
            onRecord = { amt, method, note, isAdv ->
                viewModel.recordPayment(invoice.id, amt, method, note, isAdv)
                showPaymentDialog = false
            }
        )
    }

    if (showCancelDialog) {
        var cancelReason by remember { mutableStateOf("") }
        val issuedCount = partRequests.filter { it.status == PartRequestStatus.ISSUED && it.netConsumedQuantity > 0 }.sumOf { it.netConsumedQuantity }
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            containerColor = PureWhite,
            title = { Text("Cancel Job ${job.id}?", color = SoftRed) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Cancelled jobs remain preserved in history and cannot be permanently deleted. Normal workflow actions will be disabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateSecondary
                    )
                    if (issuedCount > 0) {
                        Surface(color = SoftAmberBg, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                "Warning: $issuedCount spare part(s) were issued to this job. Please return or reconcile them in Inventory.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = cancelReason,
                        onValueChange = { cancelReason = it },
                        label = { Text("Cancellation Reason *") },
                        placeholder = { Text("e.g. Customer declined repair cost") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelJob(job.id, cancelReason)
                        showCancelDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SoftRed)
                ) { Text("Confirm Cancel") }
            },
            dismissButton = { TextButton(onClick = { showCancelDialog = false }) { Text("Keep Job") } }
        )
    }

    previewPhoto?.let { p -> FullScreenPhotoDialog(photo = p, onDismiss = { previewPhoto = null }) }
    previewPdf?.let { (file, title) ->
        PdfPreviewDialog(
            pdfFile = file,
            title = title,
            onDismiss = { previewPdf = null },
            onDownloaded = { onMessage(it) }
        )
    }
}

@Composable
private fun InfoPair(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = SlateSecondary, modifier = Modifier.weight(0.4f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = CharcoalText, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.6f))
    }
}
