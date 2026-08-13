package com.rawnet.viewer.vpn.net

/**
 * Parsed TCP header. Sequence/ack numbers are unsigned 32-bit values stored
 * widened into Long so ordinary arithmetic (comparisons, +=) doesn't need
 * manual unsigned wraparound handling at every call site.
 */
data class TcpHeader(
    val sourcePort: Int,
    val destinationPort: Int,
    val sequenceNumber: Long,
    val acknowledgmentNumber: Long,
    val dataOffset: Int,
    val flags: Int,
    val window: Int,
    val checksum: Int,
    val urgentPointer: Int
) {
    val headerLength: Int get() = dataOffset * 4

    val isFin: Boolean get() = flags and FIN != 0
    val isSyn: Boolean get() = flags and SYN != 0
    val isRst: Boolean get() = flags and RST != 0
    val isPsh: Boolean get() = flags and PSH != 0
    val isAck: Boolean get() = flags and ACK != 0
    val isUrg: Boolean get() = flags and URG != 0

    fun flagsSummary(): String = buildString {
        if (isSyn) append("SYN,")
        if (isAck) append("ACK,")
        if (isFin) append("FIN,")
        if (isRst) append("RST,")
        if (isPsh) append("PSH,")
        if (isUrg) append("URG,")
        if (isNotEmpty()) setLength(length - 1)
    }

    companion object {
        const val FIN = 0x01
        const val SYN = 0x02
        const val RST = 0x04
        const val PSH = 0x08
        const val ACK = 0x10
        const val URG = 0x20
        const val MIN_HEADER_LENGTH = 20

        fun parse(data: ByteArray, offset: Int, length: Int): TcpHeader? {
            if (length < MIN_HEADER_LENGTH) return null
            val sourcePort = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
            val destinationPort = ((data[offset + 2].toInt() and 0xFF) shl 8) or (data[offset + 3].toInt() and 0xFF)
            val seq = readUInt32(data, offset + 4)
            val ack = readUInt32(data, offset + 8)
            val dataOffsetByte = data[offset + 12].toInt() and 0xFF
            val dataOffset = dataOffsetByte shr 4
            if (dataOffset < 5 || length < dataOffset * 4) return null
            val flags = data[offset + 13].toInt() and 0x3F
            val window = ((data[offset + 14].toInt() and 0xFF) shl 8) or (data[offset + 15].toInt() and 0xFF)
            val checksum = ((data[offset + 16].toInt() and 0xFF) shl 8) or (data[offset + 17].toInt() and 0xFF)
            val urgentPointer = ((data[offset + 18].toInt() and 0xFF) shl 8) or (data[offset + 19].toInt() and 0xFF)
            return TcpHeader(sourcePort, destinationPort, seq, ack, dataOffset, flags, window, checksum, urgentPointer)
        }

        private fun readUInt32(data: ByteArray, offset: Int): Long {
            return ((data[offset].toLong() and 0xFF) shl 24) or
                ((data[offset + 1].toLong() and 0xFF) shl 16) or
                ((data[offset + 2].toLong() and 0xFF) shl 8) or
                (data[offset + 3].toLong() and 0xFF)
        }

        /**
         * Builds a full IPv4+TCP segment (no TCP options, no payload options) into [out] at [offset].
         * Returns the total segment length written (IP header + TCP header + payload).
         */
        fun buildSegment(
            out: ByteArray,
            offset: Int,
            sourceAddress: ByteArray,
            destinationAddress: ByteArray,
            sourcePort: Int,
            destinationPort: Int,
            sequenceNumber: Long,
            acknowledgmentNumber: Long,
            flags: Int,
            window: Int,
            payload: ByteArray,
            payloadOffset: Int,
            payloadLength: Int,
            ttl: Int,
            identification: Int
        ): Int {
            val tcpLength = MIN_HEADER_LENGTH + payloadLength
            val totalLength = Ipv4Header.MIN_HEADER_LENGTH + tcpLength

            Ipv4Header.build(
                out, offset, totalLength, identification, ttl,
                Ipv4Header.PROTO_TCP, sourceAddress, destinationAddress
            )

            val tcpOffset = offset + Ipv4Header.MIN_HEADER_LENGTH
            out[tcpOffset] = (sourcePort shr 8).toByte()
            out[tcpOffset + 1] = sourcePort.toByte()
            out[tcpOffset + 2] = (destinationPort shr 8).toByte()
            out[tcpOffset + 3] = destinationPort.toByte()
            writeUInt32(out, tcpOffset + 4, sequenceNumber)
            writeUInt32(out, tcpOffset + 8, acknowledgmentNumber)
            out[tcpOffset + 12] = (5 shl 4).toByte()
            out[tcpOffset + 13] = (flags and 0x3F).toByte()
            out[tcpOffset + 14] = (window shr 8).toByte()
            out[tcpOffset + 15] = window.toByte()
            out[tcpOffset + 16] = 0
            out[tcpOffset + 17] = 0
            out[tcpOffset + 18] = 0
            out[tcpOffset + 19] = 0
            if (payloadLength > 0) {
                System.arraycopy(payload, payloadOffset, out, tcpOffset + MIN_HEADER_LENGTH, payloadLength)
            }

            val pseudo = Checksum.pseudoHeaderSum(sourceAddress, destinationAddress, Ipv4Header.PROTO_TCP, tcpLength)
            val checksum = Checksum.finish(Checksum.sum(out, tcpOffset, tcpLength, pseudo))
            out[tcpOffset + 16] = (checksum shr 8).toByte()
            out[tcpOffset + 17] = checksum.toByte()

            return totalLength
        }

        private fun writeUInt32(out: ByteArray, offset: Int, value: Long) {
            out[offset] = (value shr 24).toByte()
            out[offset + 1] = (value shr 16).toByte()
            out[offset + 2] = (value shr 8).toByte()
            out[offset + 3] = value.toByte()
        }
    }
}
