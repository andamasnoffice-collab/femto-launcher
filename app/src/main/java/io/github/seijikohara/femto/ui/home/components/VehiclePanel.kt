package io.github.seijikohara.femto.ui.home.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.seijikohara.femto.data.vehicle.MaintenanceCondition
import io.github.seijikohara.femto.data.vehicle.MaintenanceItem
import io.github.seijikohara.femto.data.vehicle.MaintenanceRecord
import io.github.seijikohara.femto.data.vehicle.VehicleRecords
import io.github.seijikohara.femto.data.vehicle.maintenanceStatus
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Compact vehicle records panel. Values shown here are sourced only from the
 * persisted vehicle record store; no simulated odometer or TPMS measurements.
 */
@Composable
internal fun VehiclePanel(
    records: VehicleRecords,
    onSaveOdometer: (Long, String) -> Unit,
    onAddMaintenance: (MaintenanceRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    var odometerInput by remember(records.currentOdometerKm) {
        mutableStateOf(records.currentOdometerKm?.toString().orEmpty())
    }
    var note by remember { mutableStateOf("") }
    var serviceOdometer by remember(records.currentOdometerKm) {
        mutableStateOf(records.currentOdometerKm?.toString().orEmpty())
    }
    var selectedItem by remember { mutableStateOf(MaintenanceItem.PERIODIC_SERVICE) }
    var intervalKm by remember(selectedItem) { mutableStateOf(defaultIntervalKm(selectedItem).toString()) }
    var dueDate by remember { mutableStateOf("") }
    var tpmsDemoEnabled by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        shape = MaterialTheme.shapes.large,
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(
                    max = 500.dp,
                ).verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text("HONDA FREED GB3", style = MaterialTheme.typography.titleSmall)
            Canvas(modifier = Modifier.fillMaxWidth().height(76.dp)) {
                val body = Color(0xFFF4F5F7)
                val glass = Color(0xFF536575)
                val wheel = Color(0xFF20252B)
                val baseY = size.height * 0.66f
                drawRoundRect(
                    body,
                    Offset(size.width * 0.12f, baseY - 25.dp.toPx()),
                    Size(size.width * 0.76f, 32.dp.toPx()),
                    androidx.compose.ui.geometry
                        .CornerRadius(13.dp.toPx()),
                )
                drawRoundRect(
                    body,
                    Offset(size.width * 0.30f, baseY - 47.dp.toPx()),
                    Size(size.width * 0.42f, 27.dp.toPx()),
                    androidx.compose.ui.geometry
                        .CornerRadius(10.dp.toPx()),
                )
                drawRoundRect(
                    glass,
                    Offset(size.width * 0.34f, baseY - 43.dp.toPx()),
                    Size(size.width * 0.16f, 19.dp.toPx()),
                    androidx.compose.ui.geometry
                        .CornerRadius(4.dp.toPx()),
                )
                drawRoundRect(
                    glass,
                    Offset(size.width * 0.52f, baseY - 43.dp.toPx()),
                    Size(size.width * 0.16f, 19.dp.toPx()),
                    androidx.compose.ui.geometry
                        .CornerRadius(4.dp.toPx()),
                )
                drawCircle(wheel, 12.dp.toPx(), Offset(size.width * 0.29f, baseY + 7.dp.toPx()))
                drawCircle(wheel, 12.dp.toPx(), Offset(size.width * 0.70f, baseY + 7.dp.toPx()))
                drawCircle(Color.LightGray, 5.dp.toPx(), Offset(size.width * 0.29f, baseY + 7.dp.toPx()))
                drawCircle(Color.LightGray, 5.dp.toPx(), Offset(size.width * 0.70f, baseY + 7.dp.toPx()))
            }
            Text(
                "Odometer: ${records.currentOdometerKm?.let { "%,d km".format(it) } ?: "Belum diisi"}",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    value = odometerInput,
                    onValueChange = { value -> odometerInput = value.filter(Char::isDigit) },
                    modifier = Modifier.weight(1f).padding(8.dp),
                    singleLine = true,
                    decorationBox = { inner ->
                        if (odometerInput.isEmpty()) Text("Masukkan odometer (km)")
                        inner()
                    },
                )
                Button(onClick = {
                    odometerInput.toLongOrNull()?.let { onSaveOdometer(it, note) }
                }, enabled = odometerInput.isNotBlank()) {
                    Text("Simpan")
                }
            }
            Text("Catatan odometer (opsional)", style = MaterialTheme.typography.labelSmall)
            BasicTextField(value = note, onValueChange = {
                note = it
            }, modifier = Modifier.fillMaxWidth().padding(6.dp), singleLine = true)
            Text("Tambah catatan servis", style = MaterialTheme.typography.titleSmall)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val maintenanceChoices = listOf(
                    MaintenanceItem.PERIODIC_SERVICE to "Servis",
                    MaintenanceItem.ENGINE_OIL to "Oli mesin",
                    MaintenanceItem.TRANSMISSION_OIL to "Oli matic",
                    MaintenanceItem.AIR_CONDITIONING to "AC",
                    MaintenanceItem.BRAKE_FLUID to "Minyak rem",
                    MaintenanceItem.COOLANT to "Coolant",
                    MaintenanceItem.AIR_FILTER to "Filter udara",
                    MaintenanceItem.SPARK_PLUGS to "Busi",
                )
                maintenanceChoices.chunked(2).forEach { choices ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.forEach { (item, label) ->
                            Button(modifier = Modifier.weight(1f), onClick = { selectedItem = item }) {
                                Text((if (selectedItem == item) "• " else "") + label)
                            }
                        }
                    }
                }
            }
            BasicTextField(value = serviceOdometer, onValueChange = {
                serviceOdometer = it.filter(Char::isDigit)
            }, modifier = Modifier.fillMaxWidth().padding(6.dp), singleLine = true, decorationBox = { inner ->
                if (serviceOdometer.isEmpty()) Text("Odometer saat servis (km)")
                inner()
            })
            Text("Interval penggantian / pemeriksaan (km)", style = MaterialTheme.typography.labelSmall)
            BasicTextField(value = intervalKm, onValueChange = {
                intervalKm = it.filter(Char::isDigit)
            }, modifier = Modifier.fillMaxWidth().padding(6.dp), singleLine = true, decorationBox = { inner ->
                if (intervalKm.isEmpty()) Text("Contoh: 5.000 km")
                inner()
            })
            Text(
                "Jatuh tempo dihitung otomatis dari odometer saat servis. Interval dapat diubah sesuai buku manual dan kondisi kendaraan.",
                style = MaterialTheme.typography.bodySmall,
            )
            val calculatedDue = serviceOdometer.toLongOrNull()?.let { serviced ->
                intervalKm.toLongOrNull()?.takeIf { it > 0L }?.let { interval ->
                    runCatching { Math.addExact(serviced, interval) }.getOrNull()
                }
            }
            Text(
                calculatedDue?.let { "Jadwal berikutnya: %,d km".format(it) }
                    ?: "Masukkan odometer dan interval yang valid",
                style = MaterialTheme.typography.labelMedium,
            )
            BasicTextField(value = dueDate, onValueChange = {
                dueDate = it
            }, modifier = Modifier.fillMaxWidth().padding(6.dp), singleLine = true, decorationBox = { inner ->
                if (dueDate.isEmpty()) Text("Tanggal jatuh tempo YYYY-MM-DD (opsional)")
                inner()
            })
            Button(
                onClick = {
                    val servicedKm = serviceOdometer.toLongOrNull()
                    val interval = intervalKm.toLongOrNull()
                    val dueKm = servicedKm?.let { serviced ->
                        interval?.takeIf { it > 0L }?.let { step ->
                            runCatching { Math.addExact(serviced, step) }.getOrNull()
                        }
                    }
                    val serviceAt = System.currentTimeMillis()
                    val dueAt = dueDate
                        .takeIf {
                            it.isNotBlank()
                        }?.let {
                            runCatching {
                                LocalDate
                                    .parse(
                                        it,
                                    ).atStartOfDay(ZoneId.systemDefault())
                                    .toInstant()
                                    .toEpochMilli()
                            }.getOrNull()
                        }
                    if (servicedKm != null && interval != null && interval > 0L && dueKm != null &&
                        (dueDate.isBlank() || (dueAt != null && dueAt >= serviceAt))
                    ) {
                        onAddMaintenance(
                            MaintenanceRecord(
                                UUID.randomUUID().toString(),
                                selectedItem,
                                serviceAt,
                                servicedKm,
                                dueKm,
                                dueAt,
                                note,
                            ),
                        )
                        dueDate = ""
                    }
                },
                enabled = serviceOdometer.isNotBlank() && intervalKm.toLongOrNull()?.let {
                    it > 0L
                } == true,
            ) { Text("Simpan servis") }
            val now = System.currentTimeMillis()
            val currentStatuses = MaintenanceItem.entries.map { item ->
                maintenanceStatus(item, records.maintenance, records.currentOdometerKm, now)
            }
            val urgentCount = currentStatuses.count {
                it.condition == MaintenanceCondition.DUE_SOON || it.condition == MaintenanceCondition.OVERDUE
            }
            if (urgentCount > 0) {
                Text(
                    if (currentStatuses.any { it.condition == MaintenanceCondition.OVERDUE }) {
                        "PERLU PERAWATAN — ada item yang sudah melewati jadwal"
                    } else {
                        "PENGINGAT — ada item yang mendekati jadwal servis"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            MaintenanceItem.entries.forEach { item ->
                val status = currentStatuses.first { it.item == item }
                val label = when (item) {
                    MaintenanceItem.PERIODIC_SERVICE -> "Servis berkala"
                    MaintenanceItem.ENGINE_OIL -> "Oli mesin"
                    MaintenanceItem.TRANSMISSION_OIL -> "Oli matic"
                    MaintenanceItem.AIR_CONDITIONING -> "AC"
                    MaintenanceItem.BRAKE_FLUID -> "Minyak rem"
                    MaintenanceItem.COOLANT -> "Coolant"
                    MaintenanceItem.AIR_FILTER -> "Filter udara"
                    MaintenanceItem.SPARK_PLUGS -> "Busi"
                }
                val state = when (status.condition) {
                    MaintenanceCondition.UNKNOWN -> "Belum ada riwayat"
                    MaintenanceCondition.OK -> "Normal"
                    MaintenanceCondition.DUE_SOON -> "Segera servis"
                    MaintenanceCondition.OVERDUE -> "Terlambat"
                }
                val detail = buildList {
                    status.remainingKm?.let {
                        add(
                            if (it >=
                                0L
                            ) {
                                "sisa %,d km".format(it)
                            } else {
                                "lewat %,d km".format(-it)
                            },
                        )
                    }
                    status.remainingDays?.let { add(if (it >= 0L) "sisa $it hari" else "lewat ${-it} hari") }
                }.joinToString(" · ")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                state,
                                style = MaterialTheme.typography.labelMedium,
                                color = when (status.condition) {
                                    MaintenanceCondition.OVERDUE -> MaterialTheme.colorScheme.error
                                    MaintenanceCondition.DUE_SOON -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Text(
                            detail.ifBlank { "Interval / jadwal belum tersedia" },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        status.lastRecord?.let { last ->
                            Text(
                                "Servis terakhir: %,d km · ".format(last.odometerKm) +
                                    java.text.DateFormat
                                        .getDateInstance()
                                        .format(java.util.Date(last.servicedAtEpochMs)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Text("Riwayat servis (${records.maintenance.size})", style = MaterialTheme.typography.labelMedium)
            records.maintenance.sortedByDescending { it.servicedAtEpochMs }.take(5).forEach { entry ->
                val itemName = when (entry.item) {
                    MaintenanceItem.PERIODIC_SERVICE -> "Servis berkala"
                    MaintenanceItem.ENGINE_OIL -> "Oli mesin"
                    MaintenanceItem.TRANSMISSION_OIL -> "Oli matic"
                    MaintenanceItem.AIR_CONDITIONING -> "AC"
                    MaintenanceItem.BRAKE_FLUID -> "Minyak rem"
                    MaintenanceItem.COOLANT -> "Coolant"
                    MaintenanceItem.AIR_FILTER -> "Filter udara"
                    MaintenanceItem.SPARK_PLUGS -> "Busi"
                }
                Text(
                    "$itemName · %,d km · ".format(entry.odometerKm) +
                        java.text.DateFormat
                            .getDateInstance()
                            .format(java.util.Date(entry.servicedAtEpochMs)) +
                        entry.note
                            .takeIf { it.isNotBlank() }
                            ?.let { " · $it" }
                            .orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                )
                entry.nextDueOdometerKm?.let { due ->
                    Text(
                        "Interval: %,d km · Berikutnya %,d km".format(due - entry.odometerKm, due),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Text(
                "Riwayat koreksi odometer (${records.odometerCorrections.size})",
                style = MaterialTheme.typography.labelMedium,
            )
            records.odometerCorrections.takeLast(3).asReversed().forEach { correction ->
                Text(
                    "%,d km · %s".format(
                        correction.valueKm,
                        java.text.DateFormat
                            .getDateTimeInstance()
                            .format(java.util.Date(correction.recordedAtEpochMs)),
                    ) +
                        correction.note
                            .takeIf { it.isNotBlank() }
                            ?.let { " · $it" }
                            .orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("TPMS", style = MaterialTheme.typography.labelLarge)
                Button(onClick = { tpmsDemoEnabled = !tpmsDemoEnabled }) {
                    Text(if (tpmsDemoEnabled) "Matikan demo" else "Aktifkan DEMO")
                }
            }
            if (tpmsDemoEnabled) {
                Text("MODE DEMO — bukan pembacaan sensor nyata", style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Depan kiri  32 PSI / 31°C")
                    Text("Depan kanan 32 PSI / 30°C")
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Belakang kiri 31 PSI / 30°C")
                    Text("Belakang kanan 31 PSI / 30°C")
                }
            } else {
                Text("Sensor TPMS belum terhubung", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun defaultIntervalKm(item: MaintenanceItem): Long =
    when (item) {
        MaintenanceItem.PERIODIC_SERVICE -> 10_000L
        MaintenanceItem.ENGINE_OIL -> 5_000L
        MaintenanceItem.TRANSMISSION_OIL -> 40_000L
        MaintenanceItem.AIR_CONDITIONING -> 10_000L
        MaintenanceItem.BRAKE_FLUID -> 40_000L
        MaintenanceItem.COOLANT -> 40_000L
        MaintenanceItem.AIR_FILTER -> 20_000L
        MaintenanceItem.SPARK_PLUGS -> 100_000L
    }
