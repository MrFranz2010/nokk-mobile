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

    // Solo il 24/12 è un dato di riferimento valido (Slopes). Il GPX del 25/12
    // è stato cancellato dall'utente e non va usato come riferimento.
    @Test
    fun gpx24Dec() {
        val stats = SkiCalc.analyze(pointsFrom("gpx/slopes-2026-12-24-passo-rolle.gpx"))
        assertEquals(8, stats.descents)
        within(stats.descentM, 2687.0, 0.02)
        within(stats.distanceKm * 1000, 14300.0, 0.02)
        within(stats.maxSpeedKmh, 54.4, 0.05)
        within(stats.maxDescentM, 499.0, 0.05)
        assertTrue(Math.abs(stats.maxAltitudeM!! - 2349.0) <= 60.0)
        within(stats.longestDescentM, 2800.0, 0.05)
        within(stats.skiMs.toDouble(), 4200000.0, 0.05)
        within(stats.liftMs.toDouble(), 2340000.0, 0.05)
        within(stats.pauseMs.toDouble(), 1320000.0, 0.15)
    }

    // Un'uscita salvata con i vecchi numeri (gonfiati) deve essere ricalcolata
    // con l'algoritmo attuale quando si chiama reanalyze.
    @Test
    fun ricalcoloUscitaVecchia() {
        val points = pointsFrom("gpx/slopes-2026-12-24-passo-rolle.gpx")
        val stale = SkiOuting(
            id = "vecchia-24-12",
            startedAt = points.first().timeMs,
            endedAt = points.last().timeMs,
            distanceM = 32200.0,
            movingMs = 6_900_000L,
            totalMs = points.last().timeMs - points.first().timeMs,
            maxSpeedMps = 67.3 / 3.6,
            avgSpeedMps = 17.3 / 3.6,
            ascentM = 4071.0,
            descentM = 4073.0,
            descents = 20,
            points = points,
        )
        val recalced = SkiCalc.reanalyze(stale)
        assertTrue(recalced != null)
        val fresh = SkiCalc.analyze(points)
        assertEquals(fresh.descents, recalced!!.descents)
        assertEquals(fresh.descentM, recalced.descentM, 0.001)
        assertEquals(fresh.distanceM, recalced.distanceM, 0.001)
        assertEquals(fresh.maxSpeedMps, recalced.maxSpeedMps, 0.001)
        assertEquals(fresh.ascentM, recalced.ascentM, 0.001)
        assertEquals(8, recalced.descents)
    }
}
