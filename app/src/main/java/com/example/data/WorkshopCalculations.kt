package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class TaxCalculationResult(
    val subtotal: Double,
    val discountApplied: Double,
    val taxableAmount: Double,
    val nonTaxableAmount: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val igstAmount: Double,
    val totalTax: Double,
    val grandTotal: Double
)

data class ToleranceCheckResult(
    val baseApprovedAmount: Double,
    val tolerancePercent: Double,
    val maxPermittedAmount: Double,
    val proposedAmount: Double,
    val isExceeded: Boolean,
    val excessAmount: Double
)

data class BusinessOverviewMetrics(
    val todaysRevenue: Double,
    val monthlyRevenue: Double,
    val outstandingPayments: Double,
    val sparePartsPurchaseCost: Double,
    val estimatedGrossProfit: Double
)

object WorkshopCalculations {

    fun calculateTaxAndTotals(
        labourItems: List<LabourItem>,
        partItems: List<EstimatePartItem>,
        additionalCharges: Double,
        additionalChargesTaxable: Boolean,
        discount: Double,
        gstEnabled: Boolean,
        gstType: GstType,
        gstPercent: Double
    ): TaxCalculationResult {
        val rawTaxable = labourItems.filter { it.taxApplicable }.sumOf { it.lineTotal } +
            partItems.filter { it.taxApplicable }.sumOf { it.lineTotal } +
            (if (additionalChargesTaxable) additionalCharges else 0.0)

        val rawNonTaxable = labourItems.filter { !it.taxApplicable }.sumOf { it.lineTotal } +
            partItems.filter { !it.taxApplicable }.sumOf { it.lineTotal } +
            (if (!additionalChargesTaxable) additionalCharges else 0.0)

        val subtotal = (rawTaxable + rawNonTaxable).coerceAtLeast(0.0)
        val effectiveDiscount = discount.coerceIn(0.0, subtotal)

        // Proportionally apply discount across taxable and non-taxable pools
        val taxableAfterDiscount = if (subtotal > 0.0) {
            (rawTaxable - effectiveDiscount * (rawTaxable / subtotal)).coerceAtLeast(0.0)
        } else 0.0

        val nonTaxableAfterDiscount = (subtotal - effectiveDiscount - taxableAfterDiscount).coerceAtLeast(0.0)

        val effectiveRate = if (gstEnabled && gstPercent > 0.0) gstPercent else 0.0
        val totalTax = round2(taxableAfterDiscount * effectiveRate / 100.0)
        val cgst = if (gstEnabled && gstType == GstType.CGST_SGST) round2(totalTax / 2.0) else 0.0
        val sgst = if (gstEnabled && gstType == GstType.CGST_SGST) round2(totalTax - cgst) else 0.0
        val igst = if (gstEnabled && gstType == GstType.IGST) totalTax else 0.0

        val grandTotal = round2(taxableAfterDiscount + nonTaxableAfterDiscount + totalTax)

        return TaxCalculationResult(
            subtotal = round2(subtotal),
            discountApplied = round2(effectiveDiscount),
            taxableAmount = round2(taxableAfterDiscount),
            nonTaxableAmount = round2(nonTaxableAfterDiscount),
            cgstAmount = cgst,
            sgstAmount = sgst,
            igstAmount = igst,
            totalTax = totalTax,
            grandTotal = grandTotal
        )
    }

    fun checkAdditionalCostTolerance(
        approvedAmount: Double,
        tolerancePercent: Double,
        proposedAmount: Double
    ): ToleranceCheckResult {
        val maxPermitted = round2(approvedAmount * (1.0 + tolerancePercent / 100.0))
        val exceeded = proposedAmount > maxPermitted + 0.01
        val excess = if (exceeded) round2(proposedAmount - maxPermitted) else 0.0
        return ToleranceCheckResult(
            baseApprovedAmount = round2(approvedAmount),
            tolerancePercent = tolerancePercent,
            maxPermittedAmount = maxPermitted,
            proposedAmount = round2(proposedAmount),
            isExceeded = exceeded,
            excessAmount = excess
        )
    }

    fun calculateBusinessOverview(state: WorkshopState, nowMillis: Long = System.currentTimeMillis()): BusinessOverviewMetrics {
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayYear = calNow.get(Calendar.YEAR)
        val todayDay = calNow.get(Calendar.DAY_OF_YEAR)
        val currentMonth = calNow.get(Calendar.MONTH)

        var todayRev = 0.0
        var monthRev = 0.0
        var totalCollected = 0.0
        var totalOutstanding = 0.0

        state.invoices.forEach { inv ->
            totalOutstanding += inv.outstandingBalance
            inv.payments.forEach { pay ->
                totalCollected += pay.amount
                val c = Calendar.getInstance().apply { timeInMillis = pay.dateMillis }
                if (c.get(Calendar.YEAR) == todayYear && c.get(Calendar.DAY_OF_YEAR) == todayDay) {
                    todayRev += pay.amount
                }
                if (c.get(Calendar.YEAR) == todayYear && c.get(Calendar.MONTH) == currentMonth) {
                    monthRev += pay.amount
                }
            }
        }

        // Purchase cost of spare parts consumed on issued requests & billed invoices
        val partsCost = state.invoices.sumOf { inv ->
            inv.partItems.sumOf { item ->
                val unitPurchase = if (item.unitPurchasePrice > 0.0) {
                    item.unitPurchasePrice
                } else {
                    // Fallback heuristic (65% of selling price) when a custom/legacy invoice part lacks a recorded purchase cost.
                    // Preserved for gross-profit estimation compatibility; record unitPurchasePrice on parts for exact COGS.
                    state.inventory.find { it.id == item.partId }?.purchasePrice ?: (item.unitSellingPrice * 0.65)
                }
                unitPurchase * item.quantity
            }
        }

        val totalBilled = state.invoices.sumOf { it.grandTotal }
        // Estimated Gross Profit = Total Billed Revenue - Spare-Parts Purchase Costs (explicitly NOT Net Profit)
        val estGrossProfit = (totalBilled - partsCost).coerceAtLeast(0.0)

        return BusinessOverviewMetrics(
            todaysRevenue = round2(todayRev),
            monthlyRevenue = round2(monthRev),
            outstandingPayments = round2(totalOutstanding),
            sparePartsPurchaseCost = round2(partsCost),
            estimatedGrossProfit = round2(estGrossProfit)
        )
    }

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun formatInr(amount: Double, showDecimals: Boolean = false): String {
        val totalPaise = (kotlin.math.abs(amount) * 100.0).roundToLong()
        val negative = amount < 0.0 && totalPaise > 0L
        val integerPart = totalPaise / 100L
        val decimalPart = totalPaise % 100L

        val str = integerPart.toString()
        val grouped = if (str.length <= 3) {
            str
        } else {
            val last3 = str.takeLast(3)
            val rest = str.dropLast(3)
            val restGrouped = rest.reversed().chunked(2).joinToString(",").reversed()
            "$restGrouped,$last3"
        }

        val sign = if (negative) "-" else ""
        return if (showDecimals || decimalPart > 0L) {
            val decFmt = decimalPart.toString().padStart(2, '0')
            "${sign}₹$grouped.$decFmt"
        } else {
            "${sign}₹$grouped"
        }
    }

    fun formatDate(millis: Long): String {
        return SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(millis))
    }

    fun formatDateTime(millis: Long): String {
        return SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(millis))
    }

    fun formatShortTime(millis: Long): String {
        return SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(millis))
    }
}
