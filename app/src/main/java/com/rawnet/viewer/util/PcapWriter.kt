package com.rawnet.viewer.util

import java.io.OutputStream

/**
 * Writes captured packets in classic (32-bit timestamp) libpcap format with
 * LINKTYPE_RAW (101) — each record is a raw IPv4/IPv6 packet, no link-layer
 * header, matching what CaptureVpnService reads from/writes to the TUN fd.
 */
class PcapWriter(private val out: OutputStream) {

    fun writeGlobalHeader() {
        val header = ByteArray(24)
        writeU32LE(header, 0, 0xA1B2C3D4L)  // magic number
        writeU16LE(header, 4, 2)             // version major
        writeU16LE(header, 6, 4)             // version minor
        writeU32LE(header, 8, 0)             // thiszone
        writeU32LE(header, 12, 0)            // sigfigs
        writeU32LE(header, 16, 65535)        // snaplen
        writeU32LE(header, 20, LINKTYPE_RAW.toLong())
        out.write(header)
    }

    fun writePacket(timestampMillis: Long, data: ByteArray) {
        val record = ByteArray(16)
        val seconds = timestampMillis / 1000
        val micros = (timestampMillis % 1000) * 1000
        writeU32LE(record, 0, seconds)
        writeU32LE(record, 4, micros)
        writeU32LE(record, 8, data.size.toLong())
        writeU32LE(record, 12, data.size.toLong())
        out.write(record)
        out.write(data)
    }

    private fun writeU32LE(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = value.toByte()
        buf[offset + 1] = (value shr 8).toByte()
        buf[offset + 2] = (value shr 16).toByte()
        buf[offset + 3] = (value shr 24).toByte()
    }

    private fun writeU16LE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = value.toByte()
        buf[offset + 1] = (value shr 8).toByte()
    }

    companion object {
        const val LINKTYPE_RAW = 101
    }
}
