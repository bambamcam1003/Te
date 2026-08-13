package com.rawnet.viewer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.rawnet.viewer.data.Direction
import com.rawnet.viewer.data.PacketEntity
import com.rawnet.viewer.vpn.net.IpUtils
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PacketListScreen(
    packets: List<PacketEntity>,
    packetCount: Int,
    isCapturing: Boolean,
    lastError: String?,
    onToggleCapture: () -> Unit,
    onClear: () -> Unit,
    onExport: () -> Unit,
    onPacketClick: (PacketEntity) -> Unit
) {
    var filterText by remember { mutableStateOf("") }
    val filtered = remember(packets, filterText) {
        if (filterText.isBlank()) packets
        else packets.filter { it.matches(filterText) }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) {
            val nearBottom = listState.firstVisibleItemIndex >= (filtered.size - 6).coerceAtLeast(0)
            if (nearBottom) listState.animateScrollToItem(filtered.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Raw Net Viewer  ·  $packetCount packets") }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(if (isCapturing) "Stop" else "Start") },
                icon = { Icon(if (isCapturing) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null) },
                onClick = onToggleCapture
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Filter by IP, port, or protocol") }
                )
                IconButton(onClick = onExport) {
                    Icon(Icons.Filled.Share, contentDescription = "Export as .pcap")
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear captured packets")
                }
            }

            if (lastError != null) {
                Text(
                    text = lastError,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            if (packets.isEmpty()) {
                Text(
                    text = if (isCapturing) {
                        "Capturing… traffic will appear here as your device sends and receives it."
                    } else {
                        "Tap Start to begin capturing this device's raw network traffic. " +
                            "You'll be asked to approve a local VPN connection — traffic never " +
                            "leaves the device."
                    },
                    modifier = Modifier.fillMaxWidth().padding(24.dp)
                )
            }

            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { it.id }) { packet ->
                    PacketRow(packet, onClick = { onPacketClick(packet) })
                }
            }
        }
    }
}

private fun PacketEntity.matches(query: String): Boolean {
    val q = query.trim()
    return sourceAddress.contains(q, ignoreCase = true) ||
        destinationAddress.contains(q, ignoreCase = true) ||
        sourcePort.toString() == q ||
        destinationPort.toString() == q ||
        IpUtils.protocolName(protocol).contains(q, ignoreCase = true)
}

private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

@Composable
private fun PacketRow(packet: PacketEntity, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (packet.direction == Direction.OUTBOUND.name) "↑" else "↓",
                fontFamily = FontFamily.Monospace
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${IpUtils.protocolName(packet.protocol)}  ${packet.sourceAddress}:${packet.sourcePort} → " +
                        "${packet.destinationAddress}:${packet.destinationPort}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = buildString {
                        append(timeFormat.format(packet.timestamp))
                        append("  ·  ${packet.length} bytes")
                        if (!packet.tcpFlags.isNullOrBlank()) append("  ·  ${packet.tcpFlags}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
