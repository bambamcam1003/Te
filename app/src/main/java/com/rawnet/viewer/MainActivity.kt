package com.rawnet.viewer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.rawnet.viewer.data.PacketEntity
import com.rawnet.viewer.ui.CaptureViewModel
import com.rawnet.viewer.ui.HardwareScreen
import com.rawnet.viewer.ui.PacketDetailScreen
import com.rawnet.viewer.ui.PacketListScreen
import com.rawnet.viewer.ui.theme.RawNetTheme
import com.rawnet.viewer.vpn.CaptureVpnService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AppTab(val label: String) {
    PACKETS("Packets"),
    HARDWARE("Hardware")
}

class MainActivity : ComponentActivity() {

    private val viewModel: CaptureViewModel by viewModels()

    private val vpnPrepareLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) startCaptureService()
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* best-effort */ }

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@registerForActivityResult
        viewModel.exportPcap(uri) { success ->
            Toast.makeText(this, if (success) "Exported capture.pcap" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RawNetTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var selectedPacket by remember { mutableStateOf<PacketEntity?>(null) }
                    var tab by rememberSaveable { mutableStateOf(AppTab.PACKETS) }
                    val packets by viewModel.packets.collectAsState()
                    val packetCount by viewModel.packetCount.collectAsState()
                    val isCapturing by viewModel.isCapturing.collectAsState()
                    val lastError by viewModel.lastError.collectAsState()

                    val current = selectedPacket
                    if (current != null) {
                        PacketDetailScreen(
                            packet = packets.find { it.id == current.id } ?: current,
                            onBack = { selectedPacket = null }
                        )
                    } else {
                        Scaffold(
                            bottomBar = {
                                NavigationBar {
                                    NavigationBarItem(
                                        selected = tab == AppTab.PACKETS,
                                        onClick = { tab = AppTab.PACKETS },
                                        icon = { Icon(Icons.Filled.SettingsEthernet, contentDescription = null) },
                                        label = { Text(AppTab.PACKETS.label) }
                                    )
                                    NavigationBarItem(
                                        selected = tab == AppTab.HARDWARE,
                                        onClick = { tab = AppTab.HARDWARE },
                                        icon = { Icon(Icons.Filled.Memory, contentDescription = null) },
                                        label = { Text(AppTab.HARDWARE.label) }
                                    )
                                }
                            }
                        ) { padding ->
                            Surface(modifier = Modifier.fillMaxSize().padding(padding)) {
                                when (tab) {
                                    AppTab.PACKETS -> PacketListScreen(
                                        packets = packets,
                                        packetCount = packetCount,
                                        isCapturing = isCapturing,
                                        lastError = lastError,
                                        onToggleCapture = { onToggleCapture(isCapturing) },
                                        onClear = { viewModel.clearCapturedPackets() },
                                        onExport = { launchExport() },
                                        onPacketClick = { selectedPacket = it }
                                    )
                                    AppTab.HARDWARE -> HardwareScreen()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun onToggleCapture(isCapturing: Boolean) {
        if (isCapturing) {
            stopCaptureService()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            vpnPrepareLauncher.launch(prepareIntent)
        } else {
            startCaptureService()
        }
    }

    private fun startCaptureService() {
        val intent = Intent(this, CaptureVpnService::class.java).setAction(CaptureVpnService.ACTION_START)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopCaptureService() {
        val intent = Intent(this, CaptureVpnService::class.java).setAction(CaptureVpnService.ACTION_STOP)
        startService(intent)
    }

    private fun launchExport() {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        exportLauncher.launch("rawnet-capture-$stamp.pcap")
    }
}
