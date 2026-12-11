package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import java.util.UUID

@Composable
fun EstimateBuilderDialog(
    settings: WorkshopSettings,
    inventory: List<InventoryPart>,
    existingEstimate: EstimateRevision?,
    isRevisionForTolerance: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        labourItems: List<LabourItem>,
        partItems: List<EstimatePartItem>,
        additionalCharges: Double,
        additionalTaxable: Boolean,
        gstEnabled: Boolean,
        gstType: GstType,
        gstPercent: Double,
        revisionReason: String
    ) -> Unit
) {
    val labourItems = remember {
        mutableStateListOf<LabourItem>().apply {
            if (existingEstimate != null) addAll(existingEstimate.labourItems)
            else add(LabourItem("L-${UUID.randomUUID().toString().take(5)}", "General Inspection & Service Labour", 1.0, 1200.0, true))
        }
    }
    val partItems = remember {
        mutableStateListOf<EstimatePartItem>().apply {
            if (existingEstimate != null) addAll(existingEstimate.partItems)
        }
    }

    var labourDesc by remember { mutableStateOf("") }
    var labourQty by remember { mutableStateOf("1") }
    var labourRate by remember { mutableStateOf("") }
    var labourTaxable by remember { mutableStateOf(true) }

    var showPartPicker by remember { mutableStateOf(false) }
    var additionalText by remember { mutableStateOf(existingEstimate?.additionalCharges?.takeIf { it > 0 }?.toString() ?: "") }
    var additionalTaxable by remember { mutableStateOf(existingEstimate?.additionalChargesTaxable ?: true) }
    var gstEnabled by remember { mutableStateOf(existingEstimate?.gstEnabled ?: settings.gstEnabled) }
    var gstType by remember { mutableStateOf(existingEstimate?.gstType ?: settings.defaultGstType) }
    var gstPercentText by remember { mutableStateOf((existingEstimate?.gstPercent ?: settings.defaultGstPercent).toString()) }
    var revisionReason by remember {
        mutableStateOf(if (isRevisionForTolerance) "Additional repair cost exceeded ${settings.extraCostTolerancePercent.toInt()}% tolerance limit" else "")
    }

    val additionalVal = additionalText.toDoubleOrNull() ?: 0.0
    val gstPercent = gstPercentText.toDoubleOrNull() ?: settings.defaultGstPercent
    val previewCalc = WorkshopCalculations.calculateTaxAndTotals(
        labourItems = labourItems,
        partItems = partItems,
        additionalCharges = additionalVal,
        additionalChargesTaxable = additionalTaxable,
        discount = 0.0,
        gstEnabled = gstEnabled,
        gstType = gstType,
        gstPercent = gstPercent
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = CanvasBackground,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                IosTopBar(
                    title = if (existingEstimate == null) "Prepare Estimate" else "Revised Estimate (v${existingEstimate.versionNumber + 1})",
                    subtitle = "Manual labour + spare parts selling prices",
                    onBack = onDismiss
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (existingEstimate != null) {
                        SectionCard {
                            Text("Revision Reason", style = MaterialTheme.typography.titleSmall, color = DeepNavy)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = revisionReason,
                                onValueChange = { revisionReason = it },
                                placeholder = { Text("Why is a revised estimate required?") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }

                    // LABOUR ITEMS (Manual Entry — no fixed service catalogue)
                    SectionCard {
                        Text("Labour Charges (Manual Entry)", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                        Spacer(Modifier.height(8.dp))
                        labourItems.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.description, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                    Text(
                                        "Qty/Hrs: ${item.quantity} × ${WorkshopCalculations.formatInr(item.unitPrice)} • ${if (item.taxApplicable) "Taxable" else "Non-Taxable"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateSecondary
                                    )
                                }
                                Text(
                                    WorkshopCalculations.formatInr(item.lineTotal),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                    color = DeepNavy
                                )
                                IconButton(onClick = { labourItems.removeAt(idx) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = SoftRed)
                                }
                            }
                            HorizontalDivider(color = DividerLight)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = labourDesc,
                            onValueChange = { labourDesc = it },
                            label = { Text("Labour Description") },
                            placeholder = { Text("e.g. Brake Overhaul / Wheel Alignment") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = labourQty,
                                onValueChange = { labourQty = it },
                                label = { Text("Qty / Hrs") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = labourRate,
                                onValueChange = { labourRate = it },
                                label = { Text("Rate (₹)") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = labourTaxable, onCheckedChange = { labourTaxable = it })
                                Text("Tax Applicable", style = MaterialTheme.typography.bodySmall)
                            }
                            FilledTonalButton(
                                onClick = {
                                    val q = labourQty.toDoubleOrNull() ?: 1.0
                                    val r = labourRate.toDoubleOrNull() ?: 0.0
                                    if (labourDesc.isNotBlank() && r > 0) {
                                        labourItems.add(
                                            LabourItem("L-${UUID.randomUUID().toString().take(5)}", labourDesc.trim(), q, r, labourTaxable)
                                        )
                                        labourDesc = ""
                                        labourQty = "1"
                                        labourRate = ""
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Labour")
                            }
                        }
                    }

                    // SPARE PARTS ESTIMATE
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Spare Parts Estimate", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            FilledTonalButton(onClick = { showPartPicker = true }, shape = RoundedCornerShape(10.dp)) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Part")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (partItems.isEmpty()) {
                            Text("No spare parts added yet. Parts use Selling Price automatically.", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                        } else {
                            partItems.forEachIndexed { idx, p ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.partName, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                        Text(
                                            "Qty ${p.quantity} × ${WorkshopCalculations.formatInr(p.unitSellingPrice)} (Selling)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateSecondary
                                        )
                                    }
                                    Text(
                                        WorkshopCalculations.formatInr(p.lineTotal),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                        color = DeepNavy
                                    )
                                    IconButton(onClick = { partItems.removeAt(idx) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove part", tint = SoftRed)
                                    }
                                }
                                HorizontalDivider(color = DividerLight)
                            }
                        }
                    }

                    // ADDITIONAL CHARGES & CONFIGURABLE GST
                    SectionCard {
                        Text("Additional Charges & GST Configuration", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = additionalText,
                            onValueChange = { additionalText = it },
                            label = { Text("Additional Charges (₹)") },
                            placeholder = { Text("0") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = additionalTaxable, onCheckedChange = { additionalTaxable = it })
                            Text("Apply GST to additional charges", style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = DividerLight)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Enable GST on Estimate", style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                            Switch(checked = gstEnabled, onCheckedChange = { gstEnabled = it })
                        }
                        if (gstEnabled) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = gstType == GstType.CGST_SGST,
                                    onClick = { gstType = GstType.CGST_SGST },
                                    label = { Text("CGST + SGST") }
                                )
                                FilterChip(
                                    selected = gstType == GstType.IGST,
                                    onClick = { gstType = GstType.IGST },
                                    label = { Text("IGST") }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = gstPercentText,
                                onValueChange = { gstPercentText = it },
                                label = { Text("GST Rate (%)") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // LIVE TOTAL SUMMARY
                    SectionCard {
                        Text("Estimate Summary", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                        Spacer(Modifier.height(8.dp))
                        MoneyRow("Taxable Amount", previewCalc.taxableAmount)
                        if (gstEnabled) {
                            if (gstType == GstType.CGST_SGST) {
                                MoneyRow("CGST (${gstPercent / 2}%)", previewCalc.cgstAmount)
                                MoneyRow("SGST (${gstPercent / 2}%)", previewCalc.sgstAmount)
                            } else {
                                MoneyRow("IGST ($gstPercent%)", previewCalc.igstAmount)
                            }
                        } else {
                            MoneyRow("GST (Disabled)", 0.0)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = BorderHairline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Final Estimated Total", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Text(
                                WorkshopCalculations.formatInr(previewCalc.grandTotal, true),
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                color = DeepNavy
                            )
                        }
                    }
                }

                Surface(color = PureWhite, shadowElevation = 6.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) { Text("Cancel") }
                        Button(
                            onClick = {
                                onSave(
                                    labourItems.toList(),
                                    partItems.toList(),
                                    additionalVal,
                                    additionalTaxable,
                                    gstEnabled,
                                    gstType,
                                    gstPercent,
                                    revisionReason
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("save_estimate_btn")
                        ) { Text("Save & Send for Approval") }
                    }
                }
            }
        }
    }

    if (showPartPicker) {
        var useCustom by remember(inventory.isEmpty()) { mutableStateOf(inventory.isEmpty()) }
        var search by remember { mutableStateOf("") }
        var customName by remember { mutableStateOf("") }
        var customQty by remember { mutableStateOf("1") }
        var customSelling by remember { mutableStateOf("") }
        var pickerError by remember { mutableStateOf<String?>(null) }

        val filtered = remember(inventory, search) {
            if (search.isBlank()) inventory
            else inventory.filter {
                it.name.contains(search, true) || it.code.contains(search, true)
            }
        }

        AlertDialog(
            onDismissRequest = { showPartPicker = false },
            containerColor = PureWhite,
            title = { Text("Add Spare Part to Estimate", color = DeepNavy) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !useCustom,
                            onClick = { useCustom = false; pickerError = null },
                            label = { Text("Inventory (${inventory.size})") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = useCustom,
                            onClick = { useCustom = true; pickerError = null },
                            label = { Text("Custom Part") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (!useCustom) {
                        if (inventory.isEmpty()) {
                            Text(
                                "Inventory is empty. Switch to 'Custom Part' to enter part name and selling price.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateSecondary
                            )
                        } else {
                            IosSearchBar(query = search, onQueryChange = { search = it }, placeholder = "Search inventory part...")
                            filtered.forEach { part ->
                                Surface(
                                    color = SubtleSurface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, BorderHairline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            partItems.add(
                                                EstimatePartItem(
                                                    id = "EP-${UUID.randomUUID().toString().take(5)}",
                                                    partId = part.id,
                                                    partName = part.name,
                                                    quantity = 1,
                                                    unitSellingPrice = part.sellingPrice,
                                                    unitPurchasePrice = part.purchasePrice,
                                                    taxApplicable = true
                                                )
                                            )
                                            showPartPicker = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(part.name, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                            Text("${part.code} • Stock: ${part.availableStock}", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                        }
                                        Text(
                                            WorkshopCalculations.formatInr(part.sellingPrice),
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                            color = DeepNavy
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = customName,
                            onValueChange = { customName = it; pickerError = null },
                            label = { Text("Part Name *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customQty,
                                onValueChange = { customQty = it; pickerError = null },
                                label = { Text("Qty *") },
                                singleLine = true,
                                modifier = Modifier.weight(0.4f)
                            )
                            OutlinedTextField(
                                value = customSelling,
                                onValueChange = { customSelling = it; pickerError = null },
                                label = { Text("Selling Price (₹) *") },
                                singleLine = true,
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                        pickerError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = SoftRed)
                        }
                    }
                }
            },
            confirmButton = {
                if (useCustom) {
                    Button(
                        onClick = {
                            val qty = customQty.toIntOrNull()
                            val price = customSelling.toDoubleOrNull()
                            if (customName.isBlank()) {
                                pickerError = "Enter part name."
                                return@Button
                            }
                            if (qty == null || qty <= 0) {
                                pickerError = "Enter valid quantity."
                                return@Button
                            }
                            if (price == null || price < 0) {
                                pickerError = "Enter valid selling price."
                                return@Button
                            }
                            partItems.add(
                                EstimatePartItem(
                                    id = "EP-${UUID.randomUUID().toString().take(5)}",
                                    partId = "CUSTOM-${UUID.randomUUID().toString().take(5)}",
                                    partName = customName.trim(),
                                    quantity = qty,
                                    unitSellingPrice = price,
                                    unitPurchasePrice = 0.0,
                                    taxApplicable = true
                                )
                            )
                            showPartPicker = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DeepNavy)
                    ) { Text("Add Part") }
                } else {
                    TextButton(onClick = { showPartPicker = false }) { Text("Close") }
                }
            },
            dismissButton = {
                if (useCustom) {
                    TextButton(onClick = { showPartPicker = false }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
fun AdditionalCostToleranceDialog(
    approvedAmount: Double,
    tolerancePercent: Double,
    onDismiss: () -> Unit,
    onApplyWithinTolerance: (description: String, amount: Double) -> Unit,
    onTriggerRevisedEstimate: () -> Unit
) {
    var extraDesc by remember { mutableStateOf("Additional Front Brake Caliper Replacement") }
    var extraAmountText by remember { mutableStateOf("800") } // Defaults to exceeding 10% on ₹5,000 for immediate demo!

    val extraAmount = extraAmountText.toDoubleOrNull() ?: 0.0
    val check = WorkshopCalculations.checkAdditionalCostTolerance(
        approvedAmount = approvedAmount,
        tolerancePercent = tolerancePercent,
        proposedAmount = approvedAmount + extraAmount
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = { Text("Additional Cost Tolerance Check", color = DeepNavy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(color = SubtleSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, BorderHairline)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MoneyRow("Approved Estimate", check.baseApprovedAmount)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Allowed Tolerance", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            Text("${check.tolerancePercent.toInt()}%", style = MaterialTheme.typography.titleSmall, color = MutedSteelBlue)
                        }
                        MoneyRow("Max Permitted Amount", check.maxPermittedAmount, highlight = true)
                    }
                }

                OutlinedTextField(
                    value = extraDesc,
                    onValueChange = { extraDesc = it },
                    label = { Text("Additional Work Description") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = extraAmountText,
                    onValueChange = { extraAmountText = it },
                    label = { Text("Extra Cost Amount (₹)") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tolerance_extra_amount_input")
                )

                Surface(
                    color = if (check.isExceeded) SoftRedBg else SoftGreenBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = if (check.isExceeded) SoftRed else SoftGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (check.isExceeded) "Tolerance Limit Exceeded — Blocked!" else "Within Permitted Tolerance",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (check.isExceeded) SoftRed else SoftGreen
                            )
                            Text(
                                text = if (check.isExceeded) {
                                    "Proposed total ${WorkshopCalculations.formatInr(check.proposedAmount)} exceeds max limit ${WorkshopCalculations.formatInr(check.maxPermittedAmount)} by ${WorkshopCalculations.formatInr(check.excessAmount)}. A Revised Estimate and renewed customer approval are required."
                                } else {
                                    "Proposed total ${WorkshopCalculations.formatInr(check.proposedAmount)} is within max permitted limit ${WorkshopCalculations.formatInr(check.maxPermittedAmount)}."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = CharcoalText
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (check.isExceeded) {
                Button(
                    onClick = onTriggerRevisedEstimate,
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                    modifier = Modifier.testTag("create_revised_estimate_btn")
                ) {
                    Text("Prepare Revised Estimate")
                }
            } else {
                Button(
                    onClick = { if (extraAmount > 0) onApplyWithinTolerance(extraDesc, extraAmount) },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                    modifier = Modifier.testTag("apply_within_tolerance_btn")
                ) {
                    Text("Record Extra Cost")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RecordCustomerDecisionDialog(
    estimate: EstimateRevision,
    customerPhone: String,
    onDismiss: () -> Unit,
    onRecord: (ApprovalStatus, String) -> Unit
) {
    var selectedDecision by remember { mutableStateOf(ApprovalStatus.APPROVED) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = { Text("Record Customer Decision", color = DeepNavy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Estimate v${estimate.versionNumber}: ${WorkshopCalculations.formatInr(estimate.totalAmount, true)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                    color = DeepNavy
                )
                if (customerPhone.isNotBlank()) {
                    CallPhoneButton(phoneNumber = customerPhone, label = "Call Customer ($customerPhone)", modifier = Modifier.fillMaxWidth())
                }
                Text("Select Customer Decision", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                listOf(ApprovalStatus.APPROVED, ApprovalStatus.REVISION_REQUESTED, ApprovalStatus.REJECTED).forEach { st ->
                    val chosen = selectedDecision == st
                    Surface(
                        color = if (chosen) MutedBlueSoft else SubtleSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (chosen) DeepNavy else BorderHairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedDecision = st }
                            .testTag("decision_${st.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(st.label, style = MaterialTheme.typography.titleSmall, color = DeepNavy)
                            RadioButton(selected = chosen, onClick = { selectedDecision = st })
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Customer Discussion Notes") },
                    placeholder = { Text("e.g. Approved via phone call, requested evening delivery") },
                    minLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onRecord(selectedDecision, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                modifier = Modifier.testTag("confirm_customer_decision_btn")
            ) {
                Text("Save Decision")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun GenerateInvoiceDialog(
    settings: WorkshopSettings,
    job: Job,
    issuedPartRequests: List<PartRequest>,
    onDismiss: () -> Unit,
    onGenerate: (
        labourItems: List<LabourItem>,
        partItems: List<EstimatePartItem>,
        additionalCharges: Double,
        additionalTaxable: Boolean,
        discount: Double,
        gstEnabled: Boolean,
        gstType: GstType,
        gstPercent: Double
    ) -> Unit
) {
    val baseEstimate = job.latestApprovedEstimate ?: job.latestEstimate
    val labourItems = remember {
        baseEstimate?.labourItems ?: listOf(LabourItem("L-INV-1", "Workshop Repair Service", 1.0, 1500.0, true))
    }
    // Automatically populate issued parts using SELLING PRICE (never purchase price!)
    val partItems = remember {
        val fromIssued = issuedPartRequests
            .filter { it.status == PartRequestStatus.ISSUED && it.netConsumedQuantity > 0 }
            .map { req ->
                EstimatePartItem(
                    id = "IP-${req.id}",
                    partId = req.partId,
                    partName = req.partName,
                    quantity = req.netConsumedQuantity,
                    unitSellingPrice = req.unitSellingPrice,
                    unitPurchasePrice = req.unitPurchasePrice,
                    taxApplicable = true
                )
            }
        if (fromIssued.isNotEmpty()) fromIssued else (baseEstimate?.partItems ?: emptyList())
    }

    var additionalText by remember { mutableStateOf(baseEstimate?.additionalCharges?.takeIf { it > 0 }?.toString() ?: "0") }
    var discountText by remember { mutableStateOf("0") }
    var gstEnabled by remember { mutableStateOf(settings.gstEnabled) }
    var gstType by remember { mutableStateOf(settings.defaultGstType) }
    var gstPercentText by remember { mutableStateOf(settings.defaultGstPercent.toString()) }

    val additionalVal = additionalText.toDoubleOrNull() ?: 0.0
    val discountVal = discountText.toDoubleOrNull() ?: 0.0
    val gstPercent = gstPercentText.toDoubleOrNull() ?: settings.defaultGstPercent

    val calc = WorkshopCalculations.calculateTaxAndTotals(
        labourItems = labourItems,
        partItems = partItems,
        additionalCharges = additionalVal,
        additionalChargesTaxable = true,
        discount = discountVal,
        gstEnabled = gstEnabled,
        gstType = gstType,
        gstPercent = gstPercent
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = { Text("Generate GST Invoice", color = DeepNavy) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Labour (${labourItems.size} items) & Spare Parts (${partItems.size} items at Selling Price) auto-populated.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = additionalText,
                        onValueChange = { additionalText = it },
                        label = { Text("Additional (₹)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it },
                        label = { Text("Discount (₹)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Apply Configurable GST", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = gstEnabled, onCheckedChange = { gstEnabled = it })
                }
                if (gstEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = gstType == GstType.CGST_SGST,
                            onClick = { gstType = GstType.CGST_SGST },
                            label = { Text("CGST+SGST") }
                        )
                        FilterChip(
                            selected = gstType == GstType.IGST,
                            onClick = { gstType = GstType.IGST },
                            label = { Text("IGST") }
                        )
                    }
                    OutlinedTextField(
                        value = gstPercentText,
                        onValueChange = { gstPercentText = it },
                        label = { Text("GST Rate (%)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Surface(color = SubtleSurface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, BorderHairline)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MoneyRow("Taxable Amount", calc.taxableAmount)
                        if (gstEnabled) {
                            if (gstType == GstType.CGST_SGST) {
                                MoneyRow("CGST", calc.cgstAmount)
                                MoneyRow("SGST", calc.sgstAmount)
                            } else {
                                MoneyRow("IGST", calc.igstAmount)
                            }
                        }
                        HorizontalDivider(color = BorderHairline)
                        MoneyRow("Grand Total", calc.grandTotal, highlight = true)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onGenerate(labourItems, partItems, additionalVal, true, discountVal, gstEnabled, gstType, gstPercent)
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                modifier = Modifier.testTag("confirm_generate_invoice_btn")
            ) {
                Text("Generate Invoice")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RecordPaymentDialog(
    invoice: Invoice,
    onDismiss: () -> Unit,
    onRecord: (amount: Double, method: PaymentMethod, note: String, isAdvance: Boolean) -> Unit
) {
    var amountText by remember { mutableStateOf(invoice.outstandingBalance.toString()) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.UPI) }
    var referenceNote by remember { mutableStateOf("") }
    var isAdvance by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = { Text("Record Manual Payment", color = DeepNavy) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Outstanding Balance: ${WorkshopCalculations.formatInr(invoice.outstandingBalance, true)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                    color = SoftAmber
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = { amountText = invoice.outstandingBalance.toString() },
                        label = { Text("Full") }
                    )
                    AssistChip(
                        onClick = { amountText = WorkshopCalculations.round2(invoice.outstandingBalance / 2.0).toString() },
                        label = { Text("50%") }
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Payment Amount (₹)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payment_amount_input")
                )
                Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.take(2).forEach { m ->
                        FilterChip(
                            selected = selectedMethod == m,
                            onClick = { selectedMethod = m },
                            label = { Text(m.label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.drop(2).forEach { m ->
                        FilterChip(
                            selected = selectedMethod == m,
                            onClick = { selectedMethod = m },
                            label = { Text(m.label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isAdvance, onCheckedChange = { isAdvance = it })
                    Text("Mark as Advance Payment", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = referenceNote,
                    onValueChange = { referenceNote = it },
                    label = { Text("Reference / UTR Note (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) onRecord(amt, selectedMethod, referenceNote, isAdvance)
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                modifier = Modifier.testTag("confirm_payment_btn")
            ) { Text("Record Payment") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun MoneyRow(label: String, amount: Double, highlight: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = if (highlight) DeepNavy else SlateSecondary
        )
        Text(
            text = WorkshopCalculations.formatInr(amount, true),
            style = (if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall).copy(
                fontFamily = MonoFontFamily,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (highlight) DeepNavy else CharcoalText
        )
    }
}
