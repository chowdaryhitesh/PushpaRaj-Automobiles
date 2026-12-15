package com.example.data

object WorkshopSeedData {

    fun defaultStaffAccounts(): List<StaffAccount> = listOf(
        StaffAccount("STF-1", "Workshop Admin", UserRole.ADMIN, "1234", ""),
        StaffAccount("STF-2", "Receptionist", UserRole.RECEPTIONIST, "2345", ""),
        StaffAccount("STF-3", "Mechanic 1", UserRole.MECHANIC, "3456", ""),
        StaffAccount("STF-4", "Mechanic 2", UserRole.MECHANIC, "4567", ""),
        StaffAccount("STF-5", "Mechanic 3", UserRole.MECHANIC, "5678", "")
    )

    /**
     * Ensures every workshop has at least 1 Admin, 1 Receptionist, and 3 Mechanics
     * while preserving any customized names, phone numbers, and PINs on existing accounts.
     */
    fun ensureRequiredStaffRoster(existing: List<StaffAccount>): List<StaffAccount> {
        val result = existing.toMutableList()
        val usedPins = result.map { it.pin }.toMutableSet()

        fun nextUniquePin(preferred: String): String {
            if (preferred !in usedPins) {
                usedPins.add(preferred)
                return preferred
            }
            for (candidate in 1000..9999) {
                val p = candidate.toString()
                if (p !in usedPins) {
                    usedPins.add(p)
                    return p
                }
            }
            return preferred
        }

        if (result.none { it.role == UserRole.ADMIN && it.active }) {
            result.add(0, StaffAccount("STF-1", "Workshop Admin", UserRole.ADMIN, nextUniquePin("1234"), ""))
        }
        if (result.none { it.role == UserRole.RECEPTIONIST && it.active }) {
            result.add(StaffAccount("STF-2", "Receptionist", UserRole.RECEPTIONIST, nextUniquePin("2345"), ""))
        }

        val defaultMechanics = listOf(
            Triple("STF-3", "Mechanic 1", "3456"),
            Triple("STF-4", "Mechanic 2", "4567"),
            Triple("STF-5", "Mechanic 3", "5678")
        )
        var mechCount = result.count { it.role == UserRole.MECHANIC && it.active }
        for ((defId, defName, defPin) in defaultMechanics) {
            if (mechCount >= 3) break
            if (result.none { it.id == defId }) {
                result.add(StaffAccount(defId, defName, UserRole.MECHANIC, nextUniquePin(defPin), ""))
                mechCount++
            }
        }
        return result
    }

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

        return WorkshopState(
            settings = settings,
            staff = defaultStaffAccounts(),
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
