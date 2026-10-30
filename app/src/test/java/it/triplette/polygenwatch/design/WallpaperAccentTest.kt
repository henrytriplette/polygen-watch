package it.triplette.polygenwatch.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperAccentTest {

    private fun lightness(argb: Int) = WallpaperAccent.toHsl(argb).third
    private fun hue(argb: Int) = WallpaperAccent.toHsl(argb).first

    @Test
    fun `hsl round-trips`() {
        listOf(0xFFFF2B32.toInt(), 0xFF1E88E5.toInt(), 0xFF2E7D32.toInt()).forEach { c ->
            val (h, s, l) = WallpaperAccent.toHsl(c)
            val back = WallpaperAccent.fromHsl(h, s, l)
            // Within rounding of one channel step.
            listOf(16, 8, 0).forEach { shift ->
                assertTrue(kotlin.math.abs((c shr shift and 0xFF) - (back shr shift and 0xFF)) <= 1)
            }
        }
    }

    @Test
    fun `grey wallpapers keep the red`() {
        assertNull(WallpaperAccent.derive(listOf(0xFF202020.toInt(), 0xFF808080.toInt(), 0xFFE0E0E0.toInt())))
        assertNull(WallpaperAccent.derive(emptyList()))
    }

    @Test
    fun `the most colourful colour wins and is tuned per ground`() {
        // Muddy grey-blue, then a vivid teal.
        val pair = WallpaperAccent.derive(listOf(0xFF5A6070.toInt(), 0xFF00A79D.toInt()))
        assertNotNull(pair)
        val (onLight, onDark) = pair!!
        assertEquals(hue(0xFF00A79D.toInt()), hue(onDark), 2f)
        assertTrue("dark enough for a white ground", lightness(onLight) <= 0.41f)
        assertTrue("light enough for a black ground", lightness(onDark) >= 0.61f)
    }
}
