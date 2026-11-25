package it.triplette.polygenwatch.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HyperOsTest {

    @Test
    fun `reads the HyperOS major version`() {
        assertEquals(4, HyperOs.majorVersion("OS4.0.8.0.XOAEUXM"))
        assertEquals(2, HyperOs.majorVersion("OS2.0.104.0.VNCMIXM"))
        assertEquals(12, HyperOs.majorVersion("OS12.1.0.0.ABCDEFG"))
    }

    @Test
    fun `other builds have no HyperOS version`() {
        listOf("V14.0.5.0.TMBEUXM", "13278158", "", "OS", "OSX.1").forEach { assertNull(HyperOs.majorVersion(it)) }
    }
}
