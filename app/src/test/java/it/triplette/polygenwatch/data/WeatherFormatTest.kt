package it.triplette.polygenwatch.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherFormatTest {
    @Test
    fun `wmo codes map to skies`() {
        assertEquals(Sky.CLEAR, WeatherFormat.sky(0, isDay = true))
        assertEquals(Sky.CLEAR_NIGHT, WeatherFormat.sky(0, isDay = false))
        assertEquals(Sky.PARTLY, WeatherFormat.sky(2, isDay = true))
        assertEquals(Sky.PARTLY_NIGHT, WeatherFormat.sky(2, isDay = false))
        assertEquals(Sky.CLOUDY, WeatherFormat.sky(3, isDay = true))
        assertEquals(Sky.FOG, WeatherFormat.sky(45, isDay = true))
        assertEquals(Sky.RAIN, WeatherFormat.sky(61, isDay = true))
        assertEquals(Sky.RAIN, WeatherFormat.sky(81, isDay = true))
        assertEquals(Sky.SNOW, WeatherFormat.sky(73, isDay = true))
        assertEquals(Sky.STORM, WeatherFormat.sky(95, isDay = true))
        assertEquals(Sky.CLOUDY, WeatherFormat.sky(1234, isDay = true))
    }

    @Test
    fun `temperatures round in either unit`() {
        assertEquals("16°", WeatherFormat.temperature(15.6, fahrenheit = false))
        assertEquals("61°", WeatherFormat.temperature(16.0, fahrenheit = true))
        assertEquals("-3°", WeatherFormat.temperature(-2.6, fahrenheit = false))
    }
}
