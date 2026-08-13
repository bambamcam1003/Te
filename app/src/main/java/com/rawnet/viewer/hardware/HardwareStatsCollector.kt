package com.rawnet.viewer.hardware

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs

/** Ties the sysfs readers together with Android's Battery/ActivityManager/StatFs APIs. */
object HardwareStatsCollector {

    fun collect(context: Context): HardwareSnapshot {
        val coreCount = Runtime.getRuntime().availableProcessors()
        val cpuFrequencies = CpuFrequencyReader.readCoreFrequencies(coreCount)
        val cpuTemp = ThermalReader.readCpuTemperature()

        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPercent = if (level >= 0 && scale > 0) (level * 100) / scale else null
        val batteryTempTenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val batteryTemp = if (batteryTempTenths != Int.MIN_VALUE) batteryTempTenths / 10f else null
        val voltage = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)?.takeIf { it > 0 }
        val statusCode = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pluggedCode = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
        val technology = battery?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val totalMB = memInfo.totalMem / BYTES_PER_MB
        val availMB = memInfo.availMem / BYTES_PER_MB

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalBytes = statFs.totalBytes
        val freeBytes = statFs.availableBytes

        return HardwareSnapshot(
            timestamp = System.currentTimeMillis(),
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidRelease = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            cpuCoreFrequencies = cpuFrequencies,
            cpuTempCelsius = cpuTemp,
            batteryLevelPercent = batteryPercent,
            batteryTempCelsius = batteryTemp,
            batteryVoltageMilliVolts = voltage,
            batteryStatus = batteryStatusName(statusCode),
            batteryPluggedSource = pluggedSourceName(pluggedCode),
            batteryTechnology = technology,
            ramUsedMB = totalMB - availMB,
            ramTotalMB = totalMB,
            ramLowMemory = memInfo.lowMemory,
            storageUsedGB = (totalBytes - freeBytes) / BYTES_PER_GB,
            storageTotalGB = totalBytes / BYTES_PER_GB
        )
    }

    private fun batteryStatusName(code: Int): String = when (code) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
        BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
        BatteryManager.BATTERY_STATUS_FULL -> "Full"
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
        else -> "Unknown"
    }

    private fun pluggedSourceName(code: Int): String? = when (code) {
        -1 -> null
        0 -> "Not plugged"
        BatteryManager.BATTERY_PLUGGED_AC -> "AC"
        BatteryManager.BATTERY_PLUGGED_USB -> "USB"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
        else -> "Unknown"
    }

    private const val BYTES_PER_MB = 1024L * 1024L
    private const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0
}
