package com.nokk.mobile.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateScheduleTest {
    private val sixHours = 6L * 60 * 60 * 1000
    private val now = 1_800_000_000_000L

    @Test
    fun primoAvvioControllaSempre() {
        assertTrue(shouldCheckUpdates(lastCheckMillis = 0L, nowMillis = now, minIntervalMillis = sixHours))
    }

    @Test
    fun controlloRecenteNonRipete() {
        assertFalse(shouldCheckUpdates(now - 60 * 60 * 1000, now, sixHours))
    }

    @Test
    fun intervalloTrascorsoControlla() {
        assertTrue(shouldCheckUpdates(now - sixHours, now, sixHours))
        assertTrue(shouldCheckUpdates(now - sixHours - 1, now, sixHours))
    }

    @Test
    fun orologioIndietroControllaSubito() {
        assertTrue(shouldCheckUpdates(now + 60 * 60 * 1000, now, sixHours))
    }

    @Test
    fun intervalloZeroControllaSempre() {
        assertTrue(shouldCheckUpdates(now - 1000, now, minIntervalMillis = 0L))
    }
}
