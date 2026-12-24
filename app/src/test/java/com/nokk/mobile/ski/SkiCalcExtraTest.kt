package com.nokk.mobile.ski

import org.junit.Assert.assertTrue
import org.junit.Test

class SkiCalcExtraTest {
    private val baseLat = 46.0000
    private val baseLon = 11.0000
    private val metersPerDegreeLat = 111_194.9

    private fun point(meters: Double, timeMs: Long, altitude: Double? = 1500.0, accuracy: Float = 5f) =
        SkiPoint(
            lat = baseLat + meters / metersPerDegreeLat,
            lon = baseLon,
            altitudeM = altitude,
            gpsAltitudeM = altitude,
            timeMs = timeMs,
            accuracyM = accuracy,
        )

    @Test
    fun interpolaBuchiGpsSenzaContareKmFinti() {
        val raw = mutableListOf<SkiPoint>()
        // 5 punti normali
        for (i in 0..4) raw += point(i * 10.0, i * 1000L, altitude = 1500.0)
        // punto "stuck" (stesso posto) per 3 secondi
        for (i in 5..7) raw += point(40.0, (4 + (i - 4)) * 1000L, altitude = 1500.0)
        // salto impossibile: 500 m in 1 s
        raw += point(540.0, 8_000L, altitude = 1480.0)
        // ritorno normale
        raw += point(550.0, 9_000L, altitude = 1470.0)

        val fixed = SkiCalc.interpolateGpsGaps(raw)
        // nessun punto rimosso
        assertTrue(fixed.size == raw.size)
        // la distanza totale non è il salto di 500 m in un secondo
        var maxSpeed = 0.0
        for (i in 1 until fixed.size) {
            val dt = (fixed[i].timeMs - fixed[i - 1].timeMs) / 1000.0
            if (dt <= 0) continue
            val d = SkiCalc.distanceMeters(fixed[i - 1].lat, fixed[i - 1].lon, fixed[i].lat, fixed[i].lon)
            val sp = d / dt
            if (sp > maxSpeed) maxSpeed = sp
        }
        assertTrue(maxSpeed < 150.0)
    }

    @Test
    fun smoothAltitudeRiduceRumore() {
        val raw = listOf(
            point(0.0, 0L, altitude = 100.0),
            point(10.0, 1_000L, altitude = 105.0),
            point(20.0, 2_000L, altitude = 99.0),
        )
        val smoothed = SkiCalc.smoothAltitude(raw, 3)
        assertTrue(smoothed.size == raw.size)
        // la quota del punto centrale è mediata
        assertTrue(kotlin.math.abs((smoothed[2].altitudeM ?: 0.0) - 101.333) < 0.5)
    }
}
