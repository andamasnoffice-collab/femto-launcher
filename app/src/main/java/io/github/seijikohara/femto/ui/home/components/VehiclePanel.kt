package io.github.seijikohara.femto.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.seijikohara.femto.data.vehicle.MaintenanceCondition
import io.github.seijikohara.femto.data.vehicle.MaintenanceItem
import io.github.seijikohara.femto.data.vehicle.maintenanceStatus
import io.github.seijikohara.femto.data.vehicle.VehicleRecords

/**
 * Compact vehicle records panel. Values shown here are sourced only from the
 * persisted vehicle record store; no simulated odometer or TPMS measurements.
 */
@Composable
internal fun VehiclePanel(
    records: VehicleRecords,
    onSaveOdometer: (Long, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var odometerInput by remember(records.currentOdometerKm) {
        mutableStateOf(records.currentOdometerKm?.toString().orEmpty())
    }
    var note by remember { mutableStateOf("") }
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        shape = MaterialTheme.shapes.large,
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text("HONDA FREED GB3", style = MaterialTheme.typography.titleSmall)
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
            val now = System.currentTimeMillis()
            MaintenanceItem.entries.forEach { item ->
                val status = maintenanceStatus(item, records.maintenance, records.currentOdometerKm, now)
                val label = when (item) {
                    MaintenanceItem.PERIODIC_SERVICE -> "Servis berkala"
                    MaintenanceItem.ENGINE_OIL -> "Oli mesin"
                    MaintenanceItem.TRANSMISSION_OIL -> "Oli matic"
                    MaintenanceItem.AIR_CONDITIONING -> "AC"
                }
                val state = when (status.condition) {
                    MaintenanceCondition.UNKNOWN -> "Belum ada riwayat"
                    MaintenanceCondition.OK -> "Normal"
                    MaintenanceCondition.DUE_SOON -> "Segera servis"
                    MaintenanceCondition.OVERDUE -> "Terlambat"
                }
                Text("$label: $state", style = MaterialTheme.typography.bodyMedium)
            }
            Text("Riwayat koreksi odometer: ${records.odometerCorrections.size} entri", style = MaterialTheme.typography.bodySmall)
            Text("TPMS: sensor belum terhubung", style = MaterialTheme.typography.bodySmall)
        }
    }
}
