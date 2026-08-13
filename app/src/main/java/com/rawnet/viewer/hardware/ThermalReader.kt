package com.rawnet.viewer.hardware

import java.io.File

/**
 * Reads SoC/CPU temperature from sysfs thermal zones. Zone numbering and the
 * set of exposed zones is entirely OEM-specific, so this scans all zones and
 * prefers one whose "type" file suggests it's the CPU/SoC sensor, falling
 * back to the first readable zone. Returns null if no zone is readable
 * (common on devices that restrict sysfs for non-root apps).
 */
object ThermalReader {

    fun readCpuTemperature(thermalRoot: String = DEFAULT_THERMAL_ROOT): Float? {
        val zones = try {
            File(thermalRoot).listFiles { f -> f.isDirectory && f.name.startsWith("thermal_zone") }
        } catch (_: Exception) {
            null
        }?.sortedBy { it.name } ?: return null

        for (zone in zones) {
            val type = readText(File(zone, "type"))?.lowercase() ?: continue
            if (CPU_TYPE_HINTS.any { type.contains(it) }) {
                readTemp(zone)?.let { return it }
            }
        }
        for (zone in zones) {
            readTemp(zone)?.let { return it }
        }
        return null
    }

    /** Sysfs values are usually millidegrees C, but some devices report whole degrees. */
    fun normalize(raw: Long): Float = if (raw > 1000 || raw < -1000) raw / 1000f else raw.toFloat()

    private fun readTemp(zone: File): Float? =
        readText(File(zone, "temp"))?.trim()?.toLongOrNull()?.let { normalize(it) }

    private fun readText(file: File): String? = try {
        if (file.canRead()) file.readText() else null
    } catch (_: Exception) {
        null
    }

    private val CPU_TYPE_HINTS = listOf("cpu", "soc", "tsens", "apss", "little", "big")
    private const val DEFAULT_THERMAL_ROOT = "/sys/class/thermal"
}
