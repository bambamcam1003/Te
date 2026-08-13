package com.rawnet.viewer.vpn.net

import java.nio.charset.StandardCharsets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TcpHeaderTest {

    @Test
    fun `build then parse round-trips fields, flags, payload and checksum`() {
        val src = byteArrayOf(10, 0, 0, 2)
        val dst = byteArrayOf(93, 184.toByte(), 216.toByte(), 34)
        val payload = "GET / HTTP/1.1\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)

        val packet = ByteArray(Ipv4Header.MIN_HEADER_LENGTH + TcpHeader.MIN_HEADER_LENGTH + payload.size)
        val length = TcpHeader.buildSegment(
            packet, 0,
            sourceAddress = src, destinationAddress = dst,
            sourcePort = 54321, destinationPort = 443,
            sequenceNumber = 1000L, acknowledgmentNumber = 2000L,
            flags = TcpHeader.PSH or TcpHeader.ACK, window = 65535,
            payload = payload, payloadOffset = 0, payloadLength = payload.size,
            ttl = 64, identification = 7
        )
        assertEquals(packet.size, length)

        val ip = Ipv4Header.parse(packet, 0, length)
        assertNotNull(ip)
        ip!!
        val tcpOffset = ip.headerLength
        val tcp = TcpHeader.parse(packet, tcpOffset, length - tcpOffset)
        assertNotNull(tcp)
        tcp!!

        assertEquals(54321, tcp.sourcePort)
        assertEquals(443, tcp.destinationPort)
        assertEquals(1000L, tcp.sequenceNumber)
        assertEquals(2000L, tcp.acknowledgmentNumber)
        assertTrue(tcp.isPsh)
        assertTrue(tcp.isAck)
        assertEquals(65535, tcp.window)

        val payloadOffset = tcpOffset + tcp.headerLength
        val actualPayload = packet.copyOfRange(payloadOffset, length)
        assertArrayEquals(payload, actualPayload)

        val tcpLength = length - tcpOffset
        val zeroedChecksum = packet.copyOf()
        zeroedChecksum[tcpOffset + 16] = 0
        zeroedChecksum[tcpOffset + 17] = 0
        val pseudo = Checksum.pseudoHeaderSum(src, dst, Ipv4Header.PROTO_TCP, tcpLength)
        val expectedChecksum = Checksum.finish(Checksum.sum(zeroedChecksum, tcpOffset, tcpLength, pseudo))
        assertEquals(expectedChecksum, tcp.checksum)
    }

    @Test
    fun `flagsSummary lists set flags only`() {
        val header = TcpHeader(1, 2, 0, 0, 5, TcpHeader.SYN or TcpHeader.ACK, 0, 0, 0)
        assertEquals("SYN,ACK", header.flagsSummary())
    }
}
