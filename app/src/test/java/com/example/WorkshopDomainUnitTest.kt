package com.example

import com.example.data.*
import org.junit.Assert.*
import org.junit.Test

class WorkshopDomainUnitTest {

    @Test
    fun freshInitialStateHasDefaultPinsAndZeroSampleRecords() {
        val state = WorkshopSeedData.createInitialState()
        assertEquals("PushpaRaj Automobiles", state.settings.workshopName)
        assertEquals("1234", state.staff.first { it.role == UserRole.ADMIN }.pin)
        assertEquals("2345", state.staff.first { it.role == UserRole.RECEPTIONIST }.pin)
        assertEquals("3456", state.staff.first { it.role == UserRole.MECHANIC }.pin)
        assertEquals(3, state.staff.size)

        assertTrue(state.customers.isEmpty())
        assertTrue(state.vehicles.isEmpty())
        assertTrue(state.jobs.isEmpty())
        assertTrue(state.inventory.isEmpty())
        assertTrue(state.suppliers.isEmpty())
        assertTrue(state.invoices.isEmpty())
        assertTrue(state.notifications.isEmpty())
    }

    @Test
    fun additionalCostToleranceEnforcesMaxPermittedLimit() {
        // Exact spec example: ₹5,000 approved + 10% tolerance = ₹5,500 max permitted
        val within = WorkshopCalculations.checkAdditionalCostTolerance(
            approvedAmount = 5000.0,
            tolerancePercent = 10.0,
            proposedAmount = 5400.0
        )
        assertEquals(5500.0, within.maxPermittedAmount, 0.01)
        assertFalse(within.isExceeded)
        assertEquals(0.0, within.excessAmount, 0.01)

        val exceeded = WorkshopCalculations.checkAdditionalCostTolerance(
            approvedAmount = 5000.0,
            tolerancePercent = 10.0,
            proposedAmount = 5800.0
        )
        assertTrue(exceeded.isExceeded)
        assertEquals(300.0, exceeded.excessAmount, 0.01)
    }

    @Test
    fun configurableGstCalculatesCgstSgstIgstAndSelectiveTaxability() {
        val labour = listOf(
            LabourItem("L1", "General Service", 1.0, 2000.0, taxApplicable = true),
            LabourItem("L2", "Non-taxable Wash Voucher", 1.0, 500.0, taxApplicable = false)
        )
        val parts = listOf(
            EstimatePartItem("P1", "PRT-1", "Engine Oil", 1, 2000.0, 1450.0, taxApplicable = true)
        )

        // Intra-State CGST + SGST @ 18% (only on ₹4,000 taxable items, NOT ₹500 non-taxable)
        val intra = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = labour,
            partItems = parts,
            additionalCharges = 0.0,
            additionalChargesTaxable = true,
            discount = 0.0,
            gstEnabled = true,
            gstType = GstType.CGST_SGST,
            gstPercent = 18.0
        )
        assertEquals(4000.0, intra.taxableAmount, 0.01)
        assertEquals(360.0, intra.cgstAmount, 0.01)
        assertEquals(360.0, intra.sgstAmount, 0.01)
        assertEquals(0.0, intra.igstAmount, 0.01)
        assertEquals(5220.0, intra.grandTotal, 0.01)

        // Inter-State IGST @ 18%
        val inter = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = labour,
            partItems = parts,
            additionalCharges = 0.0,
            additionalChargesTaxable = true,
            discount = 0.0,
            gstEnabled = true,
            gstType = GstType.IGST,
            gstPercent = 18.0
        )
        assertEquals(0.0, inter.cgstAmount, 0.01)
        assertEquals(0.0, inter.sgstAmount, 0.01)
        assertEquals(720.0, inter.igstAmount, 0.01)
        assertEquals(5220.0, inter.grandTotal, 0.01)

        // GST Disabled
        val noGst = WorkshopCalculations.calculateTaxAndTotals(
            labourItems = labour,
            partItems = parts,
            additionalCharges = 0.0,
            additionalChargesTaxable = true,
            discount = 0.0,
            gstEnabled = false,
            gstType = GstType.CGST_SGST,
            gstPercent = 18.0
        )
        assertEquals(0.0, noGst.totalTax, 0.01)
        assertEquals(4500.0, noGst.grandTotal, 0.01)
    }

    @Test
    fun freshBusinessOverviewStartsAtZeroAndFormatsInr() {
        val state = WorkshopSeedData.createInitialState()
        val overview = WorkshopCalculations.calculateBusinessOverview(state)
        assertEquals(0.0, overview.todaysRevenue, 0.01)
        assertEquals(0.0, overview.monthlyRevenue, 0.01)
        assertEquals(0.0, overview.outstandingPayments, 0.01)
        assertEquals(0.0, overview.sparePartsPurchaseCost, 0.01)
        assertEquals(0.0, overview.estimatedGrossProfit, 0.01)

        assertEquals("₹5,500", WorkshopCalculations.formatInr(5500.0))
        assertEquals("₹1,25,000", WorkshopCalculations.formatInr(125000.0))
    }

    @Test
    fun viewModelHasStandardAndroidViewModelConstructorAndStateSerializesCleanly() {
        val ctor = com.example.viewmodel.WorkshopViewModel::class.java
            .getConstructor(android.app.Application::class.java)
        assertNotNull(ctor)

        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val adapter = moshi.adapter(WorkshopState::class.java)
        val initial = WorkshopSeedData.createInitialState()
        val json = adapter.toJson(initial)
        assertTrue(json.isNotBlank())
        val restored = adapter.fromJson(json)
        assertNotNull(restored)
        assertEquals(initial.jobs.size, restored!!.jobs.size)
        assertEquals(initial.inventory.size, restored.inventory.size)
    }
}
