package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiMapCalcTest {
    private fun point(lat: Double, lon: Double, t: Long = 0L) = SkiPoint(lat, lon, timeMs = t)

    @Test
    fun boundsCoverAllPoints() {
        val box = SkiMapCalc.bounds(
            listOf(point(46.50, 11.80), point(46.60, 12.00), point(46.55, 11.90)),
        )!!
        assertEquals(46.50, box.minLat, 1e-9)
        assertEquals(46.60, box.maxLat, 1e-9)
        assertEquals(11.80, box.minLon, 1e-9)
        assertEquals(12.00, box.maxLon, 1e-9)
    }

    @Test
    fun boundsOfEmptyTrackIsNull() {
        assertNull(SkiMapCalc.bounds(emptyList()))
        val single = SkiMapCalc.bounds(listOf(point(46.5, 11.8)))!!
        assertEquals(single.minLat, single.maxLat, 0.0)
        assertEquals(single.minLon, single.maxLon, 0.0)
    }

    @Test
    fun shortTrackIsNotSampled() {
        val points = (0 until 10).map { point(46.5 + it * 0.001, 11.8, it * 1000L) }
        assertSame(points, SkiMapCalc.sampleForMap(points, 100))
        assertSame(points, SkiMapCalc.sampleForMap(points, 10))
    }

    @Test
    fun longTrackIsReducedAndKeepsEnds() {
        val points = (0 until 5000).map { point(46.5 + it * 0.0001, 11.8, it * 1000L) }
        val sampled = SkiMapCalc.sampleForMap(points, 120)
        assertTrue("punti disegnati: ${sampled.size}", sampled.size in 110..120)
        assertEquals(points.first(), sampled.first())
        assertEquals(points.last(), sampled.last())
        assertTrue(sampled.zipWithNext().all { (a, b) -> b.timeMs > a.timeMs })
        // La mappa resta dentro il riquadro della traccia completa.
        val full = SkiMapCalc.bounds(points)!!
        val box = SkiMapCalc.bounds(sampled)!!
        assertTrue(box.minLat >= full.minLat && box.maxLat <= full.maxLat)
        assertTrue(box.minLon >= full.minLon && box.maxLon <= full.maxLon)
    }
}
