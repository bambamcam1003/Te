package com.rawnet.viewer.util

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class PcapWriterTest {

    @Test
    fun `global header and packet records use little-endian classic pcap layout`() {
        val out = ByteArrayOutputStream()
        val writer = PcapWriter(out)
        writer.writeGlobalHeader()
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        writer.writePacket(1_700_000_000_500L, payload)

        val bytes = out.toByteArray()
        assertEquals(24 + 16 + payload.size, bytes.size)

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0xA1B2C3D4.toInt(), buf.int)
        assertEquals(2, buf.short.toInt())
        assertEquals(4, buf.short.toInt())
        buf.int // thiszone
        buf.int // sigfigs
        assertEquals(65535, buf.int)
        assertEquals(PcapWriter.LINKTYPE_RAW, buf.int)

        assertEquals(1_700_000_000L, buf.int.toLong() and 0xFFFFFFFFL)
        assertEquals(500_000L, buf.int.toLong() and 0xFFFFFFFFL)
        assertEquals(payload.size, buf.int)
        assertEquals(payload.size, buf.int)

        val recordedPayload = ByteArray(payload.size)
        buf.get(recordedPayload)
        assertEquals(payload.toList(), recordedPayload.toList())
    }
}
