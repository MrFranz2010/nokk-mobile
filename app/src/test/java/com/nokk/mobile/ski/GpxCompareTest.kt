package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.time.OffsetDateTime
import javax.xml.parsers.DocumentBuilderFactory

class GpxCompareTest {
    private fun pointsFrom(resource: String): List<SkiPoint> {
        val stream = javaClass.classLoader!!.getResourceAsStream(resource)
            ?: error("missing $resource")
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(stream)
        val gpxNs = "http://www.topografix.com/GPX/1/1"
        val tpNs = "http://www.garmin.com/xmlschemas/TrackPointExtension/v2"
        val slNs = "http://getslopes.com/xmlschemas/v1"
        val out = ArrayList<SkiPoint>()
        val trkpts = doc.getElementsByTagNameNS(gpxNs, "trkpt")
        for (i in 0 until trkpts.length) {
            val e = trkpts.item(i) as Element
            val lat = e.getAttribute("lat").toDouble()
            val lon = e.getAttribute("lon").toDouble()
            val ele = e.getElementsByTagNameNS(gpxNs, "ele").item(0)?.textContent?.toDoubleOrNull()
            val time = e.getElementsByTagNameNS(gpxNs, "time").item(0)?.textContent
            val timeMs = if (time != null) OffsetDateTime.parse(time).toInstant().toEpochMilli() else 0L
            var speed: Float? = null
            val exts = e.getElementsByTagNameNS(gpxNs, "extensions")
            if (exts.length > 0) {
                val ext = exts.item(0) as Element
                val tp = ext.getElementsByTagNameNS(tpNs, "speed")
                if (tp.length > 0) speed = tp.item(0).textContent.toFloatOrNull()
            }
            var acc = 0f
            val accNodes = e.getElementsByTagNameNS(slNs, "accuracy_horizontal")
            if (accNodes.length > 0) acc = accNodes.item(0).textContent.toFloatOrNull() ?: 0f
            out.add(SkiPoint(lat = lat, lon = lon, altitudeM = ele, gpsAltitudeM = ele, timeMs = timeMs, accuracyM = acc, speedMps = speed))
        }
        return out
    }

    private fun within(actual: Double, expected: Double, pct: Double) {
        val tol = expected * pct
        assertTrue("expected ~$expected but was $actual (tol $tol)", Math.abs(actual - expected) <= tol)
    }

    @Test
    fun gpx24Dec() {
        val stats = SkiCalc.analyze(pointsFrom("gpx/slopes-2026-12-24-passo-rolle.gpx"))
        assertEquals(8, stats.descents)
        within(stats.descentM, 2687.0, 0.15)
        within(stats.distanceKm * 1000, 14300.0, 0.20)
        within(stats.maxSpeedKmh, 54.4, 0.10)
        within(stats.maxDescentM, 499.0, 0.10)
        assertTrue(Math.abs(stats.maxAltitudeM!! - 2349.0) <= 60.0)
        within(stats.longestDescentM, 2800.0, 0.15)
        within(stats.skiMs.toDouble(), 4200000.0, 0.30)
        within(stats.liftMs.toDouble(), 2340000.0, 0.30)
        within(stats.pauseMs.toDouble(), 1320000.0, 0.40)
    }

    @Test
    fun gpx25Dec() {
        val stats = SkiCalc.analyze(pointsFrom("gpx/slopes-2026-12-25-passo-rolle.gpx"))
        assertEquals(4, stats.descents)
        within(stats.descentM, 1454.0, 0.20)
        within(stats.distanceKm * 1000, 9000.0, 0.25)
        within(stats.maxSpeedKmh, 46.8, 0.10)
        within(stats.maxDescentM, 508.0, 0.10)
        assertTrue(Math.abs(stats.maxAltitudeM!! - 1977.0) <= 60.0)
        within(stats.longestDescentM, 2800.0, 0.15)
        within(stats.skiMs.toDouble(), 3540000.0, 0.30)
        within(stats.liftMs.toDouble(), 2160000.0, 0.30)
        within(stats.pauseMs.toDouble(), 780000.0, 0.90)
    }
}
