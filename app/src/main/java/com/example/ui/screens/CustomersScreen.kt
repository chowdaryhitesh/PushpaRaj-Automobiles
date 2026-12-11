package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun CustomersScreen(
    state: WorkshopState,
    onOpenJob: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var expandedCustomerId by remember { mutableStateOf<String?>(state.customers.firstOrNull()?.id) }

    val filtered = remember(state.customers, state.vehicles, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) state.customers
        else state.customers.filter { cust ->
            val custVehicles = state.vehicles.filter { it.customerId == cust.id }
            cust.name.contains(q, true) ||
                cust.phone.contains(q, true) ||
                custVehicles.any { it.registrationNumber.contains(q, true) || it.model.contains(q, true) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        IosTopBar(
            title = "Customers & Vehicles",
            subtitle = "${state.customers.size} customers • Auto-saved from walk-in jobs"
        )

        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            IosSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Search customer, phone, or vehicle reg..."
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    SectionCard {
                        Text("No customers yet", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Customers and their vehicles are automatically saved whenever a walk-in job is created.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateSecondary
                        )
                    }
                }
            }
            items(filtered, key = { it.id }) { cust ->
                val vehicles = state.vehicles.filter { it.customerId == cust.id }
                val custJobs = state.jobs.filter { it.customerId == cust.id }
                val expanded = expandedCustomerId == cust.id

                SectionCard(onClick = { expandedCustomerId = if (expanded) null else cust.id }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cust.name, style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Text(cust.phone.ifBlank { "No phone recorded" }, style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${vehicles.size} vehicle(s) • ${custJobs.size} service job(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSteelBlue
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (cust.phone.isNotBlank()) {
                                CallPhoneButton(phoneNumber = cust.phone)
                            }
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Toggle vehicle history",
                                tint = SlateMuted
                            )
                        }
                    }

                    if (expanded) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = DividerLight)
                        Spacer(Modifier.height(10.dp))
                        vehicles.forEach { veh ->
                            val vehJobs = custJobs.filter { it.vehicleId == veh.id }
                            Surface(
                                color = SubtleSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BorderHairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = DeepNavy, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                "${veh.model} • ${veh.registrationNumber}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = CharcoalText
                                            )
                                            Text(
                                                listOfNotNull(
                                                    veh.brand.ifBlank { null },
                                                    veh.fuelType.ifBlank { null },
                                                    veh.color.ifBlank { null },
                                                    veh.odometer.ifBlank { null }
                                                ).joinToString(" • "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SlateSecondary
                                            )
                                        }
                                    }
                                    if (vehJobs.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text("Vehicle Service History", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                        Spacer(Modifier.height(4.dp))
                                        vehJobs.forEach { job ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onOpenJob(job.id) }
                                                    .padding(vertical = 5.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "${job.id} • ${WorkshopCalculations.formatDate(job.createdAt)}",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                                                        color = MutedSteelBlue
                                                    )
                                                    Text(job.complaintNotes.ifBlank { "General Service" }, style = MaterialTheme.typography.bodySmall, color = SlateSecondary, maxLines = 1)
                                                }
                                                JobStatusBadge(job.status)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
