package com.rawnet.viewer.hardware

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ThermalReaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `prefers a zone whose type looks CPU-related over other zones`() {
        val root = tempFolder.newFolder("thermal")
        writeZone(root, "thermal_zone0", type = "battery", tempMilliC = "30000")
        writeZone(root, "thermal_zone1", type = "cpu-0-usr", tempMilliC = "45500")

        val result = ThermalReader.readCpuTemperature(root.absolutePath)
        assertEquals(45.5f, result)
    }

    @Test
    fun `falls back to first readable zone when nothing matches CPU hints`() {
        val root = tempFolder.newFolder("thermal-fallback")
        writeZone(root, "thermal_zone0", type = "unknown-sensor", tempMilliC = "38000")

        val result = ThermalReader.readCpuTemperature(root.absolutePath)
        assertEquals(38.0f, result)
    }

    @Test
    fun `missing thermal directory returns null instead of throwing`() {
        val result = ThermalReader.readCpuTemperature("${tempFolder.root.absolutePath}/does-not-exist")
        assertNull(result)
    }

    @Test
    fun `normalize treats small values as already-degrees, not millidegrees`() {
        assertEquals(36.0f, ThermalReader.normalize(36))
        assertEquals(45.5f, ThermalReader.normalize(45500))
    }

    private fun writeZone(root: File, name: String, type: String, tempMilliC: String) {
        val dir = File(root, name)
        dir.mkdirs()
        File(dir, "type").writeText(type)
        File(dir, "temp").writeText(tempMilliC)
    }
}
