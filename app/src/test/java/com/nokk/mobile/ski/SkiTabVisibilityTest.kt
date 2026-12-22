package com.nokk.mobile.ski

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiTabVisibilityTest {
    @Test
    fun fuoriStagioneNascosto() {
        assertFalse(shouldShowSkiTab(false, false, 7))
    }

    @Test
    fun inStagioneVisibile() {
        assertTrue(shouldShowSkiTab(false, false, 1))
        assertTrue(shouldShowSkiTab(false, false, 12))
        assertTrue(shouldShowSkiTab(false, false, 4))
    }

    @Test
    fun sessioneAttivaMostra() {
        assertTrue(shouldShowSkiTab(false, true, 7))
    }

    @Test
    fun forzatoMostra() {
        assertTrue(shouldShowSkiTab(true, false, 7))
    }
}