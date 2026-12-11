package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
fun WalkInNewJobScreen(
    state: WorkshopState,
    viewModel: WorkshopViewModel,
    onOpenJob: (String) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current

    var selectedCustomerId by remember { mutableStateOf<String?>(null) }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }

    var selectedVehicleId by remember { mutableStateOf<String?>(null) }
    var regNumber by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var fuelType by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }
    var odometer by remember { mutableStateOf("") }

    var complaintNotes by remember { mutableStateOf("") }
    var inspectionNotes by remember { mutableStateOf("") }

    var activePhotoCategory by remember { mutableStateOf(PhotoCategory.INSPECTION_CHECKLIST) }
    val draftPhotos = remember { mutableStateListOf<Pair<PhotoCategory, String>>() }
    var retakeIndex by remember { mutableStateOf<Int?>(null) }
    var previewDraftPhoto by remember { mutableStateOf<JobPhoto?>(null) }

    var createdJob by remember { mutableStateOf<Job?>(null) }
    var previewPdfFile by remember { mutableStateOf<File?>(null) }

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            val uriStr = Uri.fromFile(file).toString()
            val idx = retakeIndex
            if (idx != null && idx in draftPhotos.indices) {
                draftPhotos[idx] = draftPhotos[idx].first to uriStr
                retakeIndex = null
            } else {
                draftPhotos.add(activePhotoCategory to uriStr)
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (file, uri) = MediaHelper.createCameraOutputUri(context)
            pendingCameraFile = file
            takePictureLauncher.launch(uri)
        } else {
            onMessage("Camera permission denied. You can still pick inspection photos from Gallery or sample assets.")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val saved = MediaHelper.persistPickedImage(context, uri)
            if (saved != null) {
                val idx = retakeIndex
                if (idx != null && idx in draftPhotos.indices) {
                    draftPhotos[idx] = draftPhotos[idx].first to saved
                    retakeIndex = null
                } else {
                    draftPhotos.add(activePhotoCategory to saved)
                }
            }
        }
    }

    fun launchCamera(targetRetakeIdx: Int? = null) {
        retakeIndex = targetRetakeIdx
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            val (file, uri) = MediaHelper.createCameraOutputUri(context)
            pendingCameraFile = file
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Matching customers while typing name (no pre-registration required!)
    val matchingCustomers = remember(customerName, state.customers, selectedCustomerId) {
        if (customerName.trim().length < 2 || selectedCustomerId != null) emptyList()
        else state.customers.filter {
            it.name.contains(customerName.trim(), ignoreCase = true) ||
                it.phone.contains(customerName.trim(), ignoreCase = true)
        }.take(4)
    }

    val customerVehicles = remember(selectedCustomerId, state.vehicles) {
        if (selectedCustomerId == null) emptyList()
        else state.vehicles.filter { it.customerId == selectedCustomerId }
    }

    val selectedVehiclePastJobs = remember(selectedVehicleId, state.jobs) {
        if (selectedVehicleId == null) emptyList()
        else state.jobs.filter { it.vehicleId == selectedVehicleId }
    }

    // SUCCESS CONFIRMATION SCREEN AFTER JOB CREATION
    val confirmedJob = createdJob
    if (confirmedJob != null) {
        val cust = viewModel.getCustomer(confirmedJob.customerId)
        val veh = viewModel.getVehicle(confirmedJob.vehicleId)
        val mech = viewModel.getStaff(confirmedJob.assignedMechanicId)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CanvasBackground)
        ) {
            IosTopBar(title = "Job Created", subtitle = "Walk-in intake complete")
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(SoftGreenBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SoftGreen, modifier = Modifier.size(44.dp))
                }
                Text("Walk-In Job Registered", style = MaterialTheme.typography.headlineMedium, color = DeepNavy)
                Text(
                    confirmedJob.id,
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                    color = MutedSteelBlue
                )

                SectionCard {
                    SummaryRow("Customer", cust?.name ?: customerName)
                    SummaryRow("Phone", cust?.phone ?: customerPhone)
                    SummaryRow("Vehicle", "${veh?.model ?: model} (${veh?.registrationNumber ?: regNumber})")
                    SummaryRow("Current Status", confirmedJob.status.label)
                    SummaryRow("Assigned Mechanic", mech?.name ?: "Pending Admin Assignment")
                    SummaryRow("Photos Attached", "${confirmedJob.photos.size} photograph(s)")
                }

                Button(
                    onClick = { onOpenJob(confirmedJob.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("open_created_job_btn")
                ) {
                    Text("Open Job", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = {
                        previewPdfFile = PdfDocumentGenerator.generateJobCardPdf(
                            context, state.settings, confirmedJob, cust, veh, mech
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("download_created_job_pdf_btn")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Preview & Download Job Card PDF")
                }

                TextButton(
                    onClick = {
                        createdJob = null
                        selectedCustomerId = null
                        customerName = ""
                        customerPhone = ""
                        selectedVehicleId = null
                        regNumber = ""
                        model = ""
                        brand = ""
                        fuelType = ""
                        color = ""
                        odometer = ""
                        complaintNotes = ""
                        inspectionNotes = ""
                        draftPhotos.clear()
                    }
                ) {
                    Text("Create Another Walk-In Job", color = MutedSteelBlue)
                }
            }
        }

        previewPdfFile?.let { file ->
            PdfPreviewDialog(
                pdfFile = file,
                title = "Job Card ${confirmedJob.id}",
                onDismiss = { previewPdfFile = null },
                onDownloaded = { onMessage(it) }
            )
        }
        return
    }

    // MAIN WALK-IN FORM
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        IosTopBar(
            title = "New Walk-In Job",
            subtitle = "Type customer name directly — reuse or auto-save"
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. CUSTOMER SECTION
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("1. Customer Details", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                    if (selectedCustomerId != null) {
                        TextButton(onClick = {
                            selectedCustomerId = null
                            selectedVehicleId = null
                            customerName = ""
                            customerPhone = ""
                        }) {
                            Text("Clear Match", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        customerName = it
                        if (selectedCustomerId != null) selectedCustomerId = null
                    },
                    label = { Text("Customer Name *") },
                    placeholder = { Text("Start typing e.g. Ravi Kumar or new name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_job_customer_name")
                )

                // Live Existing Customer Reuse Suggestions
                if (matchingCustomers.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = SubtleSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MutedSteelBlue.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                "Existing Customer Matches — Tap to Reuse",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSteelBlue,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                            matchingCustomers.forEach { cust ->
                                val vehCount = state.vehicles.count { it.customerId == cust.id }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            selectedCustomerId = cust.id
                                            customerName = cust.name
                                            customerPhone = cust.phone
                                            selectedVehicleId = null
                                        }
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(cust.name, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                        Text(cust.phone, style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                    }
                                    StatusPill("$vehCount vehicle(s)", DeepNavy, MutedBlueSoft)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { customerPhone = it },
                    label = { Text("Phone Number") },
                    placeholder = { Text("+91 98491 22334") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_job_customer_phone")
                )

                if (selectedCustomerId != null && customerVehicles.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("Saved Vehicles — Tap to Auto-Fill", style = MaterialTheme.typography.labelMedium, color = MutedSteelBlue)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(customerVehicles) { _, veh ->
                            val picked = selectedVehicleId == veh.id
                            FilterChip(
                                selected = picked,
                                onClick = {
                                    selectedVehicleId = veh.id
                                    regNumber = veh.registrationNumber
                                    model = veh.model
                                    brand = veh.brand
                                    fuelType = veh.fuelType
                                    color = veh.color
                                    odometer = veh.odometer
                                },
                                label = { Text("${veh.model} (${veh.registrationNumber})") }
                            )
                        }
                    }
                }
            }

            // 2. VEHICLE SECTION
            SectionCard {
                Text("2. Vehicle Information", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = regNumber,
                        onValueChange = { regNumber = it.uppercase() },
                        label = { Text("Reg. Number *") },
                        placeholder = { Text("TS 09 EX 4821") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_job_reg_number")
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model *") },
                        placeholder = { Text("Hyundai i20") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_job_vehicle_model")
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Brand") },
                        placeholder = { Text("Hyundai") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = odometer,
                        onValueChange = { odometer = it },
                        label = { Text("Odometer") },
                        placeholder = { Text("42,500 km") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fuelType,
                        onValueChange = { fuelType = it },
                        label = { Text("Fuel Type") },
                        placeholder = { Text("Petrol / Diesel") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = color,
                        onValueChange = { color = it },
                        label = { Text("Colour") },
                        placeholder = { Text("Silver") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (selectedVehiclePastJobs.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MutedBlueSoft,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Returning Vehicle: ${selectedVehiclePastJobs.size} previous service record(s). Last visit: ${WorkshopCalculations.formatDate(selectedVehiclePastJobs.first().createdAt)} (${selectedVehiclePastJobs.first().status.label}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepNavy,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            // 3. INSPECTION & MULTI-PHOTO UPLOAD
            SectionCard {
                Text("3. Inspection & Photographs", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                Text(
                    "Upload physical paper checklist photo, exterior, damage, and dashboard photos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateSecondary
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = complaintNotes,
                    onValueChange = { complaintNotes = it },
                    label = { Text("Customer Complaint / Service Request") },
                    placeholder = { Text("e.g. Periodic service, front brake squeak") },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = inspectionNotes,
                    onValueChange = { inspectionNotes = it },
                    label = { Text("Walk-In Inspection Notes") },
                    placeholder = { Text("Physical paper checklist signed, minor bumper scratch") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))
                Text("Select Photo Category", style = MaterialTheme.typography.labelMedium, color = CharcoalText)
                Spacer(Modifier.height(6.dp))
                val inspectionCats = PhotoCategory.entries.filter { !it.isRepairCategory }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(inspectionCats) { _, cat ->
                        FilterChip(
                            selected = activePhotoCategory == cat,
                            onClick = { activePhotoCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { launchCamera(null) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Camera")
                    }
                    OutlinedButton(
                        onClick = {
                            retakeIndex = null
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery")
                    }
                }
                Spacer(Modifier.height(8.dp))
                // Demo sample photo helper for smooth emulator / client presentations
                TextButton(
                    onClick = {
                        val sampleUri = when (activePhotoCategory) {
                            PhotoCategory.INSPECTION_CHECKLIST -> "drawable:img_inspection_checklist_1796963513292"
                            PhotoCategory.VEHICLE_EXTERIOR -> "drawable:img_vehicle_exterior_1796963514091"
                            PhotoCategory.DAMAGE_PHOTOS -> "drawable:img_damage_bumper_1796963514195"
                            else -> "drawable:img_engine_repair_1796963515125"
                        }
                        draftPhotos.add(activePhotoCategory to sampleUri)
                    },
                    modifier = Modifier.testTag("attach_demo_photo_btn")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Attach Sample ${activePhotoCategory.label} Photo (Demo)")
                }

                if (draftPhotos.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(draftPhotos) { idx, (cat, uri) ->
                            Column(
                                modifier = Modifier.width(126.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(126.dp, 94.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            previewDraftPhoto = JobPhoto("draft-$idx", cat, uri, "Draft", System.currentTimeMillis(), cat.label)
                                        }
                                ) {
                                    WorkshopPhotoImage(
                                        uri = uri,
                                        contentDescription = cat.label,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    IconButton(
                                        onClick = { draftPhotos.removeAt(idx) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(CharcoalText.copy(alpha = 0.7f))
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Delete photo", tint = PureWhite, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(cat.label, style = MaterialTheme.typography.labelSmall, color = CharcoalText, maxLines = 1)
                                Text(
                                    text = "Retake",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSteelBlue,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { launchCamera(idx) }
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val job = viewModel.createWalkInJob(
                        existingCustomerId = selectedCustomerId,
                        customerName = customerName,
                        customerPhone = customerPhone,
                        existingVehicleId = selectedVehicleId,
                        regNumber = regNumber,
                        model = model,
                        brand = brand,
                        fuelType = fuelType,
                        color = color,
                        odometer = odometer,
                        complaintNotes = complaintNotes,
                        inspectionNotes = inspectionNotes,
                        draftPhotos = draftPhotos.toList()
                    )
                    if (job != null) {
                        createdJob = job
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_walkin_job_btn")
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Create Walk-In Job Card", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    previewDraftPhoto?.let { photo ->
        FullScreenPhotoDialog(photo = photo, onDismiss = { previewDraftPhoto = null })
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
        Text(value, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
    }
}
