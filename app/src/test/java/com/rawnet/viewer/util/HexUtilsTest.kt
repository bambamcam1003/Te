package com.rawnet.viewer.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HexUtilsTest {

    @Test
    fun `hexDump renders offset, hex bytes and printable ascii gutter`() {
        val data = "Hi!".toByteArray(Charsets.US_ASCII) + byteArrayOf(0x00, 0x1F)
        val dump = HexUtils.hexDump(data)
        assertTrue(dump.startsWith("0000  "))
        assertTrue(dump.contains("48 69 21 00 1F"))
        assertTrue(dump.endsWith("Hi!.."))
    }

    @Test
    fun `hexDump of empty input is empty`() {
        assertEquals("", HexUtils.hexDump(ByteArray(0)))
    }

    @Test
    fun `toHexString renders lowercase pairs`() {
        assertEquals("00ff7f", HexUtils.toHexString(byteArrayOf(0x00, 0xFF.toByte(), 0x7F)))
    }
}
