package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiNotificationTest {
    @Test
    fun titoloSessioneAvviata() {
        assertEquals("Sessione Sci avviata", skiSessionNotificationTitle())
    }

    @Test
    fun testoNotificaContieneDistanzaEVelocita() {
        val live = SkiLiveState(
            recording = true,
            elapsedMs = 120_000L,
            points = listOf(SkiPoint(45.0, 6.0, timeMs = 1L)),
            stats = SkiStats(distanceM = 1200.0, maxSpeedMps = 10.0),
        )
        val text = skiSessionNotificationText(live)
        assertTrue(text.contains("km"))
        assertTrue(text.contains("km/h"))
    }

    @Test
    fun riepilogoFineContieneDistanzaEDislivello() {
        val outing = SkiOuting(
            id = "x", startedAt = 0L, endedAt = 1000L,
            distanceM = 1200.0, movingMs = 1000L, totalMs = 1000L,
            maxSpeedMps = 10.0, avgSpeedMps = 5.0, ascentM = 100.0,
            descentM = 200.0, descents = 1, points = emptyList(),
        )
        val s = skiSessionSummaryText(outing)
        assertTrue(s.contains("km"))
        assertTrue(s.contains("dislivello"))
    }
}