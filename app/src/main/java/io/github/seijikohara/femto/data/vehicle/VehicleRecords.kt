package io.github.seijikohara.femto.data.vehicle

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * On-device vehicle records. The JSON document is intentionally a single
 * DataStore value: odometer corrections and maintenance history are committed
 * atomically and survive process death without introducing a second database.
 */
@Serializable
internal data class OdometerCorrection(
    val valueKm: Long,
    val recordedAtEpochMs: Long,
    val note: String = "",
)

@Serializable
internal data class MaintenanceRecord(
    val id: String,
    val item: MaintenanceItem,
    val servicedAtEpochMs: Long,
    val odometerKm: Long,
    val nextDueOdometerKm: Long? = null,
    val nextDueAtEpochMs: Long? = null,
    val note: String = "",
)

@Serializable
internal enum class MaintenanceItem {
    PERIODIC_SERVICE,
    ENGINE_OIL,
    TRANSMISSION_OIL,
    AIR_CONDITIONING,
    BRAKE_FLUID,
    COOLANT,
    AIR_FILTER,
    SPARK_PLUGS,
}

@Serializable
internal data class VehicleRecords(
    val currentOdometerKm: Long? = null,
    val odometerCorrections: List<OdometerCorrection> = emptyList(),
    val maintenance: List<MaintenanceRecord> = emptyList(),
) {
    companion object {
        val Empty = VehicleRecords()
    }
}

internal interface VehicleRecordsStore {
    val records: Flow<VehicleRecords>

    suspend fun setOdometer(
        valueKm: Long,
        note: String = "",
    )

    suspend fun addMaintenance(record: MaintenanceRecord)

    suspend fun clear()
}

private val Context.vehicleRecordsDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "vehicle_records")

internal class DataStoreVehicleRecordsStore(
    private val context: Context,
    private val now: () -> Long = System::currentTimeMillis,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    },
) : VehicleRecordsStore {
    private val mutex = Mutex()
    private val key = stringPreferencesKey("records_v1")

    override val records: Flow<VehicleRecords> =
        context.vehicleRecordsDataStore.data
            .map { prefs ->
                prefs[key]?.let { runCatching { json.decodeFromString<VehicleRecords>(it) }.getOrNull() }
                    ?: VehicleRecords.Empty
            }.catch { emit(VehicleRecords.Empty) }

    override suspend fun setOdometer(
        valueKm: Long,
        note: String,
    ) {
        require(valueKm >= 0L) { "Odometer must not be negative" }
        mutex.withLock {
            context.vehicleRecordsDataStore.edit { prefs ->
                val current = prefs[key]?.let { runCatching { json.decodeFromString<VehicleRecords>(it) }.getOrNull() }
                    ?: VehicleRecords.Empty
                val history = current.odometerCorrections +
                    OdometerCorrection(valueKm, now(), note.trim())
                prefs[key] =
                    json.encodeToString(current.copy(currentOdometerKm = valueKm, odometerCorrections = history))
            }
        }
    }

    override suspend fun addMaintenance(record: MaintenanceRecord) {
        require(record.odometerKm >= 0L) { "Service odometer must not be negative" }
        require(record.nextDueOdometerKm == null || record.nextDueOdometerKm >= record.odometerKm) {
            "Next due odometer cannot be below the service odometer"
        }
        require(record.nextDueAtEpochMs == null || record.nextDueAtEpochMs >= record.servicedAtEpochMs) {
            "Next due date cannot precede the service date"
        }
        mutex.withLock {
            context.vehicleRecordsDataStore.edit { prefs ->
                val current = prefs[key]?.let { runCatching { json.decodeFromString<VehicleRecords>(it) }.getOrNull() }
                    ?: VehicleRecords.Empty
                prefs[key] = json.encodeToString(current.copy(maintenance = current.maintenance + record))
            }
        }
    }

    override suspend fun clear() {
        mutex.withLock { context.vehicleRecordsDataStore.edit { it.remove(key) } }
    }
}
