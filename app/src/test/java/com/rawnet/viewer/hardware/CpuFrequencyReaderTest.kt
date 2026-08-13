package com.rawnet.viewer.hardware

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CpuFrequencyReaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `reads current and max frequency per core, converting kHz to MHz`() {
        val root = tempFolder.newFolder("cpu")
        writeCoreFiles(root, core = 0, curKHz = "1900800", maxKHz = "2841600")
        writeCoreFiles(root, core = 1, curKHz = "614400", maxKHz = "1785600")

        val result = CpuFrequencyReader.readCoreFrequencies(2, root.absolutePath)

        assertEquals(2, result.size)
        assertEquals(CoreFrequency(0, 1900, 2841), result[0])
        assertEquals(CoreFrequency(1, 614, 1785), result[1])
    }

    @Test
    fun `missing cpufreq directory yields nulls instead of throwing`() {
        val root = tempFolder.newFolder("cpu-missing")
        val result = CpuFrequencyReader.readCoreFrequencies(1, root.absolutePath)
        assertEquals(1, result.size)
        assertNull(result[0].currentMHz)
        assertNull(result[0].maxMHz)
    }

    private fun writeCoreFiles(root: File, core: Int, curKHz: String, maxKHz: String) {
        val dir = File(root, "cpu$core/cpufreq")
        dir.mkdirs()
        File(dir, "scaling_cur_freq").writeText(curKHz)
        File(dir, "cpuinfo_max_freq").writeText(maxKHz)
    }
}
