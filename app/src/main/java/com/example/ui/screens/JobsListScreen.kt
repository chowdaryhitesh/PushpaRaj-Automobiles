package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.WorkshopViewModel

@Composable
fun JobsListScreen(
    state: WorkshopState,
    currentUser: StaffAccount,
    viewModel: WorkshopViewModel,
    initialStatusFilter: JobStatus?,
    historyOnly: Boolean = false,
    onOpenJob: (String) -> Unit,
    onCreateNewJob: (() -> Unit)? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedStatus by remember(initialStatusFilter) { mutableStateOf(initialStatusFilter) }

    val roleScopedJobs = remember(state.jobs, currentUser, historyOnly) {
        val base = if (currentUser.role == UserRole.MECHANIC) {
            state.jobs.filter { it.assignedMechanicId == currentUser.id }
        } else {
            state.jobs
        }
        if (historyOnly) {
            base.filter {
                it.status == JobStatus.DELIVERED ||
                    it.status == JobStatus.READY_FOR_DELIVERY ||
                    it.status == JobStatus.REPAIR_COMPLETED ||
                    it.status == JobStatus.CANCELLED
            }
        } else {
            base
        }
    }

    val filteredJobs = remember(roleScopedJobs, searchQuery, selectedStatus, state.customers, state.vehicles) {
        roleScopedJobs.filter { job ->
            val matchesStatus = selectedStatus == null || job.status == selectedStatus
            val q = searchQuery.trim()
            val matchesQuery = if (q.isEmpty()) true else {
                val cust = state.customers.find { it.id == job.customerId }
                val veh = state.vehicles.find { it.id == job.vehicleId }
                job.id.contains(q, ignoreCase = true) ||
                    (cust?.name?.contains(q, ignoreCase = true) == true) ||
                    (cust?.phone?.contains(q, ignoreCase = true) == true) ||
                    (veh?.registrationNumber?.contains(q, ignoreCase = true) == true) ||
                    (veh?.model?.contains(q, ignoreCase = true) == true)
            }
            matchesStatus && matchesQuery
        }
    }

    val title = when {
        historyOnly -> "Completed Job History"
        currentUser.role == UserRole.MECHANIC -> "My Assigned Jobs"
        else -> "Workshop Jobs"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        IosTopBar(
            title = title,
            subtitle = "${filteredJobs.size} job(s) shown",
            actions = {
                if (onCreateNewJob != null && currentUser.role != UserRole.MECHANIC) {
                    IconButton(
                        onClick = onCreateNewJob,
                        modifier = Modifier.testTag("jobs_add_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "New walk-in job", tint = DeepNavy)
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IosSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Search Job ID, customer, reg. no, model..."
            )

            if (!historyOnly) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedStatus == null,
                            onClick = { selectedStatus = null },
                            label = { Text("All (${roleScopedJobs.size})") }
                        )
                    }
                    items(JobStatus.entries) { status ->
                        val count = roleScopedJobs.count { it.status == status }
                        if (count > 0 || selectedStatus == status) {
                            FilterChip(
                                selected = selectedStatus == status,
                                onClick = { selectedStatus = if (selectedStatus == status) null else status },
                                label = { Text("${status.label} ($count)") }
                            )
                        }
                    }
                }
            }
        }

        if (filteredJobs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                SectionCard {
                    Text("No matching jobs found", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (currentUser.role == UserRole.MECHANIC) {
                            "Only jobs manually assigned to you by Admin appear here."
                        } else {
                            "Try clearing the search query or status filter."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredJobs, key = { it.id }) { job ->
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
    }
}
