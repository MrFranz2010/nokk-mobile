package com.nokk.mobile.data

import com.nokk.mobile.ski.SkiOuting
import com.nokk.mobile.ski.SkiPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiStoreTest {
    private val outing = SkiOuting(
        id = "abc-123",
        startedAt = 1_700_000_000_000L,
        endedAt = 1_700_003_000_000L,
        distanceM = 12345.6,
        movingMs = 1_800_000L,
        totalMs = 3_000_000L,
        maxSpeedMps = 20.0,
        avgSpeedMps = 6.85,
        ascentM = 250.0,
        descentM = 1150.0,
        descents = 4,
        barometerUsed = true,
        points = listOf(
            SkiPoint(46.1, 11.2, 2000.0, 2001.0, 1_700_000_000_000L, 4.5f, 0.0f),
            SkiPoint(46.101, 11.2, 1980.0, null, 1_700_000_010_000L, 6f, null),
        ),
    )

    @Test
    fun codificaEDecodificaConservanoIDati() {
        val json = encodeSkiOutings(listOf(outing))
        val decoded = decodeSkiOutings(json)
        assertEquals(1, decoded.size)
        val back = decoded.first()
        assertEquals(outing.id, back.id)
        assertEquals(outing.startedAt, back.startedAt)
        assertEquals(outing.distanceM, back.distanceM, 0.001)
        assertEquals(outing.descentM, back.descentM, 0.001)
        assertEquals(outing.descents, back.descents)
        assertTrue(back.barometerUsed)
        assertEquals(2, back.points.size)
        assertEquals(46.1, back.points[0].lat, 0.000001)
        assertEquals(2000.0, back.points[0].altitudeM!!, 0.001)
        assertEquals(null, back.points[1].gpsAltitudeM)
        assertEquals(1980.0, back.points[1].altitudeM!!, 0.001)
    }

    @Test
    fun datiRottiONonJsonNonBloccanoLApp() {
        assertTrue(decodeSkiOutings("").isEmpty())
        assertTrue(decodeSkiOutings("non è json").isEmpty())
    }
}
