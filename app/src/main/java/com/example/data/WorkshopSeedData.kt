package com.example.data

object WorkshopSeedData {

    fun createInitialState(now: Long = System.currentTimeMillis()): WorkshopState {
        val settings = WorkshopSettings(
            workshopName = "PushpaRaj Automobiles",
            workshopAddress = "",
            contactNumber = "",
            gstin = "",
            gstEnabled = true,
            defaultGstPercent = 18.0,
            defaultGstType = GstType.CGST_SGST,
            extraCostTolerancePercent = 10.0
        )

        val staff = listOf(
            StaffAccount("STF-1", "Workshop Admin", UserRole.ADMIN, "1234", ""),
            StaffAccount("STF-2", "Front Desk Staff", UserRole.RECEPTIONIST, "2345", ""),
            StaffAccount("STF-3", "Lead Mechanic", UserRole.MECHANIC, "3456", "")
        )

        return WorkshopState(
            settings = settings,
            staff = staff,
            customers = emptyList(),
            vehicles = emptyList(),
            jobs = emptyList(),
            suppliers = emptyList(),
            inventory = emptyList(),
            partRequests = emptyList(),
            stockMovements = emptyList(),
            invoices = emptyList(),
            notifications = emptyList(),
            nextJobSequence = 101,
            nextInvoiceSequence = 1
        )
    }
}
