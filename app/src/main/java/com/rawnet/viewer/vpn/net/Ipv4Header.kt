package com.rawnet.viewer.vpn.net

/**
 * Parsed view of an IPv4 header. [headerLength] accounts for options so
 * callers can locate the start of the transport-layer payload correctly.
 */
data class Ipv4Header(
    val version: Int,
    val ihl: Int,
    val totalLength: Int,
    val identification: Int,
    val flags: Int,
    val fragmentOffset: Int,
    val ttl: Int,
    val protocol: Int,
    val headerChecksum: Int,
    val sourceAddress: ByteArray,
    val destinationAddress: ByteArray
) {
    val headerLength: Int get() = ihl * 4

    companion object {
        const val PROTO_ICMP = 1
        const val PROTO_TCP = 6
        const val PROTO_UDP = 17
        const val MIN_HEADER_LENGTH = 20

        fun parse(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Ipv4Header? {
            if (length < MIN_HEADER_LENGTH) return null
            val versionAndIhl = data[offset].toInt() and 0xFF
            val version = versionAndIhl shr 4
            if (version != 4) return null
            val ihl = versionAndIhl and 0x0F
            if (ihl < 5 || length < ihl * 4) return null

            val totalLength = ((data[offset + 2].toInt() and 0xFF) shl 8) or (data[offset + 3].toInt() and 0xFF)
            val identification = ((data[offset + 4].toInt() and 0xFF) shl 8) or (data[offset + 5].toInt() and 0xFF)
            val flagsAndFrag = ((data[offset + 6].toInt() and 0xFF) shl 8) or (data[offset + 7].toInt() and 0xFF)
            val flags = flagsAndFrag shr 13
            val fragmentOffset = flagsAndFrag and 0x1FFF
            val ttl = data[offset + 8].toInt() and 0xFF
            val protocol = data[offset + 9].toInt() and 0xFF
            val headerChecksum = ((data[offset + 10].toInt() and 0xFF) shl 8) or (data[offset + 11].toInt() and 0xFF)
            val src = data.copyOfRange(offset + 12, offset + 16)
            val dst = data.copyOfRange(offset + 16, offset + 20)

            return Ipv4Header(
                version, ihl, totalLength, identification, flags, fragmentOffset,
                ttl, protocol, headerChecksum, src, dst
            )
        }

        /** Builds a bare (no options) 20-byte IPv4 header with a correct checksum. */
        fun build(
            out: ByteArray,
            offset: Int,
            totalLength: Int,
            identification: Int,
            ttl: Int,
            protocol: Int,
            sourceAddress: ByteArray,
            destinationAddress: ByteArray
        ) {
            out[offset] = 0x45 // version 4, IHL 5
            out[offset + 1] = 0
            out[offset + 2] = (totalLength shr 8).toByte()
            out[offset + 3] = totalLength.toByte()
            out[offset + 4] = (identification shr 8).toByte()
            out[offset + 5] = identification.toByte()
            out[offset + 6] = 0x40 // don't fragment
            out[offset + 7] = 0
            out[offset + 8] = ttl.toByte()
            out[offset + 9] = protocol.toByte()
            out[offset + 10] = 0
            out[offset + 11] = 0
            System.arraycopy(sourceAddress, 0, out, offset + 12, 4)
            System.arraycopy(destinationAddress, 0, out, offset + 16, 4)

            val checksum = Checksum.ipv4HeaderChecksum(out, offset, MIN_HEADER_LENGTH)
            out[offset + 10] = (checksum shr 8).toByte()
            out[offset + 11] = checksum.toByte()
        }
    }
}
