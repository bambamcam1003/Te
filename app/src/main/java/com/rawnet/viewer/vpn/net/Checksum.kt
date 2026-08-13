package com.rawnet.viewer.vpn.net

/**
 * RFC 1071 Internet checksum helpers. Split into sum()/finish() so a TCP/UDP
 * checksum can be accumulated over a pseudo-header and the segment without
 * having to concatenate byte arrays first.
 */
object Checksum {

    fun sum(data: ByteArray, offset: Int, length: Int, seed: Long = 0L): Long {
        var sum = seed
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        return sum
    }

    fun finish(sum: Long): Int {
        var s = sum
        while ((s shr 16) != 0L) {
            s = (s and 0xFFFF) + (s shr 16)
        }
        return (s.inv() and 0xFFFF).toInt()
    }

    fun ipv4HeaderChecksum(data: ByteArray, ipOffset: Int, headerLength: Int): Int =
        finish(sum(data, ipOffset, headerLength))

    /** src(4) + dst(4) + zero(1) + protocol(1) + length(2), summed as 16-bit words. */
    fun pseudoHeaderSum(sourceAddress: ByteArray, destinationAddress: ByteArray, protocol: Int, length: Int): Long {
        var s = 0L
        s += sum(sourceAddress, 0, 4)
        s += sum(destinationAddress, 0, 4)
        s += (protocol.toLong() and 0xFF)
        s += (length.toLong() and 0xFFFF)
        return s
    }
}
