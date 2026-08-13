package com.rawnet.viewer.vpn.net

import java.nio.charset.StandardCharsets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class UdpHeaderTest {

    @Test
    fun `build then parse round-trips fields, payload and checksum`() {
        val src = byteArrayOf(10, 0, 0, 2)
        val dst = byteArrayOf(8, 8, 8, 8)
        val payload = "hello dns".toByteArray(StandardCharsets.US_ASCII)

        val packet = ByteArray(Ipv4Header.MIN_HEADER_LENGTH + UdpHeader.HEADER_LENGTH + payload.size)
        val length = UdpHeader.buildDatagram(
            packet, 0,
            sourceAddress = src, destinationAddress = dst,
            sourcePort = 51000, destinationPort = 53,
            payload = payload, payloadOffset = 0, payloadLength = payload.size,
            ttl = 64, identification = 42
        )
        assertEquals(packet.size, length)

        val ip = Ipv4Header.parse(packet, 0, length)
        assertNotNull(ip)
        ip!!
        val udpOffset = ip.headerLength
        val udp = UdpHeader.parse(packet, udpOffset, length - udpOffset)
        assertNotNull(udp)
        udp!!

        assertEquals(51000, udp.sourcePort)
        assertEquals(53, udp.destinationPort)
        assertEquals(UdpHeader.HEADER_LENGTH + payload.size, udp.length)

        val actualPayload = packet.copyOfRange(udpOffset + UdpHeader.HEADER_LENGTH, length)
        assertArrayEquals(payload, actualPayload)

        val zeroedChecksum = packet.copyOf()
        zeroedChecksum[udpOffset + 6] = 0
        zeroedChecksum[udpOffset + 7] = 0
        val pseudo = Checksum.pseudoHeaderSum(src, dst, Ipv4Header.PROTO_UDP, udp.length)
        val expected = Checksum.finish(Checksum.sum(zeroedChecksum, udpOffset, udp.length, pseudo))
        val expectedNonZero = if (expected == 0) 0xFFFF else expected
        assertEquals(expectedNonZero, udp.checksum)
    }
}
