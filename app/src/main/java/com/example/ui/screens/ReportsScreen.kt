package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.WorkshopViewModel

private enum class ReportType(val label: String) {
    DAILY_BUSINESS("Daily Business"),
    MONTHLY_REVENUE("Monthly Revenue"),
    PENDING_COMPLETED("Jobs Summary"),
    MECHANIC_PERFORMANCE("Mechanic Performance")
}

private enum class DateRangeFilter(val label: String, val daysBack: Int?) {
    TODAY("Today", 1),
    THIS_WEEK("7 Days", 7),
    THIS_MONTH("30 Days", 30),
    ALL_TIME("All Time", null)
}

@Composable
fun ReportsScreen(
    state: WorkshopState,
    viewModel: WorkshopViewModel,
    onOpenJob: (String) -> Unit
) {
    var selectedReport by remember { mutableStateOf(ReportType.DAILY_BUSINESS) }
    var dateRange by remember { mutableStateOf(DateRangeFilter.THIS_MONTH) }

    val now = remember(dateRange) { System.currentTimeMillis() }
    val cutoff = dateRange.daysBack?.let { now - it * 86_400_000L } ?: 0L

    val filteredJobs = remember(state.jobs, cutoff) { state.jobs.filter { it.createdAt >= cutoff } }
    val filteredInvoices = remember(state.invoices, cutoff) { state.invoices.filter { it.createdAt >= cutoff } }
    val overview = remember(filteredInvoices, state.inventory, now) {
        WorkshopCalculations.calculateBusinessOverview(
            state = state.copy(invoices = filteredInvoices),
            nowMillis = now
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        IosTopBar(
            title = "Workshop Reports",
            subtitle = "Business & operational analytics"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PureWhite)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReportType.entries) { rt ->
                    FilterChip(
                        selected = selectedReport == rt,
                        onClick = { selectedReport = rt },
                        label = { Text(rt.label) }
                    )
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DateRangeFilter.entries) { df ->
                    AssistChip(
                        onClick = { dateRange = df },
                        label = { Text(df.label) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (dateRange == df) DeepNavy else SubtleSurface,
                            labelColor = if (dateRange == df) PureWhite else SlateSecondary
                        )
                    )
                }
            }
        }
        HorizontalDivider(color = BorderHairline)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedReport) {
                // 1. DAILY BUSINESS REPORT
                ReportType.DAILY_BUSINESS -> {
                    val billed = filteredInvoices.sumOf { it.grandTotal }
                    val collected = filteredInvoices.sumOf { it.amountReceived }
                    val pending = filteredInvoices.sumOf { it.outstandingBalance }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiTile("Today's Receipts", WorkshopCalculations.formatInr(overview.todaysRevenue), Icons.Default.CurrencyRupee, SoftGreen, SoftGreenBg, modifier = Modifier.weight(1f))
                            KpiTile("Billed (${dateRange.label})", WorkshopCalculations.formatInr(billed), Icons.Default.Receipt, DeepNavy, MutedBlueSoft, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiTile("Collected", WorkshopCalculations.formatInr(collected), Icons.Default.Payments, MutedSteelBlue, MutedBlueSoft, modifier = Modifier.weight(1f))
                            KpiTile("Outstanding", WorkshopCalculations.formatInr(pending), Icons.Default.AccountBalanceWallet, SoftAmber, SoftAmberBg, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        SectionCard {
                            Text("Daily Payment Method Mix", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Spacer(Modifier.height(10.dp))
                            val allPays = filteredInvoices.flatMap { it.payments }
                            if (allPays.isEmpty()) {
                                Text("No payments recorded in this period.", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            } else {
                                val byMethod = PaymentMethod.entries.map { m ->
                                    BarChartEntry(
                                        label = m.label.take(6),
                                        value = allPays.filter { it.method == m }.sumOf { it.amount },
                                        highlight = m == PaymentMethod.UPI
                                    )
                                }
                                CleanBarChart(entries = byMethod, height = 135.dp)
                            }
                        }
                    }
                    item {
                        SectionCard {
                            Text("Recent Billing & Collections", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Spacer(Modifier.height(8.dp))
                            if (filteredInvoices.isEmpty()) {
                                Text("No invoices generated in this period.", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            } else {
                                filteredInvoices.forEach { inv ->
                                    val job = state.jobs.find { it.id == inv.jobId }
                                    val cust = job?.let { viewModel.getCustomer(it.customerId) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${inv.id} • ${cust?.name ?: inv.jobId}", style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                                            Text(WorkshopCalculations.formatDate(inv.createdAt), style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(WorkshopCalculations.formatInr(inv.grandTotal), style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily), color = DeepNavy)
                                            PaymentStatusBadge(inv.paymentStatus)
                                        }
                                    }
                                    HorizontalDivider(color = DividerLight)
                                }
                            }
                        }
                    }
                }

                // 2. MONTHLY REVENUE REPORT
                ReportType.MONTHLY_REVENUE -> {
                    val monthlyPartsCost = overview.sparePartsPurchaseCost
                    val monthlyGross = overview.estimatedGrossProfit
                    val rangeBilled = filteredInvoices.sumOf { it.grandTotal }
                    val rangeCollected = filteredInvoices.flatMap { it.payments }.sumOf { it.amount }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiTile("Revenue (${dateRange.label})", WorkshopCalculations.formatInr(rangeCollected), Icons.Default.TrendingUp, DeepNavy, MutedBlueSoft, modifier = Modifier.weight(1f))
                            KpiTile("Est. Gross Profit", WorkshopCalculations.formatInr(monthlyGross), Icons.Default.Savings, SoftGreen, SoftGreenBg, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        SectionCard {
                            Text("6-Month Revenue Performance (₹)", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Text("Recorded labour & spare-parts receipts", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            Spacer(Modifier.height(12.dp))
                            val allPays = state.invoices.flatMap { it.payments }
                            if (allPays.isEmpty()) {
                                Text("No monthly revenue recorded yet.", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            } else {
                                val cal = java.util.Calendar.getInstance()
                                val monthFmt = java.text.SimpleDateFormat("MMM", java.util.Locale.ENGLISH)
                                val entries = (5 downTo 0).map { mAgo ->
                                    val target = (cal.clone() as java.util.Calendar).apply {
                                        add(java.util.Calendar.MONTH, -mAgo)
                                    }
                                    val y = target.get(java.util.Calendar.YEAR)
                                    val m = target.get(java.util.Calendar.MONTH)
                                    val sum = allPays.filter { p ->
                                        val pc = java.util.Calendar.getInstance().apply { timeInMillis = p.dateMillis }
                                        pc.get(java.util.Calendar.YEAR) == y && pc.get(java.util.Calendar.MONTH) == m
                                    }.sumOf { it.amount }
                                    BarChartEntry(monthFmt.format(target.time), sum, highlight = mAgo == 0)
                                }
                                CleanBarChart(entries = entries, height = 150.dp)
                            }
                        }
                    }
                    item {
                        SectionCard {
                            Text("Gross Margin Summary", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Spacer(Modifier.height(8.dp))
                            MoneyRow("Total Billed Invoices", rangeBilled)
                            MoneyRow("Spare-Parts Purchase Cost", monthlyPartsCost)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = BorderHairline)
                            MoneyRow("Estimated Gross Profit", monthlyGross, highlight = true)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Note: Net profit is intentionally excluded as workshop operating expenses are out of scope.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateMuted
                            )
                        }
                    }
                }

                // 3. PENDING & COMPLETED JOBS REPORT
                ReportType.PENDING_COMPLETED -> {
                    val pendingCount = filteredJobs.count { it.status != JobStatus.DELIVERED && it.status != JobStatus.CANCELLED }
                    val completedCount = filteredJobs.count { it.status == JobStatus.DELIVERED || it.status == JobStatus.READY_FOR_DELIVERY }
                    val cancelledCount = filteredJobs.count { it.status == JobStatus.CANCELLED }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiTile("Pending Jobs", "$pendingCount", Icons.Default.PendingActions, SoftAmber, SoftAmberBg, modifier = Modifier.weight(1f))
                            KpiTile("Completed", "$completedCount", Icons.Default.TaskAlt, SoftGreen, SoftGreenBg, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        SectionCard {
                            Text("Jobs by Workflow Stage", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Spacer(Modifier.height(10.dp))
                            JobStatus.entries.forEach { st ->
                                val count = filteredJobs.count { it.status == st }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    JobStatusBadge(st)
                                    Text("$count job(s)", style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily), color = CharcoalText)
                                }
                            }
                            if (cancelledCount > 0) {
                                Spacer(Modifier.height(4.dp))
                                Text("Cancelled jobs ($cancelledCount) are preserved for audit history.", style = MaterialTheme.typography.bodySmall, color = SoftRed)
                            }
                        }
                    }
                    item { SectionHeader(title = "Jobs in Selected Period") }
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

                // 4. MECHANIC PERFORMANCE REPORT
                ReportType.MECHANIC_PERFORMANCE -> {
                    val mechanics = state.staff.filter { it.role == UserRole.MECHANIC }
                    item {
                        SectionCard {
                            Text("Jobs Handled per Mechanic", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Spacer(Modifier.height(10.dp))
                            CleanBarChart(
                                entries = mechanics.map { m ->
                                    val total = filteredJobs.count { it.assignedMechanicId == m.id && it.status != JobStatus.CANCELLED }
                                    BarChartEntry(m.name.split(" ").first(), total.toDouble(), highlight = total > 0)
                                },
                                height = 130.dp
                            )
                        }
                    }
                    items(mechanics, key = { it.id }) { mech ->
                        val mJobs = filteredJobs.filter { it.assignedMechanicId == mech.id && it.status != JobStatus.CANCELLED }
                        val active = mJobs.count { it.status != JobStatus.DELIVERED }
                        val completed = mJobs.count { it.status == JobStatus.DELIVERED || it.status == JobStatus.READY_FOR_DELIVERY || it.status == JobStatus.REPAIR_COMPLETED }
                        val estValue = mJobs.sumOf { it.latestApprovedEstimate?.totalAmount ?: it.latestEstimate?.totalAmount ?: 0.0 }

                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(mech.name, style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                                    Text("Technician • ${mech.phone}", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                                }
                                StatusPill("${mJobs.size} Jobs", DeepNavy, MutedBlueSoft)
                            }
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = DividerLight)
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("Active", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                    Text("$active", style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily), color = SoftAmber)
                                }
                                Column {
                                    Text("Completed", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                    Text("$completed", style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily), color = SoftGreen)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Repair Value", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                    Text(WorkshopCalculations.formatInr(estValue), style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold), color = DeepNavy)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
