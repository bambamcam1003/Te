package com.rawnet.viewer.hardware

data class CoreFrequency(
    val core: Int,
    val currentMHz: Int?,
    val maxMHz: Int?
)

data class HardwareSnapshot(
    val timestamp: Long,
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val cpuCoreFrequencies: List<CoreFrequency>,
    val cpuTempCelsius: Float?,
    val batteryLevelPercent: Int?,
    val batteryTempCelsius: Float?,
    val batteryVoltageMilliVolts: Int?,
    val batteryStatus: String?,
    val batteryPluggedSource: String?,
    val batteryTechnology: String?,
    val ramUsedMB: Long,
    val ramTotalMB: Long,
    val ramLowMemory: Boolean,
    val storageUsedGB: Double,
    val storageTotalGB: Double
)
