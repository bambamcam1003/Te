package com.rawnet.viewer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.rawnet.viewer.hardware.HardwareSnapshot
import com.rawnet.viewer.hardware.HardwareStatsCollector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val REFRESH_INTERVAL_MS = 1000L

@Composable
fun HardwareScreen() {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf<HardwareSnapshot?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            snapshot = withContext(Dispatchers.Default) { HardwareStatsCollector.collect(context) }
            delay(REFRESH_INTERVAL_MS)
        }
    }

    val current = snapshot
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = "Hardware",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (current == null) {
            Text("Reading device sensors…")
            return@Column
        }

        SectionCard(title = "Device") {
            StatRow("Model", "${current.manufacturer} ${current.model}")
            StatRow("Android", "${current.androidRelease} (API ${current.sdkInt})")
        }

        SectionCard(title = "CPU") {
            StatRow("SoC temperature", current.cpuTempCelsius.formatCelsius())
            current.cpuCoreFrequencies.forEach { core ->
                StatRow(
                    "Core ${core.core}",
                    "${core.currentMHz?.let { "$it MHz" } ?: "N/A"}" +
                        (core.maxMHz?.let { "  (max $it MHz)" } ?: "")
                )
            }
        }

        SectionCard(title = "Battery") {
            StatRow("Level", current.batteryLevelPercent?.let { "$it%" } ?: "N/A")
            StatRow("Status", current.batteryStatus ?: "N/A")
            StatRow("Power source", current.batteryPluggedSource ?: "N/A")
            StatRow("Temperature", current.batteryTempCelsius.formatCelsius())
            StatRow("Voltage", current.batteryVoltageMilliVolts?.let { "$it mV" } ?: "N/A")
            StatRow("Technology", current.batteryTechnology ?: "N/A")
        }

        SectionCard(title = "Memory") {
            StatRow("Used", "${current.ramUsedMB} MB / ${current.ramTotalMB} MB")
            if (current.ramLowMemory) StatRow("Status", "Low memory")
        }

        SectionCard(title = "Storage") {
            StatRow("Used", "%.1f GB / %.1f GB".format(current.storageUsedGB, current.storageTotalGB))
        }

        Text(
            text = "Some values may show N/A — several manufacturers restrict raw sensor " +
                "access for non-root apps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

private fun Float?.formatCelsius(): String = this?.let { "%.1f °C".format(it) } ?: "N/A"

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
            content()
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace)
    }
}
