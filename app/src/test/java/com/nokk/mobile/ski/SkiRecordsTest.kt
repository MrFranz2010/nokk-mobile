package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiRecordsTest {
    private fun point(timeMs: Long, altitudeM: Double?) = SkiPoint(
        lat = 46.0 + timeMs / 100_000_000.0,
        lon = 11.0,
        altitudeM = altitudeM,
        gpsAltitudeM = altitudeM,
        timeMs = timeMs,
        accuracyM = 5f,
        speedMps = 3f,
    )

    private fun trace(altitudes: List<Double>) = altitudes.mapIndexed { index, altitude ->
        point(index * 10_000L, altitude)
    }

    private fun outing(
        id: String,
        startedAt: Long,
        distanceM: Double = 0.0,
        ascentM: Double = 0.0,
        descentM: Double = 0.0,
        maxSpeedMps: Double = 0.0,
        points: List<SkiPoint> = emptyList(),
    ) = SkiOuting(
        id = id,
        startedAt = startedAt,
        endedAt = startedAt + 1_000_000L,
        distanceM = distanceM,
        movingMs = 500_000L,
        totalMs = 1_000_000L,
        maxSpeedMps = maxSpeedMps,
        avgSpeedMps = 5.0,
        ascentM = ascentM,
        descentM = descentM,
        descents = 1,
        points = points,
    )

    @Test
    fun discesaPiuLungaTraPiuDiscese() {
        // 200 -> 120 (80 m), risalita a 150, poi 150 -> 40 (110 m): vince 110.
        assertEquals(110.0, longestDescentM(trace(listOf(100.0, 200.0, 120.0, 150.0, 40.0, 100.0))), 0.001)
    }

    @Test
    fun discesaCheContinuaFinoAllaFine() {
        assertEquals(110.0, longestDescentM(trace(listOf(100.0, 200.0, 150.0, 120.0, 90.0))), 0.001)
    }

    @Test
    fun piccolaRisalitaNonSpezzaLaDiscesa() {
        // 155 è solo 5 m sopra 150 (< 8 m di recupero): la discesa continua fino a 100.
        assertEquals(100.0, longestDescentM(trace(listOf(200.0, 150.0, 155.0, 100.0))), 0.001)
    }

    @Test
    fun discesaTroppoCortaNonConta() {
        assertEquals(0.0, longestDescentM(trace(listOf(100.0, 110.0, 100.0))), 0.001)
        assertEquals(0.0, longestDescentM(trace(listOf(100.0, 105.0))), 0.001)
        assertEquals(0.0, longestDescentM(emptyList()), 0.001)
    }

    @Test
    fun senzaQuoteNonCiSonoDiscese() {
        val points = listOf(point(0L, null), point(10_000L, null), point(20_000L, null))
        assertEquals(0.0, longestDescentM(points), 0.001)
    }

    @Test
    fun recordDaPiuUscite() {
        val first = outing(
            id = "prima",
            startedAt = 1_000L,
            distanceM = 12_000.0,
            ascentM = 900.0,
            descentM = 1_500.0,
            maxSpeedMps = 20.0,
            points = trace(listOf(1800.0, 1500.0, 1550.0, 1400.0)), // discesa 300 + 150
        )
        val second = outing(
            id = "seconda",
            startedAt = 2_000L,
            distanceM = 15_500.0,
            ascentM = 700.0,
            descentM = 1_900.0,
            maxSpeedMps = 24.0,
            points = trace(listOf(2000.0, 1700.0, 1780.0, 1300.0)), // discesa 300 + 480
        )
        val third = outing(
            id = "terza",
            startedAt = 3_000L,
            distanceM = 9_000.0,
            ascentM = 1_200.0,
            descentM = 1_000.0,
            maxSpeedMps = 18.0,
            points = trace(listOf(1500.0, 1400.0, 1410.0, 1300.0)), // discesa 100 + 110
        )
        val records = computeSkiRecords(listOf(first, second, third))
        assertFalse(records.isEmpty)
        assertEquals(15_500.0, records.maxDistanceM?.value ?: 0.0, 0.001)
        assertEquals("seconda", records.maxDistanceM?.outingId)
        assertEquals(2_000L, records.maxDistanceM?.atMs)
        assertEquals(1_200.0, records.maxAscentM?.value ?: 0.0, 0.001)
        assertEquals("terza", records.maxAscentM?.outingId)
        assertEquals(3_000L, records.maxAscentM?.atMs)
        assertEquals(24.0, records.maxSpeedMps?.value ?: 0.0, 0.001)
        assertEquals("seconda", records.maxSpeedMps?.outingId)
        assertEquals(2_000L, records.maxSpeedMps?.atMs)
        assertEquals(480.0, records.longestDescentM?.value ?: 0.0, 0.001)
        assertEquals("seconda", records.longestDescentM?.outingId)
        assertEquals(2_000L, records.longestDescentM?.atMs)
    }

    @Test
    fun senzaUsciteNessunRecord() {
        val records = computeSkiRecords(emptyList())
        assertTrue(records.isEmpty)
        assertNull(records.maxDistanceM)
        assertNull(records.maxAscentM)
        assertNull(records.maxSpeedMps)
        assertNull(records.longestDescentM)
    }

    @Test
    fun uscitaSenzaQuoteNonHaRecordDiDiscesa() {
        val old = outing(
            id = "vecchia",
            startedAt = 5_000L,
            distanceM = 8_000.0,
            ascentM = 0.0,
            descentM = 0.0,
            maxSpeedMps = 0.0,
            points = listOf(point(0L, null), point(10_000L, null)),
        )
        val records = computeSkiRecords(listOf(old))
        assertEquals("vecchia", records.maxDistanceM?.outingId)
        assertNull(records.maxAscentM)
        assertNull(records.maxSpeedMps)
        assertNull(records.longestDescentM)
    }

    @Test
    fun valoriAZeroNonDiventanoRecord() {
        val empty = outing(id = "vuota", startedAt = 1_000L)
        assertTrue(computeSkiRecords(listOf(empty)).isEmpty)
    }

    @Test
    fun aPariValoreRestaIlPrimoRecord() {
        fun equal(id: String, startedAt: Long) = outing(
            id = id,
            startedAt = startedAt,
            distanceM = 10_000.0,
            maxSpeedMps = 15.0,
        )
        val records = computeSkiRecords(listOf(equal("a", 1_000L), equal("b", 2_000L)))
        assertEquals("a", records.maxDistanceM?.outingId)
        assertEquals("a", records.maxSpeedMps?.outingId)
    }
}
