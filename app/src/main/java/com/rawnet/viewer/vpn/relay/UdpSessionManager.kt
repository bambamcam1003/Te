package com.rawnet.viewer.vpn.relay

import android.net.VpnService
import com.rawnet.viewer.vpn.TunWriter
import com.rawnet.viewer.vpn.net.IpUtils
import com.rawnet.viewer.vpn.net.Ipv4Header
import com.rawnet.viewer.vpn.net.UdpHeader
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.ClosedChannelException
import java.nio.channels.DatagramChannel
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.util.concurrent.ConcurrentHashMap

/**
 * NATs outbound UDP datagrams read from the TUN device to real sockets (one per
 * client-port/remote-endpoint tuple) and turns responses back into IPv4/UDP
 * packets addressed to the device. [handleOutbound] runs on the TUN-reading
 * thread; [handleReadable] runs on the selector thread.
 */
class UdpSessionManager(
    private val vpnService: VpnService,
    private val selector: Selector,
    private val tunWriter: TunWriter,
    private val onInboundPacket: (ByteArray, Int) -> Unit
) {
    private val sessions = ConcurrentHashMap<SessionKey, UdpSession>()
    private val readBuffer = ByteBuffer.allocate(65507)

    fun handleOutbound(ip: Ipv4Header, udp: UdpHeader, payload: ByteArray, payloadOffset: Int, payloadLength: Int) {
        val key = SessionKey(
            Ipv4Header.PROTO_UDP, udp.sourcePort,
            IpUtils.toDottedString(ip.destinationAddress), udp.destinationPort
        )
        var session = sessions[key]
        if (session == null) {
            val channel = try {
                DatagramChannel.open()
            } catch (e: IOException) {
                return
            }
            try {
                channel.configureBlocking(false)
                vpnService.protect(channel.socket())
                channel.connect(InetSocketAddress(InetAddress.getByAddress(ip.destinationAddress), udp.destinationPort))
            } catch (e: IOException) {
                closeQuietly(channel)
                return
            }
            session = UdpSession(
                key, channel,
                ip.sourceAddress.copyOf(), udp.sourcePort,
                ip.destinationAddress.copyOf(), udp.destinationPort
            )
            sessions[key] = session
            try {
                channel.register(selector, SelectionKey.OP_READ, session)
            } catch (e: ClosedChannelException) {
                sessions.remove(key)
                return
            }
            selector.wakeup()
        }
        session.lastActivity = System.currentTimeMillis()
        try {
            session.channel.write(ByteBuffer.wrap(payload, payloadOffset, payloadLength))
        } catch (e: IOException) {
            removeSession(session)
        }
    }

    fun handleReadable(selectionKey: SelectionKey) {
        val session = selectionKey.attachment() as? UdpSession ?: return
        readBuffer.clear()
        val n = try {
            session.channel.read(readBuffer)
        } catch (e: IOException) {
            -1
        }
        if (n <= 0) {
            if (n < 0) removeSession(session)
            return
        }
        session.lastActivity = System.currentTimeMillis()
        readBuffer.flip()
        val payload = ByteArray(readBuffer.remaining())
        readBuffer.get(payload)

        val packet = ByteArray(Ipv4Header.MIN_HEADER_LENGTH + UdpHeader.HEADER_LENGTH + payload.size)
        val length = UdpHeader.buildDatagram(
            packet, 0,
            session.remoteAddress, session.clientAddress,
            session.remotePort, session.clientPort,
            payload, 0, payload.size,
            ttl = 64, identification = tunWriter.nextIdentification()
        )
        tunWriter.write(packet, length)
        onInboundPacket(packet, length)
    }

    fun sweepIdle(timeoutMs: Long) {
        val now = System.currentTimeMillis()
        val iterator = sessions.entries.iterator()
        while (iterator.hasNext()) {
            val session = iterator.next().value
            if (now - session.lastActivity > timeoutMs) {
                iterator.remove()
                closeQuietly(session.channel)
            }
        }
    }

    fun closeAll() {
        sessions.values.forEach { closeQuietly(it.channel) }
        sessions.clear()
    }

    private fun removeSession(session: UdpSession) {
        sessions.remove(session.key)
        closeQuietly(session.channel)
    }

    private fun closeQuietly(channel: DatagramChannel) {
        try {
            channel.close()
        } catch (_: IOException) {
        }
    }
}
