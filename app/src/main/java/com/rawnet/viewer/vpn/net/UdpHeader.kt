package com.rawnet.viewer.vpn.net

data class UdpHeader(
    val sourcePort: Int,
    val destinationPort: Int,
    val length: Int,
    val checksum: Int
) {
    companion object {
        const val HEADER_LENGTH = 8

        fun parse(data: ByteArray, offset: Int, length: Int): UdpHeader? {
            if (length < HEADER_LENGTH) return null
            val sourcePort = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
            val destinationPort = ((data[offset + 2].toInt() and 0xFF) shl 8) or (data[offset + 3].toInt() and 0xFF)
            val udpLength = ((data[offset + 4].toInt() and 0xFF) shl 8) or (data[offset + 5].toInt() and 0xFF)
            val checksum = ((data[offset + 6].toInt() and 0xFF) shl 8) or (data[offset + 7].toInt() and 0xFF)
            return UdpHeader(sourcePort, destinationPort, udpLength, checksum)
        }

        /** Builds a full IPv4+UDP datagram (no options) into [out] at [offset]. Returns total length written. */
        fun buildDatagram(
            out: ByteArray,
            offset: Int,
            sourceAddress: ByteArray,
            destinationAddress: ByteArray,
            sourcePort: Int,
            destinationPort: Int,
            payload: ByteArray,
            payloadOffset: Int,
            payloadLength: Int,
            ttl: Int,
            identification: Int
        ): Int {
            val udpLength = HEADER_LENGTH + payloadLength
            val totalLength = Ipv4Header.MIN_HEADER_LENGTH + udpLength

            Ipv4Header.build(
                out, offset, totalLength, identification, ttl,
                Ipv4Header.PROTO_UDP, sourceAddress, destinationAddress
            )

            val udpOffset = offset + Ipv4Header.MIN_HEADER_LENGTH
            out[udpOffset] = (sourcePort shr 8).toByte()
            out[udpOffset + 1] = sourcePort.toByte()
            out[udpOffset + 2] = (destinationPort shr 8).toByte()
            out[udpOffset + 3] = destinationPort.toByte()
            out[udpOffset + 4] = (udpLength shr 8).toByte()
            out[udpOffset + 5] = udpLength.toByte()
            out[udpOffset + 6] = 0
            out[udpOffset + 7] = 0
            if (payloadLength > 0) {
                System.arraycopy(payload, payloadOffset, out, udpOffset + HEADER_LENGTH, payloadLength)
            }

            val pseudo = Checksum.pseudoHeaderSum(sourceAddress, destinationAddress, Ipv4Header.PROTO_UDP, udpLength)
            val checksum = Checksum.finish(Checksum.sum(out, udpOffset, udpLength, pseudo))
            // UDP checksum of exactly 0 means "no checksum"; RFC 768 says transmit 0xFFFF instead.
            val finalChecksum = if (checksum == 0) 0xFFFF else checksum
            out[udpOffset + 6] = (finalChecksum shr 8).toByte()
            out[udpOffset + 7] = finalChecksum.toByte()

            return totalLength
        }
    }
}
