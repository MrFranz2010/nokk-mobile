package com.nokk.mobile.widget

import com.nokk.mobile.ski.SkiLiveState
import com.nokk.mobile.ski.SkiStats
import org.junit.Assert.assertEquals
import org.junit.Test

class SkiWidgetStateTest {
    @Test
    fun fuoriPistaWhenNotRecording() {
        val ui = skiWidgetUi(SkiLiveState())
        assertEquals("Fuori pista", ui.status)
        assertEquals("Avvia uscita Sci", ui.buttonLabel)
        assertEquals(false, ui.recording)
    }

    @Test
    fun inCorsoWhenRecordingWithDistance() {
        val state = SkiLiveState(
            recording = true,
            stats = SkiStats(distanceM = 1234.0, currentSpeedMps = 5.0),
        )
        val ui = skiWidgetUi(state)
        assertEquals("In corso", ui.status)
        assertEquals("Ferma uscita", ui.buttonLabel)
        assertEquals(true, ui.recording)
        assertEquals("1.2 km · 18 km/h", ui.detail)
    }

    @Test
    fun waitingForGpsShowsActive() {
        val ui = skiWidgetUi(SkiLiveState(waitingForGps = true))
        assertEquals("In corso", ui.status)
        assertEquals("attesa GPS", ui.detail)
    }
}