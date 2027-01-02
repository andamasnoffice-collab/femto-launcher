package io.github.seijikohara.femto.ui.settings.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.seijikohara.femto.data.vehicle.DataStoreVehicleRecordsStore
import io.github.seijikohara.femto.data.vehicle.VehicleRecords
import io.github.seijikohara.femto.ui.home.components.VehiclePanel
import kotlinx.coroutines.launch

/**
 * Dedicated vehicle settings page. Editing and service history live here,
 * separate from the compact dashboard panels.
 */
@Composable
internal fun VehicleSection(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { DataStoreVehicleRecordsStore(context) }
    val records by store.records.collectAsState(initial = VehicleRecords.Empty)
    val scope = rememberCoroutineScope()

    VehiclePanel(
        records = records,
        onSaveOdometer = { value, note ->
            scope.launch { store.setOdometer(value, note) }
        },
        onAddMaintenance = { record ->
            scope.launch { store.addMaintenance(record) }
        },
        modifier = modifier,
    )
}
