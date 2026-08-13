package com.rawnet.viewer.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.rawnet.viewer.R
import com.rawnet.viewer.RawNetApp
import com.rawnet.viewer.data.Direction
import com.rawnet.viewer.data.PacketEntityFactory
import com.rawnet.viewer.data.PacketRepository
import com.rawnet.viewer.vpn.net.Ipv4Header
import com.rawnet.viewer.vpn.net.TcpHeader
import com.rawnet.viewer.vpn.net.UdpHeader
import com.rawnet.viewer.vpn.relay.TcpSession
import com.rawnet.viewer.vpn.relay.TcpSessionManager
import com.rawnet.viewer.vpn.relay.UdpSession
import com.rawnet.viewer.vpn.relay.UdpSessionManager
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.Selector
import kotlin.concurrent.thread

/**
 * Establishes a local TUN interface, captures every IPv4 packet the device sends/receives
 * through it, and relays UDP/TCP flows to their real destinations so normal connectivity keeps
 * working while capture is active. See TcpSessionManager for the relay's known limitations.
 */
class CaptureVpnService : VpnService() {

    private lateinit var repository: PacketRepository

    private var vpnInterface: ParcelFileDescriptor? = null
    private var selector: Selector? = null
    private var udpManager: UdpSessionManager? = null
    private var tcpManager: TcpSessionManager? = null
    private var tunReaderThread: Thread? = null
    private var selectorThread: Thread? = null

    @Volatile private var running = false

    override fun onCreate() {
        super.onCreate()
        repository = (application as RawNetApp).repository
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCapture()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            startCapture()
        }
        return START_STICKY
    }

    override fun onRevoke() {
        stopCapture()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    private fun startCapture() {
        val builder = Builder()
            .setSession(getString(R.string.app_name))
            .addAddress(VIRTUAL_ADDRESS, 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("8.8.8.8")
            .addDnsServer("1.1.1.1")
            .setMtu(MTU)
            .setBlocking(true)
        try {
            builder.addDisallowedApplication(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
        }

        val iface = try {
            builder.establish()
        } catch (e: Exception) {
            CaptureStatus.setError("Failed to start capture: ${e.message}")
            stopSelf()
            return
        }
        if (iface == null) {
            CaptureStatus.setError("VPN permission was not granted")
            stopSelf()
            return
        }

        vpnInterface = iface
        running = true
        CaptureStatus.setError(null)
        CaptureStatus.setRunning(true)
        startForeground(NOTIFICATION_ID, buildNotification())

        val sel = Selector.open()
        selector = sel
        val tunWriter = TunWriter(FileOutputStream(iface.fileDescriptor))
        val udp = UdpSessionManager(this, sel, tunWriter) { data, length -> logPacket(Direction.INBOUND, data, length) }
        val tcp = TcpSessionManager(this, sel, tunWriter) { data, length -> logPacket(Direction.INBOUND, data, length) }
        udpManager = udp
        tcpManager = tcp

        selectorThread = thread(name = "RawNet-Selector") { runSelectorLoop(sel, udp, tcp) }
        tunReaderThread = thread(name = "RawNet-TunReader") { runTunReadLoop(iface, udp, tcp) }
    }

    private fun stopCapture() {
        if (!running && vpnInterface == null) return
        running = false
        selector?.wakeup()
        try {
            tunReaderThread?.join(1000)
        } catch (_: InterruptedException) {
        }
        try {
            selectorThread?.join(1000)
        } catch (_: InterruptedException) {
        }
        udpManager?.closeAll()
        tcpManager?.closeAll()
        try {
            selector?.close()
        } catch (_: IOException) {
        }
        try {
            vpnInterface?.close()
        } catch (_: IOException) {
        }
        vpnInterface = null
        selector = null
        udpManager = null
        tcpManager = null
        tunReaderThread = null
        selectorThread = null
        CaptureStatus.setRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun runTunReadLoop(iface: ParcelFileDescriptor, udp: UdpSessionManager, tcp: TcpSessionManager) {
        val input = FileInputStream(iface.fileDescriptor)
        val buffer = ByteArray(MTU + 64)
        var lastSweep = System.currentTimeMillis()
        while (running) {
            val length = try {
                input.read(buffer)
            } catch (e: IOException) {
                break
            }
            if (length <= 0) continue

            val ip = Ipv4Header.parse(buffer, 0, length)
            if (ip != null) {
                dispatchOutbound(ip, buffer, length, udp, tcp)
                logPacket(Direction.OUTBOUND, buffer.copyOf(length), length)
            }

            val now = System.currentTimeMillis()
            if (now - lastSweep > SWEEP_INTERVAL_MS) {
                udp.sweepIdle(UDP_IDLE_TIMEOUT_MS)
                tcp.sweepIdle(TCP_IDLE_TIMEOUT_MS)
                lastSweep = now
            }
        }
    }

    private fun dispatchOutbound(
        ip: Ipv4Header,
        buffer: ByteArray,
        length: Int,
        udp: UdpSessionManager,
        tcp: TcpSessionManager
    ) {
        val payloadOffset = ip.headerLength
        val payloadLength = length - payloadOffset
        if (payloadLength < 0) return

        when (ip.protocol) {
            Ipv4Header.PROTO_UDP -> {
                val header = UdpHeader.parse(buffer, payloadOffset, payloadLength) ?: return
                val dataOffset = payloadOffset + UdpHeader.HEADER_LENGTH
                val dataLength = payloadLength - UdpHeader.HEADER_LENGTH
                if (dataLength < 0) return
                udp.handleOutbound(ip, header, buffer, dataOffset, dataLength)
            }
            Ipv4Header.PROTO_TCP -> {
                val header = TcpHeader.parse(buffer, payloadOffset, payloadLength) ?: return
                val dataOffset = payloadOffset + header.headerLength
                val dataLength = payloadLength - header.headerLength
                if (dataLength < 0) return
                tcp.handleOutbound(ip, header, buffer, dataOffset, dataLength)
            }
            else -> {
                // ICMP and other protocols are captured for viewing but not relayed.
            }
        }
    }

    private fun runSelectorLoop(sel: Selector, udp: UdpSessionManager, tcp: TcpSessionManager) {
        while (running) {
            val ready = try {
                sel.select(1000)
            } catch (e: IOException) {
                break
            }
            if (!running) break
            if (ready == 0) continue

            val iterator = sel.selectedKeys().iterator()
            while (iterator.hasNext()) {
                val key = iterator.next()
                iterator.remove()
                if (!key.isValid) continue
                try {
                    when {
                        key.isConnectable -> tcp.handleConnectable(key)
                        key.isReadable -> when (key.attachment()) {
                            is UdpSession -> udp.handleReadable(key)
                            is TcpSession -> tcp.handleReadable(key)
                        }
                    }
                } catch (e: Exception) {
                    key.cancel()
                }
            }
        }
    }

    private fun logPacket(direction: Direction, data: ByteArray, length: Int) {
        repository.enqueue(PacketEntityFactory.fromRawPacket(direction, System.currentTimeMillis(), data, length))
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "Packet capture", NotificationManager.IMPORTANCE_LOW)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, CaptureVpnService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: Intent()
        val contentPendingIntent = PendingIntent.getActivity(
            this, 0, launchIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Capturing on-device network traffic")
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.rawnet.viewer.action.START"
        const val ACTION_STOP = "com.rawnet.viewer.action.STOP"

        private const val CHANNEL_ID = "capture"
        private const val NOTIFICATION_ID = 1
        private const val MTU = 1500
        private const val VIRTUAL_ADDRESS = "10.0.0.2"
        private const val UDP_IDLE_TIMEOUT_MS = 60_000L
        private const val TCP_IDLE_TIMEOUT_MS = 180_000L
        private const val SWEEP_INTERVAL_MS = 10_000L
    }
}
