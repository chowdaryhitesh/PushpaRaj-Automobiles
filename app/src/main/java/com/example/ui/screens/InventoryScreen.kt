package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.WorkshopViewModel

@Composable
fun InventoryScreen(
    state: WorkshopState,
    currentUser: StaffAccount,
    viewModel: WorkshopViewModel,
    initialLowStockOnly: Boolean = false
) {
    val isAdmin = currentUser.role == UserRole.ADMIN
    var selectedTab by remember { mutableIntStateOf(if (isAdmin) 0 else 1) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var lowStockOnly by remember(initialLowStockOnly) { mutableStateOf(initialLowStockOnly) }

    var editingPart by remember { mutableStateOf<InventoryPart?>(null) }
    var showAddPartDialog by remember { mutableStateOf(false) }
    var stockActionPart by remember { mutableStateOf<Pair<InventoryPart, StockMovementType>?>(null) }
    var showAddSupplierDialog by remember { mutableStateOf(false) }
    var showMechanicQuickRequest by remember { mutableStateOf(false) }

    val categories = remember(state.inventory) { state.inventory.map { it.category }.distinct().sorted() }
    val filteredInventory = remember(state.inventory, searchQuery, selectedCategory, lowStockOnly) {
        state.inventory.filter { part ->
            val matchQ = searchQuery.isBlank() ||
                part.name.contains(searchQuery, true) ||
                part.code.contains(searchQuery, true) ||
                part.supplierName.contains(searchQuery, true)
            val matchCat = selectedCategory == null || part.category == selectedCategory
            val matchLow = !lowStockOnly || part.isLowStock
            matchQ && matchCat && matchLow
        }
    }

    val pendingReqCount = state.partRequests.count { it.status == PartRequestStatus.REQUESTED }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        IosTopBar(
            title = if (isAdmin) "Inventory & Parts" else "Spare Parts & Usage",
            subtitle = if (isAdmin) "${state.inventory.size} parts • ${state.inventory.count { it.isLowStock }} low stock" else "Request, track issued & return unused parts",
            actions = {
                if (isAdmin) {
                    IconButton(
                        onClick = {
                            editingPart = null
                            showAddPartDialog = true
                        },
                        modifier = Modifier.testTag("add_inventory_part_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add part", tint = DeepNavy)
                    }
                } else if (currentUser.role == UserRole.MECHANIC) {
                    IconButton(
                        onClick = { showMechanicQuickRequest = true },
                        modifier = Modifier.testTag("mechanic_quick_part_req_btn")
                    ) {
                        Icon(Icons.Default.AddShoppingCart, contentDescription = "Request part", tint = DeepNavy)
                    }
                }
            }
        )

        if (isAdmin) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = PureWhite,
                contentColor = DeepNavy
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Stock") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Requests ($pendingReqCount)") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Ledger & Suppliers") })
            }
        }

        when {
            !isAdmin || selectedTab == 1 -> {
                val visibleReqs = if (currentUser.role == UserRole.MECHANIC) {
                    val myJobIds = state.jobs.filter { it.assignedMechanicId == currentUser.id }.map { it.id }.toSet()
                    state.partRequests.filter { it.jobId in myJobIds }
                } else {
                    state.partRequests
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (currentUser.role == UserRole.MECHANIC) {
                        item {
                            Button(
                                onClick = { showMechanicQuickRequest = true },
                                colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Request Spare Part for Assigned Job")
                            }
                        }
                    }
                    if (visibleReqs.isEmpty()) {
                        item { SectionCard { Text("No spare part requests yet.", color = SlateSecondary) } }
                    } else {
                        items(visibleReqs, key = { it.id }) { req ->
                            PartRequestItemCard(
                                req = req,
                                currentUserRole = currentUser.role,
                                onApprove = { viewModel.approvePartRequest(req.id) },
                                onReject = { viewModel.rejectPartRequest(req.id) },
                                onIssue = { viewModel.issuePartRequest(req.id) },
                                onRecordUsed = { qty -> viewModel.recordPartUsage(req.id, qty) },
                                onReturnUnused = { qty -> viewModel.returnUnusedPart(req.id, qty) }
                            )
                        }
                    }
                }
            }

            selectedTab == 0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IosSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Search part name, code, supplier..."
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = lowStockOnly,
                                onClick = { lowStockOnly = !lowStockOnly },
                                label = { Text("Low Stock (${state.inventory.count { it.isLowStock }})") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("All Categories") }
                            )
                        }
                        items(categories) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (filteredInventory.isEmpty()) {
                        item {
                            SectionCard {
                                Text("No spare parts in inventory", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Tap '+' above to add your workshop's spare parts with purchase and selling prices.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateSecondary
                                )
                            }
                        }
                    }
                    items(filteredInventory, key = { it.id }) { part ->
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(part.name, style = MaterialTheme.typography.titleMedium, color = CharcoalText)
                                    Text(
                                        "${part.code} • ${part.category} • ${part.supplierName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateSecondary
                                    )
                                }
                                StatusPill(
                                    text = if (part.isLowStock) "Low: ${part.availableStock}" else "Stock: ${part.availableStock}",
                                    fgColor = if (part.isLowStock) SoftRed else SoftGreen,
                                    bgColor = if (part.isLowStock) SoftRedBg else SoftGreenBg
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Purchase Cost", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                    Text(WorkshopCalculations.formatInr(part.purchasePrice), style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily), color = CharcoalText)
                                }
                                Column {
                                    Text("Invoice Selling Price", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                    Text(WorkshopCalculations.formatInr(part.sellingPrice), style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily), color = DeepNavy)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Min Level", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                    Text("${part.minStockLevel}", style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily), color = SlateSecondary)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = DividerLight)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { stockActionPart = part to StockMovementType.PURCHASE },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text("+ Purchase") }
                                OutlinedButton(
                                    onClick = { stockActionPart = part to StockMovementType.ADJUSTMENT },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Adjust") }
                                TextButton(
                                    onClick = {
                                        editingPart = part
                                        showAddPartDialog = true
                                    }
                                ) { Text("Edit") }
                            }
                        }
                    }
                }
            }

            else -> {
                // LEDGER, JOB-WISE CONSUMPTION & SUPPLIERS
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "Suppliers (${state.suppliers.size})",
                            actionLabel = "+ Add",
                            onActionClick = { showAddSupplierDialog = true }
                        )
                    }
                    items(state.suppliers, key = { it.id }) { sup ->
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(sup.name, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                    Text("${sup.city} • ${sup.phone}", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                }
                                if (sup.phone.isNotBlank()) CallPhoneButton(phoneNumber = sup.phone)
                            }
                        }
                    }

                    item { SectionHeader(title = "Stock Movement History", subtitle = "Purchases, job issuances, returns & adjustments") }
                    items(state.stockMovements, key = { it.id }) { mv ->
                        val isPositive = mv.quantityDelta >= 0
                        SectionCard(contentPadding = PaddingValues(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mv.partName, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                    Text(
                                        "${mv.type.label}${mv.jobId?.let { " • $it" } ?: ""} • ${mv.note}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateSecondary
                                    )
                                    Text(
                                        "${mv.actorName} • ${WorkshopCalculations.formatDateTime(mv.timestamp)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateMuted
                                    )
                                }
                                StatusPill(
                                    text = if (isPositive) "+${mv.quantityDelta}" else "${mv.quantityDelta}",
                                    fgColor = if (isPositive) SoftGreen else SoftRed,
                                    bgColor = if (isPositive) SoftGreenBg else SoftRedBg
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Inventory Part Dialog
    if (showAddPartDialog) {
        val existing = editingPart
        var name by remember { mutableStateOf(existing?.name.orEmpty()) }
        var code by remember { mutableStateOf(existing?.code.orEmpty()) }
        var category by remember { mutableStateOf(existing?.category ?: "Filters") }
        var purchasePrice by remember { mutableStateOf(existing?.purchasePrice?.toString().orEmpty()) }
        var sellingPrice by remember { mutableStateOf(existing?.sellingPrice?.toString().orEmpty()) }
        var stock by remember { mutableStateOf((existing?.availableStock ?: 10).toString()) }
        var minLevel by remember { mutableStateOf((existing?.minStockLevel ?: 4).toString()) }
        var supplierId by remember { mutableStateOf(existing?.supplierId ?: state.suppliers.firstOrNull()?.id.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showAddPartDialog = false },
            containerColor = PureWhite,
            title = { Text(if (existing == null) "Add Spare Part" else "Edit Spare Part", color = DeepNavy) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Part Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Part Code *") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = purchasePrice, onValueChange = { purchasePrice = it }, label = { Text("Purchase (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = sellingPrice, onValueChange = { sellingPrice = it }, label = { Text("Selling (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = stock, onValueChange = { stock = it }, label = { Text("Available Stock") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = minLevel, onValueChange = { minLevel = it }, label = { Text("Min Stock") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Text("Supplier", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                    state.suppliers.forEach { sup ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { supplierId = sup.id }
                        ) {
                            RadioButton(selected = supplierId == sup.id, onClick = { supplierId = sup.id })
                            Text(sup.name, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveInventoryPart(
                            existingId = existing?.id,
                            name = name,
                            code = code,
                            category = category,
                            purchasePrice = purchasePrice.toDoubleOrNull() ?: 0.0,
                            sellingPrice = sellingPrice.toDoubleOrNull() ?: 0.0,
                            availableStock = stock.toIntOrNull() ?: 0,
                            minStockLevel = minLevel.toIntOrNull() ?: 0,
                            supplierId = supplierId
                        )
                        showAddPartDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy)
                ) { Text("Save Part") }
            },
            dismissButton = { TextButton(onClick = { showAddPartDialog = false }) { Text("Cancel") } }
        )
    }

    // Purchase Entry / Stock Adjustment Dialog
    stockActionPart?.let { (part, type) ->
        var qtyText by remember { mutableStateOf("5") }
        var noteText by remember { mutableStateOf(if (type == StockMovementType.PURCHASE) "Supplier restock bill" else "Manual physical count adjustment") }
        AlertDialog(
            onDismissRequest = { stockActionPart = null },
            containerColor = PureWhite,
            title = { Text("${type.label}: ${part.name}", color = DeepNavy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Current stock: ${part.availableStock}", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text(if (type == StockMovementType.PURCHASE) "Purchased Quantity (+)" else "Adjustment (+/-)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Reference / Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val delta = qtyText.toIntOrNull() ?: 0
                        if (delta != 0) {
                            viewModel.recordStockEntry(part.id, delta, type, noteText)
                            stockActionPart = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy)
                ) { Text("Save Entry") }
            },
            dismissButton = { TextButton(onClick = { stockActionPart = null }) { Text("Cancel") } }
        )
    }

    if (showAddSupplierDialog) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var city by remember { mutableStateOf("Hyderabad") }
        AlertDialog(
            onDismissRequest = { showAddSupplierDialog = false },
            containerColor = PureWhite,
            title = { Text("Add Supplier", color = DeepNavy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Supplier Name *") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true)
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addSupplier(name, phone, city)
                        showAddSupplierDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy)
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddSupplierDialog = false }) { Text("Cancel") } }
        )
    }

    if (showMechanicQuickRequest) {
        val myActiveJobs = state.jobs.filter {
            it.assignedMechanicId == currentUser.id && it.status != JobStatus.DELIVERED && it.status != JobStatus.CANCELLED
        }
        var selectedJobId by remember { mutableStateOf(myActiveJobs.firstOrNull()?.id.orEmpty()) }
        var selectedPartId by remember { mutableStateOf(state.inventory.firstOrNull()?.id.orEmpty()) }
        var qtyText by remember { mutableStateOf("1") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showMechanicQuickRequest = false },
            containerColor = PureWhite,
            title = { Text("Request Part for Job", color = DeepNavy) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (myActiveJobs.isEmpty()) {
                        Text("No active assigned jobs available.", color = SlateSecondary)
                    } else {
                        Text("Select Assigned Job", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                        myActiveJobs.forEach { j ->
                            val veh = viewModel.getVehicle(j.vehicleId)
                            Surface(
                                color = if (selectedJobId == j.id) MutedBlueSoft else SubtleSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selectedJobId == j.id) DeepNavy else BorderHairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedJobId = j.id }
                            ) {
                                Text("${j.id} • ${veh?.model ?: ""}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                            }
                        }
                        Text("Select Part", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                        state.inventory.take(6).forEach { part ->
                            Surface(
                                color = if (selectedPartId == part.id) MutedBlueSoft else SubtleSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selectedPartId == part.id) DeepNavy else BorderHairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedPartId = part.id }
                            ) {
                                Text("${part.name} (Stock: ${part.availableStock})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                            }
                        }
                        OutlinedTextField(value = qtyText, onValueChange = { qtyText = it }, label = { Text("Quantity") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                if (myActiveJobs.isNotEmpty()) {
                    Button(
                        onClick = {
                            val qty = qtyText.toIntOrNull() ?: 1
                            if (selectedJobId.isNotBlank() && selectedPartId.isNotBlank()) {
                                viewModel.requestPartForJob(selectedJobId, selectedPartId, qty, notes)
                                showMechanicQuickRequest = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DeepNavy)
                    ) { Text("Submit Request") }
                }
            },
            dismissButton = { TextButton(onClick = { showMechanicQuickRequest = false }) { Text("Cancel") } }
        )
    }
}
