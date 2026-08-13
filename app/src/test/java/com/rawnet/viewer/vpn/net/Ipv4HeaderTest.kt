package com.rawnet.viewer.vpn.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Ipv4HeaderTest {

    @Test
    fun `build then parse round-trips fields and produces a valid checksum`() {
        val src = byteArrayOf(10, 0, 0, 2)
        val dst = byteArrayOf(93, 184.toByte(), 216.toByte(), 34)
        val out = ByteArray(20)
        Ipv4Header.build(out, 0, totalLength = 20, identification = 0x1234, ttl = 64, protocol = Ipv4Header.PROTO_TCP, sourceAddress = src, destinationAddress = dst)

        val parsed = Ipv4Header.parse(out, 0, out.size)
        assertNotNull(parsed)
        parsed!!
        assertEquals(4, parsed.version)
        assertEquals(5, parsed.ihl)
        assertEquals(20, parsed.totalLength)
        assertEquals(0x1234, parsed.identification)
        assertEquals(64, parsed.ttl)
        assertEquals(Ipv4Header.PROTO_TCP, parsed.protocol)
        assertEquals(IpUtils.toDottedString(src), IpUtils.toDottedString(parsed.sourceAddress))
        assertEquals(IpUtils.toDottedString(dst), IpUtils.toDottedString(parsed.destinationAddress))

        val recomputed = Checksum.ipv4HeaderChecksum(out.copyOf().also { it[10] = 0; it[11] = 0 }, 0, 20)
        assertEquals(recomputed, parsed.headerChecksum)
    }

    @Test
    fun `parse rejects non-IPv4 or truncated buffers`() {
        assertNull(Ipv4Header.parse(ByteArray(19), 0, 19))
        val ipv6ish = ByteArray(20).also { it[0] = 0x60 }
        assertNull(Ipv4Header.parse(ipv6ish, 0, 20))
    }
}
