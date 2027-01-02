package io.github.seijikohara.femto.data.vehicle

import org.junit.Assert.assertEquals
import org.junit.Test

class MaintenanceStatusTest {
    private val now = 1_800_000_000_000L

    private fun record(
        dueKm: Long? = null,
        dueAt: Long? = null,
    ) = MaintenanceRecord(
        id = "service-1",
        item = MaintenanceItem.ENGINE_OIL,
        servicedAtEpochMs = now - 30L * DAY,
        odometerKm = 50_000L,
        nextDueOdometerKm = dueKm,
        nextDueAtEpochMs = dueAt,
    )

    @Test
    fun noHistoryIsUnknown() {
        val status = maintenanceStatus(MaintenanceItem.ENGINE_OIL, emptyList(), 50_000L, now)
        assertEquals(MaintenanceCondition.UNKNOWN, status.condition)
    }

    @Test
    fun missingCurrentOdometerDoesNotReportKmOnlyMaintenanceAsNormal() {
        val status = maintenanceStatus(
            MaintenanceItem.ENGINE_OIL,
            listOf(record(dueKm = 55_000L)),
            null,
            now,
        )
        assertEquals(MaintenanceCondition.UNKNOWN, status.condition)
    }

    @Test
    fun distanceInsideThresholdIsDueSoon() {
        val status = maintenanceStatus(
            MaintenanceItem.ENGINE_OIL,
            listOf(record(dueKm = 50_400L)),
            50_000L,
            now,
        )
        assertEquals(MaintenanceCondition.DUE_SOON, status.condition)
        assertEquals(400L, status.remainingKm)
    }

    @Test
    fun reachedOdometerIsOverdue() {
        val status = maintenanceStatus(
            MaintenanceItem.ENGINE_OIL,
            listOf(record(dueKm = 50_000L)),
            50_000L,
            now,
        )
        assertEquals(MaintenanceCondition.OVERDUE, status.condition)
    }

    @Test
    fun dateInsideThresholdIsDueSoon() {
        val status = maintenanceStatus(
            MaintenanceItem.ENGINE_OIL,
            listOf(record(dueAt = now + 7L * DAY)),
            null,
            now,
        )
        assertEquals(MaintenanceCondition.DUE_SOON, status.condition)
    }

    @Test
    fun reachedDateIsOverdue() {
        val status = maintenanceStatus(
            MaintenanceItem.ENGINE_OIL,
            listOf(record(dueAt = now)),
            null,
            now,
        )
        assertEquals(MaintenanceCondition.OVERDUE, status.condition)
    }

    private companion object {
        const val DAY = 86_400_000L
    }
}
