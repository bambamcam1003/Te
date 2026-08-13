package com.rawnet.viewer.data

import com.rawnet.viewer.vpn.net.IpUtils
import com.rawnet.viewer.vpn.net.Ipv4Header
import com.rawnet.viewer.vpn.net.TcpHeader
import com.rawnet.viewer.vpn.net.UdpHeader

/** Parses a raw IPv4 packet's headers for display metadata and wraps the full raw bytes for storage. */
object PacketEntityFactory {

    fun fromRawPacket(direction: Direction, timestamp: Long, data: ByteArray, length: Int): PacketEntity {
        val raw = if (length == data.size) data else data.copyOf(length)
        val ip = Ipv4Header.parse(raw, 0, length)
            ?: return PacketEntity(
                timestamp = timestamp,
                direction = direction.name,
                protocol = -1,
                sourceAddress = "?",
                sourcePort = 0,
                destinationAddress = "?",
                destinationPort = 0,
                length = length,
                tcpFlags = null,
                data = raw
            )

        val payloadOffset = ip.headerLength
        val payloadLength = length - payloadOffset
        var sourcePort = 0
        var destinationPort = 0
        var tcpFlags: String? = null

        if (payloadLength > 0) {
            when (ip.protocol) {
                Ipv4Header.PROTO_TCP -> TcpHeader.parse(raw, payloadOffset, payloadLength)?.let { tcp ->
                    sourcePort = tcp.sourcePort
                    destinationPort = tcp.destinationPort
                    tcpFlags = tcp.flagsSummary()
                }
                Ipv4Header.PROTO_UDP -> UdpHeader.parse(raw, payloadOffset, payloadLength)?.let { udp ->
                    sourcePort = udp.sourcePort
                    destinationPort = udp.destinationPort
                }
            }
        }

        return PacketEntity(
            timestamp = timestamp,
            direction = direction.name,
            protocol = ip.protocol,
            sourceAddress = IpUtils.toDottedString(ip.sourceAddress),
            sourcePort = sourcePort,
            destinationAddress = IpUtils.toDottedString(ip.destinationAddress),
            destinationPort = destinationPort,
            length = length,
            tcpFlags = tcpFlags,
            data = raw
        )
    }
}
