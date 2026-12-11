package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.IosSearchBar
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.*

@Composable
fun PartRequestItemCard(
    req: PartRequest,
    inventoryPart: InventoryPart?,
    currentUserRole: UserRole,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onIssue: () -> Unit,
    onRestockAndIssue: () -> Unit,
    onRecordUsed: (Int) -> Unit,
    onReturnUnused: (Int) -> Unit
) {
    val (fg, bg) = when (req.status) {
        PartRequestStatus.REQUESTED -> SoftAmber to SoftAmberBg
        PartRequestStatus.APPROVED -> MutedSteelBlue to MutedBlueSoft
        PartRequestStatus.ISSUED -> SoftGreen to SoftGreenBg
        PartRequestStatus.REJECTED -> SoftRed to SoftRedBg
    }

    val isCustomOrMissing = req.isCustomPart || inventoryPart == null
    val hasEnoughStock = inventoryPart != null && inventoryPart.availableStock >= req.quantityRequested

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(req.partName, style = MaterialTheme.typography.titleMedium, color = CharcoalText)
                Text(
                    "${req.partCode} • Job: ${req.jobId}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MutedSteelBlue
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(req.status.label, fg, bg)
        }

        Spacer(Modifier.height(8.dp))

        // Live stock / custom part indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isCustomOrMissing) {
                StatusPill("Custom / Non-Stocked", SoftPurple, SoftPurpleBg)
            } else {
                val stockOk = inventoryPart!!.availableStock >= req.quantityRequested
                StatusPill(
                    text = "In Stock: ${inventoryPart.availableStock}",
                    fgColor = if (stockOk) SoftGreen else SoftRed,
                    bgColor = if (stockOk) SoftGreenBg else SoftRedBg
                )
            }
            Text(
                text = if (req.unitSellingPrice > 0) {
                    "Sell: ${WorkshopCalculations.formatInr(req.unitSellingPrice)}"
                } else {
                    "Price TBD"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = DeepNavy
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            "Requested: ${req.quantityRequested} • Issued: ${req.quantityIssued} • Used: ${req.quantityUsed} • Returned: ${req.quantityReturned}",
            style = MaterialTheme.typography.bodySmall,
            color = SlateSecondary
        )
        Text(
            "Requested by ${req.requestedByName}${req.approvedByName?.let { " • Reviewed by $it" } ?: ""}",
            style = MaterialTheme.typography.bodySmall,
            color = SlateSecondary
        )
        if (req.notes.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text("Note: ${req.notes}", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
        }

        // Admin Controls: Clear, non-wrapping layout with live stock awareness
        if (currentUserRole == UserRole.ADMIN &&
            (req.status == PartRequestStatus.REQUESTED || req.status == PartRequestStatus.APPROVED)
        ) {
            Spacer(Modifier.height(10.dp))
            if (!isCustomOrMissing && !hasEnoughStock) {
                Surface(
                    color = SoftRedBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Insufficient stock (${inventoryPart?.availableStock ?: 0} available, ${req.quantityRequested} needed). Restock & Issue or Approve first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Primary full-width action
                when {
                    !isCustomOrMissing && hasEnoughStock -> {
                        Button(
                            onClick = onIssue,
                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("issue_part_btn_${req.id}")
                        ) {
                            Icon(Icons.Default.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (req.status == PartRequestStatus.REQUESTED) "Approve & Issue Part" else "Issue Part (Deduct Stock)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    isCustomOrMissing -> {
                        Button(
                            onClick = onRestockAndIssue,
                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("issue_part_btn_${req.id}")
                        ) {
                            Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (req.status == PartRequestStatus.REQUESTED) "Approve, Price & Issue" else "Set Price / Add & Issue",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    else -> {
                        Button(
                            onClick = onRestockAndIssue,
                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("restock_issue_part_btn_${req.id}")
                        ) {
                            Icon(Icons.Default.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Restock & Issue Part", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Secondary row: Approve Only (if REQUESTED) + Reject
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (req.status == PartRequestStatus.REQUESTED) {
                        OutlinedButton(
                            onClick = onApprove,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("approve_part_btn_${req.id}")
                        ) {
                            Text("Approve Only", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    OutlinedButton(
                        onClick = onReject,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("reject_part_btn_${req.id}")
                    ) {
                        Text("Reject", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Mechanic / Admin Controls: Record Usage & Return Unused Parts
        if ((currentUserRole == UserRole.MECHANIC || currentUserRole == UserRole.ADMIN) && req.status == PartRequestStatus.ISSUED) {
            val maxUsable = req.quantityIssued - req.quantityReturned
            val returnable = req.unusedReturnableQuantity
            if (req.quantityUsed < maxUsable || returnable > 0) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (req.quantityUsed < maxUsable) {
                        OutlinedButton(
                            onClick = { onRecordUsed(maxUsable) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Mark Used ($maxUsable)", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (returnable > 0) {
                        OutlinedButton(
                            onClick = { onReturnUnused(returnable) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftAmber),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("return_unused_btn_${req.id}")
                        ) { Text("Return ($returnable)", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
    }
}

@Composable
fun RequestPartDialog(
    inventory: List<InventoryPart>,
    selectableJobs: List<Pair<String, String>>? = null,
    onDismiss: () -> Unit,
    onSubmitInventory: (jobId: String?, partId: String, qty: Int, notes: String) -> Unit,
    onSubmitCustom: (jobId: String?, partName: String, partCode: String, qty: Int, sellingPrice: Double, notes: String) -> Unit
) {
    // Default to Custom Part when inventory is empty so staff are never stuck on an empty screen!
    var useCustomPart by remember(inventory.isEmpty()) { mutableStateOf(inventory.isEmpty()) }
    var selectedJobId by remember(selectableJobs) { mutableStateOf(selectableJobs?.firstOrNull()?.first.orEmpty()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedPartId by remember(inventory) { mutableStateOf(inventory.firstOrNull()?.id.orEmpty()) }

    var customPartName by remember { mutableStateOf("") }
    var customPartCode by remember { mutableStateOf("") }
    var customSellingPrice by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val filteredInventory = remember(inventory, searchQuery) {
        if (searchQuery.isBlank()) inventory
        else inventory.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.code.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = { Text("Request Spare Part", color = DeepNavy) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectableJobs != null) {
                    if (selectableJobs.isEmpty()) {
                        Surface(color = SoftAmberBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No active jobs available. Create a job or ask Admin to assign you to an active job first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Text("Select Job", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            selectableJobs.forEach { (jobId, label) ->
                                val chosen = selectedJobId == jobId
                                Surface(
                                    color = if (chosen) MutedBlueSoft else SubtleSurface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (chosen) DeepNavy else BorderHairline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedJobId = jobId
                                            validationError = null
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(label, style = MaterialTheme.typography.bodySmall, color = CharcoalText, modifier = Modifier.weight(1f))
                                        RadioButton(selected = chosen, onClick = { selectedJobId = jobId })
                                    }
                                }
                            }
                        }
                    }
                }

                if (selectableJobs == null || selectableJobs.isNotEmpty()) {
                    // Source Mode Toggle: From Inventory vs Custom Part
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !useCustomPart,
                            onClick = {
                                useCustomPart = false
                                validationError = null
                            },
                            label = { Text("Inventory (${inventory.size})") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("request_part_mode_inventory")
                        )
                        FilterChip(
                            selected = useCustomPart,
                            onClick = {
                                useCustomPart = true
                                validationError = null
                            },
                            label = { Text("Custom Part") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("request_part_mode_custom")
                        )
                    }

                    if (!useCustomPart) {
                        if (inventory.isEmpty()) {
                            Surface(color = MutedBlueSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "No parts are in Inventory yet.",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DeepNavy
                                    )
                                    Text(
                                        "Switch to 'Custom Part' to request any part by name now, or ask Admin to add parts in Inventory.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateSecondary
                                    )
                                    TextButton(
                                        onClick = { useCustomPart = true },
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text("Enter Custom Part Instead →", color = DeepNavy, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        } else {
                            IosSearchBar(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                placeholder = "Search part name or code..."
                            )
                            if (filteredInventory.isEmpty()) {
                                Text("No matching parts found.", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    filteredInventory.forEach { part ->
                                        val chosen = part.id == selectedPartId
                                        Surface(
                                            color = if (chosen) MutedBlueSoft else SubtleSurface,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, if (chosen) DeepNavy else BorderHairline),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedPartId = part.id
                                                    validationError = null
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(part.name, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                                    Text(
                                                        "${part.code} • Stock: ${part.availableStock} • ${WorkshopCalculations.formatInr(part.sellingPrice)}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (part.availableStock <= 0) SoftRed else SlateSecondary
                                                    )
                                                }
                                                RadioButton(selected = chosen, onClick = { selectedPartId = part.id })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(color = SubtleSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "Request a non-stocked or special-order spare part. Admin can approve, set price, or add it to Inventory when issuing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateSecondary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        OutlinedTextField(
                            value = customPartName,
                            onValueChange = {
                                customPartName = it
                                validationError = null
                            },
                            label = { Text("Part Name *") },
                            placeholder = { Text("e.g. Front Brake Pad Set") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_part_name_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customPartCode,
                                onValueChange = { customPartCode = it },
                                label = { Text("Part Code") },
                                placeholder = { Text("Optional") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customSellingPrice,
                                onValueChange = { customSellingPrice = it },
                                label = { Text("Est. Price (₹)") },
                                placeholder = { Text("0") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = {
                                qtyText = it
                                validationError = null
                            },
                            label = { Text("Quantity *") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.45f)
                                .testTag("request_part_qty_input")
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Notes") },
                            placeholder = { Text("Optional") },
                            singleLine = true,
                            modifier = Modifier.weight(0.55f)
                        )
                    }

                    validationError?.let { err ->
                        Surface(color = SoftRedBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftRed,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (selectableJobs == null || selectableJobs.isNotEmpty()) {
                Button(
                    onClick = {
                        val qty = qtyText.toIntOrNull()
                        if (selectableJobs != null && selectedJobId.isBlank()) {
                            validationError = "Please select a job."
                            return@Button
                        }
                        if (qty == null || qty <= 0) {
                            validationError = "Enter a valid quantity of at least 1."
                            return@Button
                        }
                        if (useCustomPart) {
                            if (customPartName.isBlank()) {
                                validationError = "Please enter the spare part name."
                                return@Button
                            }
                            val price = customSellingPrice.toDoubleOrNull() ?: 0.0
                            if (price < 0) {
                                validationError = "Estimated price cannot be negative."
                                return@Button
                            }
                            onSubmitCustom(
                                if (selectableJobs != null) selectedJobId else null,
                                customPartName,
                                customPartCode,
                                qty,
                                price,
                                notes
                            )
                        } else {
                            if (selectedPartId.isBlank()) {
                                validationError = "Select a part from Inventory or switch to Custom Part."
                                return@Button
                            }
                            onSubmitInventory(
                                if (selectableJobs != null) selectedJobId else null,
                                selectedPartId,
                                qty,
                                notes
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                    modifier = Modifier.testTag("submit_part_request_btn")
                ) { Text("Submit Request") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun RestockAndIssuePartDialog(
    req: PartRequest,
    inventoryPart: InventoryPart?,
    onDismiss: () -> Unit,
    onConfirm: (purchaseQty: Int, purchasePrice: Double, sellingPrice: Double, addToInventory: Boolean) -> Unit
) {
    val isTracked = inventoryPart != null
    val deficit = if (isTracked) (req.quantityRequested - inventoryPart!!.availableStock).coerceAtLeast(1) else req.quantityRequested
    var purchaseQtyText by remember { mutableStateOf(deficit.toString()) }
    var purchasePriceText by remember {
        mutableStateOf(
            (inventoryPart?.purchasePrice ?: req.unitPurchasePrice).takeIf { it > 0 }?.toString() ?: ""
        )
    }
    var sellingPriceText by remember {
        mutableStateOf(
            (inventoryPart?.sellingPrice ?: req.unitSellingPrice).takeIf { it > 0 }?.toString() ?: ""
        )
    }
    var addToInventory by remember { mutableStateOf(!isTracked) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Text(
                if (isTracked) "Restock & Issue Part" else "Approve & Issue Custom Part",
                color = DeepNavy
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(color = SubtleSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(req.partName, style = MaterialTheme.typography.titleSmall, color = DeepNavy)
                        Text(
                            if (isTracked) {
                                "Requested: ${req.quantityRequested} • Current Stock: ${inventoryPart!!.availableStock}"
                            } else {
                                "Requested: ${req.quantityRequested} • Custom / Non-Stocked Part"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateSecondary
                        )
                    }
                }

                if (!isTracked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { addToInventory = !addToInventory },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = addToInventory, onCheckedChange = { addToInventory = it })
                        Column {
                            Text("Add to Workshop Inventory", style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                            Text("Save this part to Inventory for future jobs", style = MaterialTheme.typography.labelSmall, color = SlateSecondary)
                        }
                    }
                }

                if (isTracked || addToInventory) {
                    OutlinedTextField(
                        value = purchaseQtyText,
                        onValueChange = {
                            purchaseQtyText = it
                            validationError = null
                        },
                        label = { Text(if (isTracked) "Purchase / Restock Qty *" else "Initial Purchase Qty *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchasePriceText,
                        onValueChange = { purchasePriceText = it },
                        label = { Text("Purchase (₹)") },
                        placeholder = { Text("0") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellingPriceText,
                        onValueChange = { sellingPriceText = it },
                        label = { Text("Selling (₹)") },
                        placeholder = { Text("0") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                validationError?.let { err ->
                    Surface(color = SoftRedBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = SoftRed, modifier = Modifier.padding(8.dp))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = purchaseQtyText.toIntOrNull() ?: 0
                    val pPrice = purchasePriceText.toDoubleOrNull() ?: 0.0
                    val sPrice = sellingPriceText.toDoubleOrNull() ?: 0.0
                    if ((isTracked || addToInventory) && qty <= 0) {
                        validationError = "Purchase quantity must be at least 1."
                        return@Button
                    }
                    if (isTracked && (inventoryPart!!.availableStock + qty) < req.quantityRequested) {
                        validationError = "Restock at least $deficit unit(s) to cover this request."
                        return@Button
                    }
                    if (!isTracked && addToInventory && qty < req.quantityRequested) {
                        validationError = "Initial purchase quantity must be at least ${req.quantityRequested}."
                        return@Button
                    }
                    if (pPrice < 0 || sPrice < 0) {
                        validationError = "Prices must be valid non-negative numbers."
                        return@Button
                    }
                    onConfirm(qty, pPrice, sPrice, addToInventory)
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                modifier = Modifier.testTag("confirm_restock_issue_btn")
            ) { Text("Confirm & Issue") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
