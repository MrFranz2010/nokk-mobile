package com.nokk.mobile.ski

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SkiWeatherParserTest {
    @Test
    fun parsesCurrentAndSnowfall() {
        val json = """
            {"current":{"temperature_2m":-3.2,"wind_speed_10m":12.5,"weather_code":71},
             "daily":{"snowfall_sum":[4.5]}}
        """.trimIndent()
        val weather = SkiWeatherParser.parse(json)
        assertNotNull(weather)
        assertEquals(-3.2, weather!!.temperatureC!!, 1e-9)
        assertEquals(12.5, weather.windKmh!!, 1e-9)
        assertEquals(71, weather.weatherCode)
        assertEquals(4.5, weather.snowfallCm!!, 1e-9)
    }

    @Test
    fun returnsNullOnInvalidJson() {
        assertNull(SkiWeatherParser.parse("not json"))
        assertNull(SkiWeatherParser.parse("{}"))
    }

    @Test
    fun labelForCode() {
        assertEquals("Neve", SkiWeatherParser.weatherCodeLabel(71))
        assertEquals("Sereno", SkiWeatherParser.weatherCodeLabel(0))
    }
}
