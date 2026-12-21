package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Test

class SkiCompareTest {
    private fun point(altitudeM: Double?) = SkiPoint(
        lat = 46.0,
        lon = 11.0,
        altitudeM = altitudeM,
        gpsAltitudeM = altitudeM,
        timeMs = 1_000L,
        accuracyM = 5f,
    )

    private fun outing(
        id: String,
        distanceM: Double,
        descentM: Double,
        movingMs: Long,
        avgSpeedMps: Double,
        maxSpeedMps: Double,
        points: List<SkiPoint> = listOf(point(1500.0), point(1400.0)),
        ascentM: Double = 300.0,
    ) = SkiOuting(
        id = id,
        startedAt = 1_000L,
        endedAt = 2_000L,
        distanceM = distanceM,
        movingMs = movingMs,
        totalMs = movingMs,
        maxSpeedMps = maxSpeedMps,
        avgSpeedMps = avgSpeedMps,
        ascentM = ascentM,
        descentM = descentM,
        descents = 1,
        points = points,
    )

    private fun map(rows: List<SkiCompareRow>) = rows.associateBy { it.label }

    @Test
    fun confrontoConValoriEDifferenzePercentuali() {
        val left = outing(
            id = "a",
            distanceM = 12_000.0,
            descentM = 800.0,
            movingMs = 3_600_000L,
            avgSpeedMps = 2.0,
            maxSpeedMps = 10.0,
        )
        val right = outing(
            id = "b",
            distanceM = 10_000.0,
            descentM = 1_000.0,
            movingMs = 4_500_000L,
            avgSpeedMps = 2.5,
            maxSpeedMps = 8.0,
        )
        val rows = compareOutings(left, right)
        assertEquals(
            listOf("Distanza", "Dislivello in discesa", "Durata", "Velocità media", "Velocità massima"),
            rows.map { it.label },
        )
        val byLabel = map(rows)
        val distance = byLabel.getValue("Distanza")
        assertEquals("12,0 km", distance.left)
        assertEquals("10,0 km", distance.right)
        assertEquals("+20%", distance.difference)

        val elevation = byLabel.getValue("Dislivello in discesa")
        assertEquals("800 m", elevation.left)
        assertEquals("1000 m", elevation.right)
        assertEquals("-20%", elevation.difference)

        val duration = byLabel.getValue("Durata")
        assertEquals("1h 00min", duration.left)
        assertEquals("1h 15min", duration.right)
        assertEquals("-20%", duration.difference)

        val average = byLabel.getValue("Velocità media")
        assertEquals("7,2 km/h", average.left)
        assertEquals("9,0 km/h", average.right)
        assertEquals("-20%", average.difference)

        val max = byLabel.getValue("Velocità massima")
        assertEquals("36,0 km/h", max.left)
        assertEquals("28,8 km/h", max.right)
        assertEquals("+25%", max.difference)
    }

    @Test
    fun datiMancantiScrivonoNonDisponibile() {
        val full = outing("piena", 12_000.0, 800.0, 3_600_000L, 2.0, 10.0)
        val empty = outing("vuota", 0.0, 0.0, 0L, 0.0, 0.0, points = emptyList(), ascentM = 0.0)
        for (row in compareOutings(full, empty)) {
            assertEquals(row.label, "non disponibile", row.right)
            assertEquals(row.label, "non disponibile", row.difference)
        }
        // Anche il lato sinistro può mancare.
        val missingLeft = compareOutings(empty, full)
        for (row in missingLeft) {
            assertEquals(row.label, "non disponibile", row.left)
            assertEquals(row.label, "non disponibile", row.difference)
        }
    }

    @Test
    fun dislivelloAssenteSenzaQuoteNonDisponibile() {
        val noAltitude = outing(
            id = "senza quota",
            distanceM = 10_000.0,
            descentM = 0.0,
            movingMs = 3_600_000L,
            avgSpeedMps = 2.0,
            maxSpeedMps = 8.0,
            points = listOf(point(null), point(null)),
            ascentM = 0.0,
        )
        val withAltitude = outing("con quota", 10_000.0, 500.0, 3_600_000L, 2.0, 8.0)
        val elevation = map(compareOutings(noAltitude, withAltitude)).getValue("Dislivello in discesa")
        assertEquals("non disponibile", elevation.left)
        assertEquals("500 m", elevation.right)
        assertEquals("non disponibile", elevation.difference)
    }

    @Test
    fun dislivelloZeroConQuoteERealeMaLaPercentualeNonSiCalcola() {
        val flat = outing(
            id = "piano",
            distanceM = 10_000.0,
            descentM = 0.0,
            movingMs = 3_600_000L,
            avgSpeedMps = 2.0,
            maxSpeedMps = 8.0,
            points = listOf(point(1500.0), point(1520.0)),
        )
        val down = outing("discesa", 10_000.0, 500.0, 3_600_000L, 2.0, 8.0)
        val elevation = map(compareOutings(flat, down)).getValue("Dislivello in discesa")
        assertEquals("0 m", elevation.left)
        assertEquals("500 m", elevation.right)
        assertEquals("-100%", elevation.difference)
        val reverse = map(compareOutings(down, flat)).getValue("Dislivello in discesa")
        assertEquals("500 m", reverse.left)
        assertEquals("0 m", reverse.right)
        assertEquals("non disponibile", reverse.difference)
    }

    @Test
    fun percentualeArrotondata() {
        assertEquals("+12%", percentDifference(112.0, 100.0))
        assertEquals("-8%", percentDifference(92.0, 100.0))
        assertEquals("0%", percentDifference(100.0, 100.0))
        assertEquals("0%", percentDifference(100.3, 100.0))
        assertEquals("-67%", percentDifference(1.0, 3.0))
        assertEquals("+200%", percentDifference(3.0, 1.0))
    }

    @Test
    fun percentualeNonDisponibile() {
        assertEquals("non disponibile", percentDifference(null, 100.0))
        assertEquals("non disponibile", percentDifference(100.0, null))
        assertEquals("non disponibile", percentDifference(100.0, 0.0))
        assertEquals("non disponibile", percentDifference(null, null))
    }
}
