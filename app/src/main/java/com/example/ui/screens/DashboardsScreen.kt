package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.WorkshopViewModel

@Composable
fun RoleDashboardScreen(
    state: WorkshopState,
    currentUser: StaffAccount,
    viewModel: WorkshopViewModel,
    onOpenJob: (String) -> Unit,
    onOpenJobsFiltered: (JobStatus?) -> Unit,
    onOpenNewJob: () -> Unit,
    onOpenInventoryLowStock: () -> Unit,
    onOpenPartRequests: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenInvoices: () -> Unit,
    onSwitchStaffClick: (String) -> Unit
) {
    val unreadNotifs = state.notifications.count { it.targetRole == currentUser.role && !it.isRead }
    var showRoleSwitcher by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        // Premium Top Bar with Employee Identity + Quick Role Switch + Notifications
        Surface(
            color = PureWhite,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(DeepNavy),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = currentUser.name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString(""),
                            color = PureWhite,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUser.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(
                                text = currentUser.role.displayName,
                                fgColor = MutedSteelBlue,
                                bgColor = MutedBlueSoft
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showRoleSwitcher = true },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderHairline),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("switch_role_button")
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "Switch role", modifier = Modifier.size(16.dp), tint = DeepNavy)
                        Spacer(Modifier.width(4.dp))
                        Text("Role", style = MaterialTheme.typography.labelMedium, color = DeepNavy)
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("dashboard_notifications_btn")
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", tint = DeepNavy)
                            if (unreadNotifs > 0) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = 4.dp, y = (-2).dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(SoftRed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("$unreadNotifs", color = PureWhite, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = BorderHairline)
            }
        }

        when (currentUser.role) {
            UserRole.ADMIN -> AdminDashboardContent(
                state = state,
                viewModel = viewModel,
                onOpenJob = onOpenJob,
                onOpenJobsFiltered = onOpenJobsFiltered,
                onOpenInventoryLowStock = onOpenInventoryLowStock,
                onOpenPartRequests = onOpenPartRequests,
                onOpenInvoices = onOpenInvoices
            )
            UserRole.RECEPTIONIST -> ReceptionistDashboardContent(
                state = state,
                viewModel = viewModel,
                onOpenJob = onOpenJob,
                onOpenJobsFiltered = onOpenJobsFiltered,
                onOpenNewJob = onOpenNewJob,
                onOpenInvoices = onOpenInvoices
            )
            UserRole.MECHANIC -> MechanicDashboardContent(
                state = state,
                currentUser = currentUser,
                viewModel = viewModel,
                onOpenJob = onOpenJob,
                onOpenJobsFiltered = onOpenJobsFiltered
            )
        }
    }

    if (showRoleSwitcher) {
        val activeStaff = state.staff.filter { it.active }
        AlertDialog(
            onDismissRequest = { showRoleSwitcher = false },
            containerColor = PureWhite,
            title = { Text("Switch Staff Login", style = MaterialTheme.typography.titleLarge, color = DeepNavy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Switch between Admin, Receptionist, or any of the 3 Mechanics.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    activeStaff.forEach { staff ->
                        val active = staff.id == currentUser.id
                        val assignedCount = if (staff.role == UserRole.MECHANIC) {
                            state.jobs.count {
                                it.assignedMechanicId == staff.id &&
                                    it.status != JobStatus.DELIVERED &&
                                    it.status != JobStatus.CANCELLED
                            }
                        } else null
                        Surface(
                            color = if (active) MutedBlueSoft else SubtleSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (active) DeepNavy else BorderHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSwitchStaffClick(staff.id)
                                    showRoleSwitcher = false
                                }
                                .testTag("switch_staff_${staff.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(staff.name, style = MaterialTheme.typography.titleSmall, color = DeepNavy)
                                    Text(
                                        buildString {
                                            append(staff.role.shortLabel)
                                            append(" • PIN ")
                                            append(staff.pin)
                                            if (assignedCount != null) {
                                                append(" • ")
                                                append(assignedCount)
                                                append(" active job(s)")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateSecondary
                                    )
                                }
                                if (active) {
                                    StatusPill("Active", DeepNavy, PureWhite)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRoleSwitcher = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AdminDashboardContent(
    state: WorkshopState,
    viewModel: WorkshopViewModel,
    onOpenJob: (String) -> Unit,
    onOpenJobsFiltered: (JobStatus?) -> Unit,
    onOpenInventoryLowStock: () -> Unit,
    onOpenPartRequests: () -> Unit,
    onOpenInvoices: () -> Unit
) {
    val metrics = remember(state.invoices, state.inventory) {
        WorkshopCalculations.calculateBusinessOverview(state)
    }
    val activeJobs = state.jobs.filter { it.status != JobStatus.DELIVERED && it.status != JobStatus.CANCELLED }
    val pendingApprovals = state.jobs.count { it.status == JobStatus.WAITING_FOR_APPROVAL }
    val waitingForParts = state.jobs.count { it.status == JobStatus.WAITING_FOR_PARTS }
    val inProgress = state.jobs.count { it.status == JobStatus.REPAIR_IN_PROGRESS }
    val completedAwaitingQcJobs = state.jobs.filter { it.status == JobStatus.REPAIR_COMPLETED && !it.adminApprovedCompletion }
    val completedAwaitingQc = completedAwaitingQcJobs.size
    val readyForDelivery = state.jobs.count { it.status == JobStatus.READY_FOR_DELIVERY }
    val lowStockParts = state.inventory.filter { it.isLowStock }
    val openPartReqs = state.partRequests.filter {
        it.status == PartRequestStatus.REQUESTED || it.status == PartRequestStatus.APPROVED
    }
    val pendingPartReqs = openPartReqs.size
    val mechanics = state.staff.filter { it.role == UserRole.MECHANIC && it.active }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // SECTION 1: BUSINESS OVERVIEW
        item {
            SectionHeader(
                title = "Business Overview",
                subtitle = state.settings.workshopName,
                actionLabel = "Invoices",
                onActionClick = onOpenInvoices
            )
        }

        item {
            // Primary Revenue Hero Card
            Surface(
                color = DeepNavy,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenInvoices() }
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Monthly Revenue", style = MaterialTheme.typography.bodySmall, color = PureWhite.copy(alpha = 0.72f))
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = WorkshopCalculations.formatInr(metrics.monthlyRevenue),
                                style = MaterialTheme.typography.displaySmall.copy(fontFamily = MonoFontFamily),
                                color = PureWhite
                            )
                        }
                        Surface(
                            color = PureWhite.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text("Today", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.75f))
                                Text(
                                    text = WorkshopCalculations.formatInr(metrics.todaysRevenue),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                    color = PureWhite
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = PureWhite.copy(alpha = 0.14f))
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HeroMiniStat("Outstanding", WorkshopCalculations.formatInr(metrics.outstandingPayments), SoftAmberBg)
                        HeroMiniStat("Parts Cost", WorkshopCalculations.formatInr(metrics.sparePartsPurchaseCost), PureWhite.copy(alpha = 0.9f))
                        HeroMiniStat("Est. Gross Profit", WorkshopCalculations.formatInr(metrics.estimatedGrossProfit), SoftGreenBg)
                    }
                }
            }
        }

        // Revenue Trend Chart (computed strictly from actual recorded payments)
        item {
            val allPayments = remember(state.invoices) { state.invoices.flatMap { it.payments } }
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("7-Day Collection Trend", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                        Text("Recorded workshop receipts (₹)", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                    }
                    StatusPill("Gross Profit Mode", MutedSteelBlue, MutedBlueSoft)
                }
                Spacer(Modifier.height(12.dp))
                if (allPayments.isEmpty()) {
                    Text(
                        "No payments recorded yet. Receipts will appear here once invoices are settled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateSecondary
                    )
                } else {
                    val cal = java.util.Calendar.getInstance()
                    val dayFormat = java.text.SimpleDateFormat("EEE", java.util.Locale.ENGLISH)
                    val entries = (6 downTo 0).map { daysAgo ->
                        val target = (cal.clone() as java.util.Calendar).apply {
                            add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
                        }
                        val y = target.get(java.util.Calendar.YEAR)
                        val d = target.get(java.util.Calendar.DAY_OF_YEAR)
                        val sum = allPayments.filter { p ->
                            val pc = java.util.Calendar.getInstance().apply { timeInMillis = p.dateMillis }
                            pc.get(java.util.Calendar.YEAR) == y && pc.get(java.util.Calendar.DAY_OF_YEAR) == d
                        }.sumOf { it.amount }
                        val label = if (daysAgo == 0) "Today" else dayFormat.format(target.time)
                        BarChartEntry(label, sum, highlight = daysAgo == 0)
                    }
                    CleanBarChart(entries = entries, height = 128.dp)
                }
            }
        }

        // NEEDS YOUR APPROVAL QUEUE (Parts Requests + Repair Completion QC)
        if (openPartReqs.isNotEmpty() || completedAwaitingQcJobs.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Needs Your Approval",
                    subtitle = "Action required on spare parts & QC completion"
                )
            }
            if (openPartReqs.isNotEmpty()) {
                item {
                    SectionCard(
                        onClick = onOpenPartRequests,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.testTag("dashboard_pending_parts_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SoftAmberBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Inventory2, contentDescription = "Pending part requests", tint = SoftAmber)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Spare Part Requests (${openPartReqs.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DeepNavy
                                )
                                Text(
                                    openPartReqs.take(3).joinToString(", ") { "${it.quantityRequested}× ${it.partName} (${it.jobId})" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill("Review", DeepNavy, MutedBlueSoft)
                        }
                    }
                }
            }
            items(completedAwaitingQcJobs.size) { idx ->
                val qcJob = completedAwaitingQcJobs[idx]
                val cust = viewModel.getCustomer(qcJob.customerId)
                val veh = viewModel.getVehicle(qcJob.vehicleId)
                SectionCard(
                    onClick = { onOpenJob(qcJob.id) },
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier.testTag("dashboard_qc_approval_card_${qcJob.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${qcJob.id} • Awaiting QC Approval",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = SoftTeal
                            )
                            Text(
                                "${veh?.model ?: "Vehicle"} (${veh?.registrationNumber ?: ""})",
                                style = MaterialTheme.typography.titleMedium,
                                color = CharcoalText
                            )
                            Text(
                                cust?.name ?: "Customer",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { viewModel.approveRepairCompletion(qcJob.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = SoftGreen),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("dashboard_approve_qc_btn_${qcJob.id}")
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Approve QC")
                        }
                    }
                }
            }
        }

        // SECTION 2: WORKSHOP OPERATIONS
        item {
            SectionHeader(
                title = "Workshop Operations",
                subtitle = "Tap any card to filter jobs",
                actionLabel = "All Jobs",
                onActionClick = { onOpenJobsFiltered(null) }
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiTile(
                        label = "Active Jobs",
                        value = "${activeJobs.size}",
                        icon = Icons.Default.DirectionsCar,
                        accentColor = DeepNavy,
                        accentBg = MutedBlueSoft,
                        onClick = { onOpenJobsFiltered(null) },
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        label = "Pending Approval",
                        value = "$pendingApprovals",
                        icon = Icons.Default.HourglassTop,
                        accentColor = SoftAmber,
                        accentBg = SoftAmberBg,
                        onClick = { onOpenJobsFiltered(JobStatus.WAITING_FOR_APPROVAL) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiTile(
                        label = "Repair in Progress",
                        value = "$inProgress",
                        icon = Icons.Default.Build,
                        accentColor = MutedSteelBlue,
                        accentBg = MutedBlueSoft,
                        onClick = { onOpenJobsFiltered(JobStatus.REPAIR_IN_PROGRESS) },
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        label = "Waiting for Parts",
                        value = "$waitingForParts",
                        icon = Icons.Default.Inventory2,
                        accentColor = SoftPurple,
                        accentBg = SoftPurpleBg,
                        subtitle = if (pendingPartReqs > 0) "$pendingPartReqs req" else null,
                        onClick = { onOpenJobsFiltered(JobStatus.WAITING_FOR_PARTS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiTile(
                        label = "Completed (QC)",
                        value = "$completedAwaitingQc",
                        icon = Icons.Default.Verified,
                        accentColor = SoftTeal,
                        accentBg = SoftTealBg,
                        onClick = { onOpenJobsFiltered(JobStatus.REPAIR_COMPLETED) },
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        label = "Ready Delivery",
                        value = "$readyForDelivery",
                        icon = Icons.Default.CheckCircle,
                        accentColor = SoftGreen,
                        accentBg = SoftGreenBg,
                        onClick = { onOpenJobsFiltered(JobStatus.READY_FOR_DELIVERY) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Low Stock Alert Banner
        if (lowStockParts.isNotEmpty()) {
            item {
                SectionCard(
                    onClick = onOpenInventoryLowStock,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SoftRedBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = "Low stock", tint = SoftRed)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Low-Stock Alerts (${lowStockParts.size})", style = MaterialTheme.typography.titleMedium, color = SoftRed)
                            Text(
                                lowStockParts.joinToString(", ") { "${it.name} (${it.availableStock})" },
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = SlateMuted)
                    }
                }
            }
        }

        // Mechanic Workload
        item {
            SectionCard {
                Text("Mechanic Workload", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                Text("Manual assignment overview", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                Spacer(Modifier.height(12.dp))
                mechanics.forEachIndexed { index, mech ->
                    val assigned = state.jobs.filter { it.assignedMechanicId == mech.id && it.status != JobStatus.CANCELLED }
                    val activeCount = assigned.count { it.status != JobStatus.DELIVERED }
                    val doneCount = assigned.count { it.status == JobStatus.DELIVERED || it.status == JobStatus.READY_FOR_DELIVERY }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mech.name, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                            Text("$activeCount active • $doneCount completed", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                        }
                        StatusPill(
                            text = "${assigned.size} total",
                            fgColor = DeepNavy,
                            bgColor = MutedBlueSoft
                        )
                    }
                    if (index < mechanics.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = DividerLight)
                    }
                }
            }
        }

        // Recent Jobs
        item {
            SectionHeader(
                title = "Recent Jobs",
                actionLabel = "View All",
                onActionClick = { onOpenJobsFiltered(null) }
            )
        }
        items(state.jobs.take(4).size) { idx ->
            val job = state.jobs[idx]
            CompactJobCard(
                job = job,
                customer = viewModel.getCustomer(job.customerId),
                vehicle = viewModel.getVehicle(job.vehicleId),
                mechanic = viewModel.getStaff(job.assignedMechanicId),
                onClick = { onOpenJob(job.id) }
            )
        }
    }
}

@Composable
private fun HeroMiniStat(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.68f))
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
            color = valueColor
        )
    }
}

@Composable
private fun ReceptionistDashboardContent(
    state: WorkshopState,
    viewModel: WorkshopViewModel,
    onOpenJob: (String) -> Unit,
    onOpenJobsFiltered: (JobStatus?) -> Unit,
    onOpenNewJob: () -> Unit,
    onOpenInvoices: () -> Unit
) {
    val awaitingApproval = state.jobs.filter { it.status == JobStatus.WAITING_FOR_APPROVAL }
    val readyDelivery = state.jobs.filter { it.status == JobStatus.READY_FOR_DELIVERY }
    val unpaidInvoices = state.invoices.filter { it.paymentStatus != PaymentStatus.PAID }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                color = DeepNavy,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Walk-In Reception Desk", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Create a job immediately without pre-registering the customer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.78f)
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onOpenNewJob,
                            colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = DeepNavy),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("reception_new_job_cta")
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("New Walk-In Job", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiTile(
                    label = "Need Approval Call",
                    value = "${awaitingApproval.size}",
                    icon = Icons.Default.PhoneInTalk,
                    accentColor = SoftAmber,
                    accentBg = SoftAmberBg,
                    onClick = { onOpenJobsFiltered(JobStatus.WAITING_FOR_APPROVAL) },
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "Ready Delivery",
                    value = "${readyDelivery.size}",
                    icon = Icons.Default.DirectionsCarFilled,
                    accentColor = SoftGreen,
                    accentBg = SoftGreenBg,
                    onClick = { onOpenJobsFiltered(JobStatus.READY_FOR_DELIVERY) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            KpiTile(
                label = "Invoices Pending Payment",
                value = "${unpaidInvoices.size}",
                icon = Icons.Default.ReceiptLong,
                accentColor = MutedSteelBlue,
                accentBg = MutedBlueSoft,
                subtitle = WorkshopCalculations.formatInr(unpaidInvoices.sumOf { it.outstandingBalance }),
                onClick = onOpenInvoices
            )
        }

        if (awaitingApproval.isNotEmpty()) {
            item { SectionHeader(title = "Estimates Waiting Customer Call", subtitle = "Call customer & record approval") }
            items(awaitingApproval.size) { idx ->
                val job = awaitingApproval[idx]
                val cust = viewModel.getCustomer(job.customerId)
                val veh = viewModel.getVehicle(job.vehicleId)
                SectionCard(onClick = { onOpenJob(job.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(job.id, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MutedSteelBlue)
                            Text(cust?.name ?: "Customer", style = MaterialTheme.typography.titleMedium, color = CharcoalText)
                            Text("${veh?.model ?: ""} • ${veh?.registrationNumber ?: ""}", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            job.latestEstimate?.let { est ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Estimate: ${WorkshopCalculations.formatInr(est.totalAmount, true)}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                                    color = DeepNavy
                                )
                            }
                        }
                        if (!cust?.phone.isNullOrBlank()) {
                            CallPhoneButton(phoneNumber = cust!!.phone)
                        }
                    }
                }
            }
        }

        item { SectionHeader(title = "Recent Workshop Jobs", actionLabel = "All Jobs", onActionClick = { onOpenJobsFiltered(null) }) }
        items(state.jobs.take(4).size) { idx ->
            val job = state.jobs[idx]
            CompactJobCard(
                job = job,
                customer = viewModel.getCustomer(job.customerId),
                vehicle = viewModel.getVehicle(job.vehicleId),
                mechanic = viewModel.getStaff(job.assignedMechanicId),
                onClick = { onOpenJob(job.id) }
            )
        }
    }
}

@Composable
private fun MechanicDashboardContent(
    state: WorkshopState,
    currentUser: StaffAccount,
    viewModel: WorkshopViewModel,
    onOpenJob: (String) -> Unit,
    onOpenJobsFiltered: (JobStatus?) -> Unit
) {
    val myJobs = state.jobs.filter { it.assignedMechanicId == currentUser.id }
    val activeMyJobs = myJobs.filter { it.status != JobStatus.DELIVERED && it.status != JobStatus.CANCELLED }
    val inProgressCount = activeMyJobs.count { it.status == JobStatus.REPAIR_IN_PROGRESS }
    val waitingPartsCount = activeMyJobs.count { it.status == JobStatus.WAITING_FOR_PARTS }
    val issuedParts = state.partRequests.count { it.requestedByName == currentUser.name && it.status == PartRequestStatus.ISSUED }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiTile(
                    label = "My Active Jobs",
                    value = "${activeMyJobs.size}",
                    icon = Icons.Default.BuildCircle,
                    accentColor = DeepNavy,
                    accentBg = MutedBlueSoft,
                    onClick = { onOpenJobsFiltered(null) },
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "In Progress",
                    value = "$inProgressCount",
                    icon = Icons.Default.Engineering,
                    accentColor = MutedSteelBlue,
                    accentBg = MutedBlueSoft,
                    onClick = { onOpenJobsFiltered(JobStatus.REPAIR_IN_PROGRESS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiTile(
                    label = "Waiting Parts",
                    value = "$waitingPartsCount",
                    icon = Icons.Default.Inventory,
                    accentColor = SoftPurple,
                    accentBg = SoftPurpleBg,
                    onClick = { onOpenJobsFiltered(JobStatus.WAITING_FOR_PARTS) },
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "Issued Parts",
                    value = "$issuedParts",
                    icon = Icons.Default.CheckBox,
                    accentColor = SoftGreen,
                    accentBg = SoftGreenBg,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SectionHeader(
                title = "Assigned Jobs Queue",
                subtitle = "Only jobs manually assigned to you appear here",
                actionLabel = "All My Jobs",
                onActionClick = { onOpenJobsFiltered(null) }
            )
        }

        if (activeMyJobs.isEmpty()) {
            item {
                SectionCard {
                    Text("No active jobs assigned yet.", style = MaterialTheme.typography.titleMedium, color = SlateSecondary)
                }
            }
        } else {
            items(activeMyJobs.size) { idx ->
                val job = activeMyJobs[idx]
                CompactJobCard(
                    job = job,
                    customer = viewModel.getCustomer(job.customerId),
                    vehicle = viewModel.getVehicle(job.vehicleId),
                    mechanic = currentUser,
                    onClick = { onOpenJob(job.id) }
                )
            }
        }
    }
}

@Composable
fun CompactJobCard(
    job: Job,
    customer: Customer?,
    vehicle: Vehicle?,
    mechanic: StaffAccount?,
    onClick: () -> Unit
) {
    SectionCard(
        onClick = onClick,
        modifier = Modifier.testTag("job_card_${job.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = job.id,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                color = MutedSteelBlue
            )
            JobStatusBadge(status = job.status)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${vehicle?.model ?: "Vehicle"} • ${vehicle?.registrationNumber ?: ""}",
            style = MaterialTheme.typography.titleMedium,
            color = CharcoalText
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${customer?.name ?: "Customer"} • ${customer?.phone ?: ""}",
            style = MaterialTheme.typography.bodySmall,
            color = SlateSecondary
        )
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = DividerLight)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PersonOutline, contentDescription = null, modifier = Modifier.size(15.dp), tint = SlateMuted)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = mechanic?.name ?: "Unassigned",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateSecondary
                )
            }
            val estAmt = job.latestEstimate?.totalAmount
            Text(
                text = if (estAmt != null) WorkshopCalculations.formatInr(estAmt) else WorkshopCalculations.formatDate(job.createdAt),
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                color = if (estAmt != null) DeepNavy else SlateMuted
            )
        }
    }
}
