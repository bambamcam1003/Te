package com.rawnet.viewer.vpn.net

import org.junit.Assert.assertEquals
import org.junit.Test

class ChecksumTest {

    @Test
    fun `checksum field makes the whole buffer sum to all-ones`() {
        val data = byteArrayOf(
            0x45, 0x00, 0x00, 0x1c, 0x1c, 0x46, 0x40, 0x00,
            0x40, 0x11, 0x00, 0x00,
            172.toByte(), 16, 0, 1,
            172.toByte(), 16, 0, 2
        )
        val checksum = Checksum.finish(Checksum.sum(data, 0, data.size))
        data[10] = (checksum shr 8).toByte()
        data[11] = checksum.toByte()

        var sum = Checksum.sum(data, 0, data.size)
        while ((sum shr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum shr 16)
        }
        assertEquals(0xFFFFL, sum)
    }

    @Test
    fun `odd length buffer is padded with a trailing zero byte`() {
        val even = byteArrayOf(0x12, 0x34, 0x56, 0x00)
        val odd = byteArrayOf(0x12, 0x34, 0x56)
        assertEquals(Checksum.finish(Checksum.sum(even, 0, even.size)), Checksum.finish(Checksum.sum(odd, 0, odd.size)))
    }
}
