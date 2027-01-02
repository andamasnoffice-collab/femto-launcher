package io.github.seijikohara.femto.ui.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.seijikohara.femto.ui.home.components.MapOfflineCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun MapOfflineDialog(
    styleUrls: List<String>,
    tileHost: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cache = remember(context) { MapOfflineCache.get(context) }
    val scope = rememberCoroutineScope()
    var latitude by remember { mutableStateOf("") }
    var longitude by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf("5") }
    var minZoom by remember { mutableStateOf("10") }
    var maxZoom by remember { mutableStateOf("14") }
    var progress by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var cacheSizeBytes by remember { mutableStateOf(cache.cacheSizeBytes()) }
    var running by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }

    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text("Download offline map area") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Enter the centre of the area. The download is stored on this device " +
                        "and remains available after restarting the launcher.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latitude,
                        onValueChange = { latitude = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Latitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        value = longitude,
                        onValueChange = { longitude = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Longitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                OutlinedTextField(
                    value = radius,
                    onValueChange = { radius = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Radius (km)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minZoom,
                        onValueChange = { minZoom = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Minimum zoom") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = maxZoom,
                        onValueChange = { maxZoom = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Maximum zoom") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                Text(
                    "Vector map data is available up to zoom 14. A maximum of 5,000 tiles " +
                        "is allowed per download. The device cache can use up to 512 MB.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (styleUrls.isEmpty()) {
                    Text(
                        "The current custom style is not hosted by VersaTiles. Select a " +
                            "built-in VersaTiles theme before downloading a complete offline area.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (running) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(progressLabel, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "Saved map cache: " + "%.1f".format(cacheSizeBytes / (1024.0 * 1024.0)) + " MB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (status.isNotBlank()) {
                    Text(status, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    enabled = !running,
                    onClick = {
                        cache.clear()
                        cacheSizeBytes = cache.cacheSizeBytes()
                        status = "Offline map cache cleared."
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Clear cache") }
                Button(
                    enabled = !running && styleUrls.isNotEmpty(),
                    onClick = {
                        val lat = latitude.toDoubleOrNull()
                        val lon = longitude.toDoubleOrNull()
                        val distance = radius.toDoubleOrNull()
                        val low = minZoom.toIntOrNull()
                        val high = maxZoom.toIntOrNull()
                        if (lat == null || lon == null || distance == null || low == null || high == null) {
                            status = "Enter valid numeric coordinates, radius and zoom levels."
                        } else {
                            running = true
                            progress = 0f
                            status = ""
                            job =
                                scope.launch {
                                    try {
                                        val result =
                                            cache.downloadRegion(
                                                lat,
                                                lon,
                                                distance,
                                                low,
                                                high,
                                                styleUrls = styleUrls,
                                                tileHost = tileHost,
                                            ) { done, total ->
                                                progress = if (total == 0) 1f else done.toFloat() / total
                                                progressLabel = "$done / $total tiles"
                                            }
                                        cacheSizeBytes = cache.cacheSizeBytes()
                                        status =
                                            "Downloaded ${result.downloaded} of ${result.total} tiles; " +
                                                "${result.failed} failed."
                                    } catch (error: IllegalArgumentException) {
                                        status = error.message ?: "Invalid download area."
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        status = error.message ?: "Map download failed."
                                    } finally {
                                        running = false
                                        job = null
                                    }
                                }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(if (running) "Downloading…" else "Download") }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (running) {
                        job?.cancel()
                        running = false
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(if (running) "Cancel" else "Close") }
        },
    )
}
