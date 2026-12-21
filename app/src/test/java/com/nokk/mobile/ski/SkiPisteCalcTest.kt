package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiPisteCalcTest {
    @Test
    fun lengthIsZeroForShortGeometry() {
        assertEquals(0.0, SkiPisteCalc.lengthMeters(emptyList()), 1e-9)
        assertEquals(0.0, SkiPisteCalc.lengthMeters(listOf(SkiGeoPoint(46.0, 11.0))), 1e-9)
    }

    @Test
    fun lengthSumsSegments() {
        val geometry = listOf(
            SkiGeoPoint(46.0, 11.0),
            SkiGeoPoint(46.001, 11.0),
        )
        val length = SkiPisteCalc.lengthMeters(geometry)
        assertTrue("lunghezza: $length", length in 100.0..120.0)
    }

    @Test
    fun nearestPisteWithinThreshold() {
        val piste = SkiPiste(
            id = 1,
            name = "Rossa",
            difficulty = "intermediate",
            geometry = listOf(SkiGeoPoint(46.0, 11.0), SkiGeoPoint(46.001, 11.0)),
        )
        val found = SkiPisteCalc.nearestPiste(46.0, 11.0, listOf(piste), 30.0)
        assertEquals(piste, found)
    }

    @Test
    fun nearestPisteReturnsNullWhenFar() {
        val piste = SkiPiste(
            id = 1,
            name = "Rossa",
            difficulty = "intermediate",
            geometry = listOf(SkiGeoPoint(46.0, 11.0), SkiGeoPoint(46.001, 11.0)),
        )
        val found = SkiPisteCalc.nearestPiste(47.0, 12.0, listOf(piste), 30.0)
        assertNull(found)
    }

    @Test
    fun nearestDistanceToSegment() {
        val geometry = listOf(SkiGeoPoint(46.0, 11.0), SkiGeoPoint(46.001, 11.0))
        val d = SkiPisteCalc.nearestDistanceMeters(46.0, 11.0001, geometry)
        assertTrue("distanza: $d", d < 20.0)
    }
}
