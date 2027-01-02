package io.github.seijikohara.femto.data.vehicle

/** Derived maintenance state; never changes the stored service history. */
internal enum class MaintenanceCondition { UNKNOWN, OK, DUE_SOON, OVERDUE }

internal data class MaintenanceStatus(
    val item: MaintenanceItem,
    val condition: MaintenanceCondition,
    val remainingKm: Long?,
    val remainingDays: Long?,
    val lastRecord: MaintenanceRecord?,
)

internal fun maintenanceStatus(
    item: MaintenanceItem,
    records: List<MaintenanceRecord>,
    currentOdometerKm: Long?,
    nowEpochMs: Long,
    dueSoonKm: Long = 500L,
    dueSoonDays: Long = 14L,
): MaintenanceStatus {
    require(dueSoonKm >= 0L)
    require(dueSoonDays >= 0L)
    val latest =
        records
            .asSequence()
            .filter { it.item == item }
            .maxByOrNull { it.servicedAtEpochMs }
            ?: return MaintenanceStatus(item, MaintenanceCondition.UNKNOWN, null, null, null)

    val kmLeft = latest.nextDueOdometerKm?.let { due -> currentOdometerKm?.let { due - it } }
    val daysLeft = latest.nextDueAtEpochMs?.let { due -> (due - nowEpochMs) / MILLIS_PER_DAY }
    if (kmLeft == null && daysLeft == null) {
        return MaintenanceStatus(item, MaintenanceCondition.UNKNOWN, null, null, latest)
    }
    val overdue = (kmLeft != null && kmLeft <= 0L) || (daysLeft != null && daysLeft <= 0L)
    val soon = (kmLeft != null && kmLeft <= dueSoonKm) || (daysLeft != null && daysLeft <= dueSoonDays)
    val condition = when {
        overdue -> MaintenanceCondition.OVERDUE
        soon -> MaintenanceCondition.DUE_SOON
        else -> MaintenanceCondition.OK
    }
    return MaintenanceStatus(item, condition, kmLeft, daysLeft, latest)
}

private const val MILLIS_PER_DAY = 86_400_000L
