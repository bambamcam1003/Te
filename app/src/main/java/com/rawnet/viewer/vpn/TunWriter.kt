package com.rawnet.viewer.vpn

import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/** Serializes writes of synthesized reply packets back into the TUN device. */
class TunWriter(private val out: FileOutputStream) {

    private val idCounter = AtomicInteger(1)

    @Synchronized
    fun write(data: ByteArray, length: Int) {
        try {
            out.write(data, 0, length)
        } catch (_: IOException) {
            // Interface torn down concurrently; the capture loop will notice and stop.
        }
    }

    fun nextIdentification(): Int = idCounter.getAndIncrement() and 0xFFFF
}
