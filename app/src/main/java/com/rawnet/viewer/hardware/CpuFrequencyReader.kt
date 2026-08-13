package com.rawnet.viewer.hardware

import java.io.File

/**
 * Reads per-core CPU frequency from sysfs. Many OEMs restrict these files for
 * non-root apps (SELinux policy varies by device/Android version), so every
 * read is best-effort and returns null rather than throwing when unreadable.
 */
object CpuFrequencyReader {

    fun readCoreFrequencies(coreCount: Int, sysfsRoot: String = DEFAULT_SYSFS_ROOT): List<CoreFrequency> =
        (0 until coreCount).map { core ->
            val base = "$sysfsRoot/cpu$core/cpufreq"
            CoreFrequency(
                core = core,
                currentMHz = readIntFile("$base/scaling_cur_freq")?.let { it / 1000 },
                maxMHz = readIntFile("$base/cpuinfo_max_freq")?.let { it / 1000 }
            )
        }

    private fun readIntFile(path: String): Int? = try {
        File(path).takeIf { it.canRead() }?.readText()?.trim()?.toIntOrNull()
    } catch (_: Exception) {
        null
    }

    private const val DEFAULT_SYSFS_ROOT = "/sys/devices/system/cpu"
}
