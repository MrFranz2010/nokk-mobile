package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiAutoStopTest {
    private val metersPerDegreeLat = 111_194.9

    private fun point(
        timeMs: Long,
        speedMps: Float? = 0f,
        lat: Double = 46.0,
    ) = SkiPoint(
        lat = lat,
        lon = 11.0,
        altitudeM = 1500.0,
        gpsAltitudeM = 1500.0,
        timeMs = timeMs,
        accuracyM = 5f,
        speedMps = speedMps,
    )

    /** Punti ogni 10 s: prima in movimento (5 m/s), poi fermo (0 m/s). */
    private fun movingThenStationary(movingUntilMs: Long, stationaryUntilMs: Long): List<SkiPoint> {
        val points = ArrayList<SkiPoint>()
        var time = 0L
        while (time <= movingUntilMs) {
            points.add(point(time, speedMps = 5f))
            time += 10_000L
        }
        while (time <= stationaryUntilMs) {
            points.add(point(time, speedMps = 0f))
            time += 10_000L
        }
        return points
    }

    @Test
    fun conMaiLaFineAutomaticaERISpenta() {
        val points = movingThenStationary(10_000L, 3_600_000L)
        val state = SkiAutoStop.check(points, now = 3_600_000L, thresholdMinutes = 0)
        assertFalse(state.enabled)
        assertFalse(state.idle)
        assertFalse(state.shouldStop)
        assertNull(state.remainingMs)
        assertEquals(listOf(5, 10, 20, 0), SkiAutoStop.OPTIONS_MINUTES)
        assertEquals(10, SkiAutoStop.DEFAULT_MINUTES)
    }

    @Test
    fun inMovimentoLaSostaNonParte() {
        val points = movingThenStationary(60_000L, 60_000L)
        val state = SkiAutoStop.check(points, now = 61_000L, thresholdMinutes = 10)
        assertTrue(state.enabled)
        assertFalse(state.idle)
        assertFalse(state.shouldStop)
        assertNull(state.remainingMs)
        assertEquals(60_000L, SkiAutoStop.lastMovingAt(points))
    }

    @Test
    fun sostaSottoUnKmhAvviaIlContoAllaRovescia() {
        // Ultimo punto in movimento a 60 s, fermo fino a 100 s: 40 s di sosta.
        val points = movingThenStationary(60_000L, 100_000L)
        val state = SkiAutoStop.check(points, now = 101_000L, thresholdMinutes = 5)
        assertTrue(state.idle)
        assertFalse(state.shouldStop)
        assertEquals(260_000L, state.remainingMs)
    }

    @Test
    fun sostaDiDieciMinutiFermaLaRegistrazione() {
        // Fermo da 60 s a 660 s: 600 s = 10 minuti esatti.
        val points = movingThenStationary(60_000L, 660_000L)
        val state = SkiAutoStop.check(points, now = 661_000L, thresholdMinutes = 10)
        assertTrue(state.idle)
        assertTrue(state.shouldStop)
        assertEquals(0L, state.remainingMs)
    }

    @Test
    fun ripartireAzzeraLaSosta() {
        val stationary = movingThenStationary(60_000L, 660_000L)
        assertTrue(SkiAutoStop.check(stationary, now = 661_000L, thresholdMinutes = 10).shouldStop)
        val movingAgain = stationary + point(661_000L, speedMps = 4f)
        val state = SkiAutoStop.check(movingAgain, now = 662_000L, thresholdMinutes = 10)
        assertFalse(state.idle)
        assertFalse(state.shouldStop)
        assertNull(state.remainingMs)
    }

    @Test
    fun maiMossoDalViaContaDalPrimoPunto() {
        val points = (0..30).map { index -> point(index * 10_000L, speedMps = 0f) }
        val state = SkiAutoStop.check(points, now = 301_000L, thresholdMinutes = 5)
        assertTrue(state.idle)
        assertTrue(state.shouldStop)
        assertEquals(0L, state.remainingMs)
    }

    @Test
    fun senzaVelocitaGpsSiUsanoLeCoordinate() {
        // 10 m al secondo (36 km/h): in movimento.
        val moving = listOf(
            point(0L, speedMps = null, lat = 46.0),
            point(1_000L, speedMps = null, lat = 46.0 + 10.0 / metersPerDegreeLat),
            point(2_000L, speedMps = null, lat = 46.0 + 20.0 / metersPerDegreeLat),
        )
        val movingState = SkiAutoStop.check(moving, now = 2_500L, thresholdMinutes = 10)
        assertFalse(movingState.idle)
        assertEquals(2_000L, SkiAutoStop.lastMovingAt(moving))

        // Poi fermo: stessi punti ripetuti.
        val still = moving + point(3_000L, speedMps = null, lat = 46.0 + 20.0 / metersPerDegreeLat)
        val stillState = SkiAutoStop.check(still, now = 3_500L, thresholdMinutes = 10)
        assertTrue(stillState.idle)
        assertEquals(1_000L, stillState.remainingMs?.let { 600_000L - it })
    }

    @Test
    fun camminataMoltoLentaContaSosta() {
        // 0,2 m/s = 0,72 km/h: sotto 1 km/h, la sosta parte dal primo punto.
        val points = (0..10).map { index ->
            point(index * 1_000L, speedMps = null, lat = 46.0 + (0.2 * index) / metersPerDegreeLat)
        }
        val state = SkiAutoStop.check(points, now = 11_000L, thresholdMinutes = 5)
        assertTrue(state.idle)
        assertFalse(state.shouldStop)
        assertEquals(290_000L, state.remainingMs)
    }

    @Test
    fun segnaleGpsPersoNonFermaLaRegistrazione() {
        val points = movingThenStationary(60_000L, 200_000L)
        // Ultimo punto a 200 s; ora 130 s dopo: segnale perso, la sosta non è misurabile.
        val state = SkiAutoStop.check(points, now = 200_000L + 130_000L, thresholdMinutes = 1)
        assertFalse(state.idle)
        assertFalse(state.shouldStop)
        assertNull(state.remainingMs)
        // Con il segnale attivo (punto di 10 s fa) la stessa sosta fermerebbe.
        val live = SkiAutoStop.check(points, now = 210_000L, thresholdMinutes = 1)
        assertTrue(live.shouldStop)
    }

    @Test
    fun leSoglieOfferteFunzionano() {
        // Fermo dal primo punto fino a 12 minuti.
        val points = (0..72).map { index -> point(index * 10_000L, speedMps = 0f) }
        assertTrue(SkiAutoStop.check(points, now = 721_000L, thresholdMinutes = 5).shouldStop)
        assertTrue(SkiAutoStop.check(points, now = 721_000L, thresholdMinutes = 10).shouldStop)
        val twenty = SkiAutoStop.check(points, now = 721_000L, thresholdMinutes = 20)
        assertFalse(twenty.shouldStop)
        assertTrue(twenty.idle)
        assertEquals(8 * 60_000L, twenty.remainingMs)
        assertFalse(SkiAutoStop.check(points, now = 721_000L, thresholdMinutes = 0).shouldStop)
    }

    @Test
    fun fraseDiAttesaInItaliano() {
        val waiting = AutoStopState(enabled = true, idle = true, remainingMs = 240_000L, shouldStop = false)
        assertEquals(
            "In sosta sotto 1 km/h: fermo automatico tra 4min 00s (dopo 10 min).",
            SkiAutoStop.pendingLabel(waiting, 10),
        )
        val due = AutoStopState(enabled = true, idle = true, remainingMs = 0L, shouldStop = true)
        assertEquals("In sosta sotto 1 km/h: fermo automatico in corso…", SkiAutoStop.pendingLabel(due, 10))
        val moving = AutoStopState(enabled = true, idle = false, remainingMs = null, shouldStop = false)
        assertNull(SkiAutoStop.pendingLabel(moving, 10))
        val off = AutoStopState(enabled = false, idle = false, remainingMs = null, shouldStop = false)
        assertNull(SkiAutoStop.pendingLabel(off, 0))
    }
}
