package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.ZoneId
import javax.xml.parsers.DocumentBuilderFactory

class SkiGpxTest {
    private val start = Instant.parse("2026-12-21T09:30:00Z").toEpochMilli()
    private val utc = ZoneId.of("UTC")
    private val gpxNs = "http://www.topografix.com/GPX/1/1"
    private val nokkNs = "https://github.com/MrFranz2010/nokk-mobile/gpx"

    private fun outing(points: List<SkiPoint>) = SkiOuting(
        id = "u1",
        startedAt = start,
        endedAt = start + 3_600_000L,
        distanceM = 12_345.0,
        movingMs = 2_000_000L,
        totalMs = 3_600_000L,
        maxSpeedMps = 18.5,
        avgSpeedMps = 6.2,
        ascentM = 400.0,
        descentM = 850.0,
        descents = 3,
        barometerUsed = true,
        points = points,
    )

    private fun points() = listOf(
        SkiPoint(lat = 46.54, lon = 12.135, altitudeM = 1450.5, gpsAltitudeM = 1460.0, timeMs = start, speedMps = 3.5f),
        SkiPoint(lat = 46.5401, lon = 12.1352, altitudeM = 1442.25, gpsAltitudeM = 1450.0, timeMs = start + 10_500L, speedMps = 12.0f),
        SkiPoint(lat = 46.5402, lon = 12.1354, altitudeM = null, gpsAltitudeM = null, timeMs = start + 25_000L, speedMps = null),
    )

    private fun parse(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun intestazioneGpx11Valida() {
        val xml = SkiGpx.build(outing(points()), utc)
        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
        val doc = parse(xml)
        val root = doc.documentElement
        assertEquals("gpx", root.localName)
        assertEquals("http://www.topografix.com/GPX/1/1", root.namespaceURI)
        assertEquals("1.1", root.getAttribute("version"))
        assertEquals("NOKK Mobile", root.getAttribute("creator"))
        assertEquals("NOKK Sci 21/12/2026 09:30", doc.getElementsByTagNameNS(gpxNs, "name").item(0).textContent)
        assertEquals("2026-12-21T10:30:00Z", doc.getElementsByTagNameNS(gpxNs, "time").item(0).textContent)
    }

    @Test
    fun trackConPuntiTempoQuotaEVelocita() {
        val doc = parse(SkiGpx.build(outing(points()), utc))
        val trackPoints = doc.getElementsByTagNameNS(gpxNs, "trkpt")
        assertEquals(3, trackPoints.length)

        val first = trackPoints.item(0) as org.w3c.dom.Element
        assertEquals("46.5400000", first.getAttribute("lat"))
        assertEquals("12.1350000", first.getAttribute("lon"))
        val firstEle = first.getElementsByTagNameNS(gpxNs, "ele").item(0).textContent
        assertEquals("1450.5", firstEle)
        val firstTime = first.getElementsByTagNameNS(gpxNs, "time").item(0).textContent
        assertEquals("2026-12-21T09:30:00Z", firstTime)
        val firstSpeed = first.getElementsByTagNameNS(nokkNs, "speed").item(0).textContent
        assertEquals("3.50", firstSpeed)

        // Secondo punto: quota barometrica e velocità.
        val second = trackPoints.item(1) as org.w3c.dom.Element
        assertEquals("1442.3", second.getElementsByTagNameNS(gpxNs, "ele").item(0).textContent)
        assertEquals("2026-12-21T09:30:10Z", second.getElementsByTagNameNS(gpxNs, "time").item(0).textContent)
        assertEquals("12.00", second.getElementsByTagNameNS(nokkNs, "speed").item(0).textContent)

        // Terzo punto: senza quota e senza velocità.
        val third = trackPoints.item(2) as org.w3c.dom.Element
        assertEquals(0, third.getElementsByTagNameNS(gpxNs, "ele").length)
        assertEquals("2026-12-21T09:30:25Z", third.getElementsByTagNameNS(gpxNs, "time").item(0).textContent)
        assertEquals(0, third.getElementsByTagNameNS(nokkNs, "speed").length)
        assertEquals(2, doc.getElementsByTagNameNS(nokkNs, "speed").length)
    }

    @Test
    fun quotaDalGpsSeMancaQuellaBarometrica() {
        val points = listOf(
            SkiPoint(lat = 46.5, lon = 12.1, altitudeM = null, gpsAltitudeM = 1200.4, timeMs = start, speedMps = 0f),
            SkiPoint(lat = 46.5001, lon = 12.1, altitudeM = null, gpsAltitudeM = 1190.0, timeMs = start + 2_000L, speedMps = 0f),
        )
        val doc = parse(SkiGpx.build(outing(points), utc))
        val elems = doc.getElementsByTagNameNS(gpxNs, "ele")
        assertEquals(2, elems.length)
        assertEquals("1200.4", elems.item(0).textContent)
        assertEquals("1190.0", elems.item(1).textContent)
        // La velocità zero è un dato valido e resta nel file.
        assertEquals(2, doc.getElementsByTagNameNS(nokkNs, "speed").length)
        assertFalse(SkiGpx.build(outing(points), utc).contains("<extensions>\n        </extensions>"))
    }

    @Test
    fun uscitaSenzaPuntiRestaUnGpxValido() {
        val xml = SkiGpx.build(outing(emptyList()), utc)
        val doc = parse(xml)
        assertEquals(0, doc.getElementsByTagNameNS(gpxNs, "trkpt").length)
        assertEquals(1, doc.getElementsByTagNameNS(gpxNs, "trkseg").length)
    }

    @Test
    fun nomeDelFile() {
        assertEquals("nokk-sci-2026-12-21-0930.gpx", SkiGpx.fileName(outing(emptyList()), utc))
        assertEquals("NOKK Sci 21/12/2026 09:30", SkiGpx.trackName(outing(emptyList()), utc))
    }
}
