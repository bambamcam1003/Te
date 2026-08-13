package com.rawnet.viewer.util

/** Formats raw bytes as a classic hex-dump: offset, hex bytes, ASCII gutter. */
object HexUtils {
    private const val BYTES_PER_LINE = 16

    fun hexDump(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val sb = StringBuilder()
        var offset = 0
        while (offset < data.size) {
            val lineLength = minOf(BYTES_PER_LINE, data.size - offset)
            sb.append(String.format("%04X  ", offset))
            for (i in 0 until BYTES_PER_LINE) {
                if (i < lineLength) {
                    sb.append(String.format("%02X ", data[offset + i]))
                } else {
                    sb.append("   ")
                }
                if (i == 7) sb.append(' ')
            }
            sb.append(" ")
            for (i in 0 until lineLength) {
                val b = data[offset + i].toInt() and 0xFF
                sb.append(if (b in 0x20..0x7E) b.toChar() else '.')
            }
            sb.append('\n')
            offset += BYTES_PER_LINE
        }
        return sb.toString().trimEnd('\n')
    }

    fun toHexString(data: ByteArray): String {
        val sb = StringBuilder(data.size * 2)
        for (b in data) sb.append(String.format("%02x", b))
        return sb.toString()
    }
}
