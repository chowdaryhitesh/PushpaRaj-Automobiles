package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.PdfDocumentGenerator
import com.example.viewmodel.WorkshopViewModel
import java.io.File

@Composable
fun MoreMenuScreen(
    state: WorkshopState,
    currentUser: StaffAccount,
    syncMeta: com.example.viewmodel.WorkshopSyncMeta,
    googleEmail: String?,
    onOpenNotifications: () -> Unit,
    onOpenInvoices: () -> Unit,
    onOpenCustomers: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchStaff: (String) -> Unit,
    onSwitchWorkshop: () -> Unit,
    onResetDemo: () -> Unit,
    onLogout: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val unread = state.notifications.count { it.targetRole == currentUser.role && !it.isRead }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var confirmResetChecked by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        IosTopBar(title = "More", subtitle = state.settings.workshopName)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cloud Multi-Device Sync Card
            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = SoftGreen, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Multi-Device Cloud Sync", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                        }
                        when (val st = syncMeta.status) {
                            is com.example.viewmodel.CloudSyncStatus.Live -> StatusPill(
                                text = if (st.isFromCache) "Offline Cache" else "Live Sync",
                                fgColor = if (st.isFromCache) SoftAmber else SoftGreen,
                                bgColor = if (st.isFromCache) SoftAmberBg else SoftGreenBg
                            )
                            is com.example.viewmodel.CloudSyncStatus.Loading -> StatusPill("Syncing...", MutedSteelBlue, MutedBlueSoft)
                            is com.example.viewmodel.CloudSyncStatus.Error -> StatusPill("Sync Issue", SoftRed, SoftRedBg)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Surface(
                        color = SubtleSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("WORKSHOP SYNC CODE", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                Text(
                                    text = syncMeta.joinCode,
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = DeepNavy
                                )
                                Text(
                                    text = "${syncMeta.memberCount} connected Google account(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateSecondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Workshop Sync Code", syncMeta.joinCode))
                                        onMessage("Sync Code ${syncMeta.joinCode} copied to clipboard.")
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("copy_sync_code_btn")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy sync code", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy")
                                }
                                Button(
                                    onClick = {
                                        val shareText = "Join ${state.settings.workshopName} live multi-device sync!\n" +
                                            "Workshop Sync Code: ${syncMeta.joinCode}\n" +
                                            "Open PushpaRaj Automobiles -> Sign in with Google -> Join Existing Workshop -> Enter ${syncMeta.joinCode}."
                                        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(android.content.Intent.createChooser(sendIntent, "Share Workshop Sync Code"))
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("share_sync_code_btn")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Share sync code", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share")
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Share this code with your Receptionist and Mechanic phones so everyone sees the exact same jobs, parts requests, and invoices live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateSecondary
                    )
                    if (!googleEmail.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Signed in as $googleEmail", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                    }
                }
            }

            // Profile Card
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(DeepNavy),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                currentUser.name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString(""),
                                color = PureWhite,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(currentUser.name, style = MaterialTheme.typography.titleLarge, color = DeepNavy)
                            Text(currentUser.role.displayName, style = MaterialTheme.typography.bodySmall, color = MutedSteelBlue)
                            val phoneSuffix = currentUser.phone.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                            Text("PIN configured$phoneSuffix", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = SlateMuted)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Quick Switch Staff Login (On This Device)", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                    Spacer(Modifier.height(8.dp))
                    val activeStaff = state.staff.filter { it.active }
                    val mgmt = activeStaff.filter { it.role != UserRole.MECHANIC }
                    val mechs = activeStaff.filter { it.role == UserRole.MECHANIC }
                    if (mgmt.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            mgmt.forEach { acc ->
                                FilterChip(
                                    selected = currentUser.id == acc.id,
                                    onClick = { onSwitchStaff(acc.id) },
                                    label = { Text(acc.name, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    if (mechs.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        mechs.chunked(3).forEach { chunk ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                chunk.forEach { acc ->
                                    FilterChip(
                                        selected = currentUser.id == acc.id,
                                        onClick = { onSwitchStaff(acc.id) },
                                        label = { Text(acc.name, maxLines = 1) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }

            // Navigation Links
            item {
                SectionCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    MoreMenuRow(
                        icon = Icons.Default.Notifications,
                        title = "Notification Centre",
                        subtitle = if (unread > 0) "$unread unread alerts" else "All caught up",
                        badgeText = if (unread > 0) "$unread" else null,
                        onClick = onOpenNotifications,
                        testTag = "more_notifications"
                    )
                    HorizontalDivider(color = DividerLight)
                    if (currentUser.role != UserRole.MECHANIC) {
                        MoreMenuRow(
                            icon = Icons.Default.ReceiptLong,
                            title = "Invoices & Payments",
                            subtitle = "${state.invoices.size} invoice(s) • Track cash/UPI/card receipts",
                            onClick = onOpenInvoices,
                            testTag = "more_invoices"
                        )
                        HorizontalDivider(color = DividerLight)
                        MoreMenuRow(
                            icon = Icons.Default.People,
                            title = "Customers & Vehicles",
                            subtitle = "${state.customers.size} customers • ${state.vehicles.size} vehicles",
                            onClick = onOpenCustomers,
                            testTag = "more_customers"
                        )
                    }
                    if (currentUser.role == UserRole.ADMIN) {
                        HorizontalDivider(color = DividerLight)
                        MoreMenuRow(
                            icon = Icons.Default.Settings,
                            title = "Workshop, GST & Staff PIN Settings",
                            subtitle = "GST ${state.settings.defaultGstPercent.toInt()}% • Tolerance ${state.settings.extraCostTolerancePercent.toInt()}% • ${state.staff.size} staff",
                            onClick = onOpenSettings,
                            testTag = "more_settings"
                        )
                    }
                }
            }

            // Cloud & Session Controls
            item {
                SectionCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    MoreMenuRow(
                        icon = Icons.Default.SwapHoriz,
                        title = "Switch or Join Another Workshop",
                        subtitle = "Connect to a different Workshop Sync Code",
                        onClick = onSwitchWorkshop,
                        testTag = "more_switch_workshop"
                    )
                    if (currentUser.role == UserRole.ADMIN) {
                        HorizontalDivider(color = DividerLight)
                        MoreMenuRow(
                            icon = Icons.Default.RestartAlt,
                            title = "Clear All Workshop Cloud Data",
                            subtitle = "Wipe operational records across synced devices (audit logs retained)",
                            isDestructive = true,
                            onClick = {
                                confirmResetChecked = false
                                showResetConfirmDialog = true
                            },
                            testTag = "more_reset_demo"
                        )
                    }
                    HorizontalDivider(color = DividerLight)
                    MoreMenuRow(
                        icon = Icons.Default.Lock,
                        title = "Lock / Switch Staff PIN",
                        subtitle = "Return to Staff PIN entry screen (stays synced)",
                        onClick = onLogout,
                        testTag = "more_logout"
                    )
                    HorizontalDivider(color = DividerLight)
                    MoreMenuRow(
                        icon = Icons.Default.Logout,
                        title = "Sign Out Google Account",
                        subtitle = "Disconnect this device from cloud sync",
                        isDestructive = true,
                        onClick = onSignOutGoogle,
                        testTag = "more_google_sign_out"
                    )
                }
            }
        }
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            containerColor = PureWhite,
            icon = {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = SoftRed
                )
            },
            title = {
                Text(
                    text = "Clear All Workshop Cloud Data?",
                    color = SoftRed,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "This permanently deletes all customers, vehicles, jobs, inventory items, part requests, invoices, and notifications across every synced device for this workshop. Append-only stock movement audit logs are retained.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CharcoalText
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { confirmResetChecked = !confirmResetChecked }
                    ) {
                        Checkbox(
                            checked = confirmResetChecked,
                            onCheckedChange = { confirmResetChecked = it },
                            colors = CheckboxDefaults.colors(checkedColor = SoftRed)
                        )
                        Text(
                            text = "I understand this action cannot be undone",
                            style = MaterialTheme.typography.bodySmall,
                            color = CharcoalText
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirmDialog = false
                        confirmResetChecked = false
                        onResetDemo()
                    },
                    enabled = confirmResetChecked,
                    colors = ButtonDefaults.buttonColors(containerColor = SoftRed)
                ) {
                    Text("Clear All Data")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showResetConfirmDialog = false
                        confirmResetChecked = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MoreMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    isDestructive: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (isDestructive) SoftRed else DeepNavy,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (isDestructive) SoftRed else CharcoalText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
        }
        if (badgeText != null) {
            StatusPill(badgeText, PureWhite, SoftRed)
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = SlateMuted)
    }
}

@Composable
fun NotificationsScreen(
    state: WorkshopState,
    currentUser: StaffAccount,
    viewModel: WorkshopViewModel,
    onOpenJob: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val roleNotifs = state.notifications.filter { it.targetRole == currentUser.role }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
            .navigationBarsPadding()
    ) {
        IosTopBar(
            title = "Notifications",
            subtitle = "${currentUser.role.shortLabel} alerts",
            onBack = onBack,
            actions = {
                TextButton(onClick = { viewModel.markAllNotificationsRead(currentUser.role) }) {
                    Text("Mark All Read", color = MutedSteelBlue)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (roleNotifs.isEmpty()) {
                item { SectionCard { Text("No notifications yet.", color = SlateSecondary) } }
            } else {
                items(roleNotifs, key = { it.id }) { notif ->
                    SectionCard(
                        onClick = {
                            viewModel.markNotificationRead(notif.id)
                            notif.jobId?.let { onOpenJob(it) }
                        }
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            if (!notif.isRead) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp, end = 10.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MutedSteelBlue)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    notif.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (notif.isRead) CharcoalText else DeepNavy,
                                    fontWeight = if (notif.isRead) FontWeight.Medium else FontWeight.Bold
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(notif.message, style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                Spacer(Modifier.height(4.dp))
                                Text(WorkshopCalculations.formatDateTime(notif.timestamp), style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InvoicesListScreen(
    state: WorkshopState,
    currentUser: StaffAccount,
    viewModel: WorkshopViewModel,
    onOpenJob: (String) -> Unit,
    onBack: () -> Unit,
    onMessage: (String) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var statusFilter by remember { mutableStateOf<PaymentStatus?>(null) }
    var paymentTarget by remember { mutableStateOf<Invoice?>(null) }
    var previewPdf by remember { mutableStateOf<Pair<File, String>?>(null) }

    val filtered = remember(state.invoices, statusFilter) {
        if (statusFilter == null) state.invoices
        else state.invoices.filter { it.paymentStatus == statusFilter }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
            .navigationBarsPadding()
    ) {
        IosTopBar(
            title = "Invoices & Payments",
            subtitle = "${filtered.size} invoice(s)",
            onBack = onBack
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("All") })
            PaymentStatus.entries.forEach { st ->
                FilterChip(
                    selected = statusFilter == st,
                    onClick = { statusFilter = if (statusFilter == st) null else st },
                    label = { Text(st.label) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    SectionCard {
                        Text("No invoices generated yet", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Invoices will appear here once generated from a job card.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateSecondary
                        )
                    }
                }
            }
            items(filtered, key = { it.id }) { inv ->
                val job = state.jobs.find { it.id == inv.jobId }
                val cust = job?.let { viewModel.getCustomer(it.customerId) }
                val veh = job?.let { viewModel.getVehicle(it.vehicleId) }

                SectionCard(onClick = { onOpenJob(inv.jobId) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(inv.id, style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily), color = DeepNavy)
                            Text("${inv.jobId} • ${cust?.name ?: ""} (${veh?.registrationNumber ?: ""})", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                        }
                        PaymentStatusBadge(inv.paymentStatus)
                    }
                    Spacer(Modifier.height(10.dp))
                    MoneyRow("Grand Total (incl. GST)", inv.grandTotal)
                    MoneyRow("Paid", inv.amountReceived)
                    MoneyRow("Outstanding Balance", inv.outstandingBalance, highlight = true)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val file = PdfDocumentGenerator.generateInvoicePdf(context, state.settings, inv, job, cust, veh)
                                previewPdf = file to "Invoice ${inv.id}"
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("PDF")
                        }
                        if (currentUser.role != UserRole.MECHANIC && inv.outstandingBalance > 0.5) {
                            Button(
                                onClick = { paymentTarget = inv },
                                colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                modifier = Modifier.weight(1.2f)
                            ) { Text("Record Payment") }
                        }
                    }
                }
            }
        }
    }

    paymentTarget?.let { inv ->
        RecordPaymentDialog(
            invoice = inv,
            onDismiss = { paymentTarget = null },
            onRecord = { amt, method, note, adv ->
                viewModel.recordPayment(inv.id, amt, method, note, adv)
                paymentTarget = null
            }
        )
    }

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
fun SettingsScreen(
    state: WorkshopState,
    viewModel: WorkshopViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var name by remember { mutableStateOf(state.settings.workshopName) }
    var address by remember { mutableStateOf(state.settings.workshopAddress) }
    var phone by remember { mutableStateOf(state.settings.contactNumber) }
    var gstin by remember { mutableStateOf(state.settings.gstin) }
    var gstEnabled by remember { mutableStateOf(state.settings.gstEnabled) }
    var gstPercent by remember { mutableStateOf(state.settings.defaultGstPercent.toString()) }
    var gstType by remember { mutableStateOf(state.settings.defaultGstType) }
    var tolerance by remember { mutableStateOf(state.settings.extraCostTolerancePercent.toString()) }

    var editingStaff by remember { mutableStateOf<StaffAccount?>(null) }
    var showStaffDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
            .navigationBarsPadding()
    ) {
        IosTopBar(
            title = "Workshop Settings",
            subtitle = "GST, tolerance limit & staff PINs",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionCard {
                Text("Workshop Identity", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Workshop Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Workshop Address") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Contact Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = gstin, onValueChange = { gstin = it.uppercase() }, label = { Text("GSTIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }

            SectionCard {
                Text("GST & Tolerance Configuration", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Default GST", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = gstEnabled, onCheckedChange = { gstEnabled = it })
                }
                if (gstEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = gstType == GstType.CGST_SGST, onClick = { gstType = GstType.CGST_SGST }, label = { Text("CGST + SGST") })
                        FilterChip(selected = gstType == GstType.IGST, onClick = { gstType = GstType.IGST }, label = { Text("IGST") })
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = gstPercent, onValueChange = { gstPercent = it }, label = { Text("Default GST Rate (%)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = tolerance,
                    onValueChange = { tolerance = it },
                    label = { Text("Extra-Cost Tolerance Limit (%)") },
                    supportingText = { Text("Additional costs beyond this percentage require a revised estimate and renewed customer approval.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        viewModel.updateSettings(
                            WorkshopSettings(
                                workshopName = name.trim().ifBlank { state.settings.workshopName },
                                workshopAddress = address.trim(),
                                contactNumber = phone.trim(),
                                gstin = gstin.trim(),
                                gstEnabled = gstEnabled,
                                defaultGstPercent = gstPercent.toDoubleOrNull() ?: 18.0,
                                defaultGstType = gstType,
                                extraCostTolerancePercent = tolerance.toDoubleOrNull() ?: 10.0
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_settings_btn")
                ) { Text("Save Workshop Settings") }
            }

            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Staff Logins & PINs", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                        Text(
                            "${state.staff.count { it.role == UserRole.ADMIN }} Admin • ${state.staff.count { it.role == UserRole.RECEPTIONIST }} Receptionist • ${state.staff.count { it.role == UserRole.MECHANIC }} Mechanics",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateSecondary
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            editingStaff = null
                            showStaffDialog = true
                        }
                    ) { Text("+ Add Staff") }
                }
                Spacer(Modifier.height(10.dp))
                val groupedRoles = listOf(
                    "Admin" to state.staff.filter { it.role == UserRole.ADMIN },
                    "Receptionist" to state.staff.filter { it.role == UserRole.RECEPTIONIST },
                    "Mechanics" to state.staff.filter { it.role == UserRole.MECHANIC }
                )
                groupedRoles.forEach { (groupTitle, members) ->
                    if (members.isNotEmpty()) {
                        Text(
                            text = "${groupTitle.uppercase()} (${members.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                        )
                        members.forEach { acc ->
                            Surface(
                                color = SubtleSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, BorderHairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .clickable {
                                        editingStaff = acc
                                        showStaffDialog = true
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(acc.name, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                        Text(acc.role.displayName, style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                    }
                                    StatusPill("PIN ••••", DeepNavy, MutedBlueSoft)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStaffDialog) {
        val existing = editingStaff
        var sName by remember { mutableStateOf(existing?.name.orEmpty()) }
        var sRole by remember { mutableStateOf(existing?.role ?: UserRole.MECHANIC) }
        var sPin by remember { mutableStateOf(existing?.pin.orEmpty()) }
        var sPhone by remember { mutableStateOf(existing?.phone.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showStaffDialog = false },
            containerColor = PureWhite,
            title = { Text(if (existing == null) "Add Staff Member" else "Edit Staff & PIN", color = DeepNavy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sName, onValueChange = { sName = it }, label = { Text("Full Name *") }, singleLine = true)
                    OutlinedTextField(value = sPin, onValueChange = { if (it.length <= 4) sPin = it }, label = { Text("4-Digit PIN *") }, singleLine = true)
                    OutlinedTextField(value = sPhone, onValueChange = { sPhone = it }, label = { Text("Phone Number") }, singleLine = true)
                    Text("Role", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UserRole.entries.forEach { r ->
                            FilterChip(selected = sRole == r, onClick = { sRole = r }, label = { Text(r.shortLabel) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveStaffAccount(existing?.id, sName, sRole, sPin, sPhone)
                        showStaffDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy)
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showStaffDialog = false }) { Text("Cancel") } }
        )
    }
}
