package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos

class SkiCalcTest {
    private val baseLat = 46.0000
    private val baseLon = 11.0000
    private val metersPerDegreeLat = 111_194.9

    /** Punto a nord di [baseLat] di [meters] metri. */
    private fun point(
        meters: Double,
        timeMs: Long,
        altitude: Double? = 1500.0,
        accuracy: Float = 5f,
    ) = SkiPoint(
        lat = baseLat + meters / metersPerDegreeLat,
        lon = baseLon,
        altitudeM = altitude,
        gpsAltitudeM = altitude,
        timeMs = timeMs,
        accuracyM = accuracy,
    )

    @Test
    fun distanzaTraDueCoordinateEQuellaDellEmisenoverso() {
        val meters = SkiCalc.distanceMeters(46.0, 11.0, 46.001, 11.0)
        assertEquals(111.19, meters, 0.5)
        assertEquals(0.0, SkiCalc.distanceMeters(46.0, 11.0, 46.0, 11.0), 0.001)
        val east = SkiCalc.distanceMeters(46.0, 11.0, 46.0, 11.001)
        assertEquals(111.19 * cos(Math.toRadians(46.0)), east, 0.8)
    }

    @Test
    fun ilFiltroScartaPuntiImprecisiTroppoViciniESalti() {
        val first = point(0.0, 1_000L, accuracy = 5f)
        assertTrue(SkiCalc.accept(null, first))
        // Precisione peggiore di 100 m: scartato.
        assertFalse(SkiCalc.accept(first, point(10.0, 2_000L, accuracy = 120f)))
        // Meno di 2,5 m: rumore da fermo.
        assertFalse(SkiCalc.accept(first, point(1.0, 2_000L, accuracy = 5f)))
        // 200 m in un secondo: salto del GPS.
        assertFalse(SkiCalc.accept(first, point(200.0, 2_000L, accuracy = 5f)))
        // Punto buono a 10 m in un secondo.
        assertTrue(SkiCalc.accept(first, point(10.0, 2_000L, accuracy = 5f)))
    }

    @Test
    fun ilFiltroScartaUnSaltoImpossibileNonConfermato() {
        val raw = listOf(
            point(0.0, 0L),
            point(200.0, 1_000L), // salto impossibile
            point(10.0, 2_000L), // torna vicino: il salto non è confermato
        )
        val filtered = SkiCalc.filter(raw)
        assertEquals(2, filtered.size)
        // La distanza resta quella del punto valido, senza il salto.
        val stats = SkiCalc.analyze(raw)
        assertEquals(10.0, stats.distanceM, 0.6)
    }

    @Test
    fun isJumpRiconosceSaliteDisceseE30mInMenoDiUnSecondo() {
        val first = point(0.0, 1_000L, altitude = 1500.0)
        // 17 m/s in salita: salto.
        assertTrue(SkiCalc.isJump(first, point(17.0, 2_000L, altitude = 1510.0)))
        // 34 m/s in discesa: salto.
        assertTrue(SkiCalc.isJump(first, point(34.0, 2_000L, altitude = 1490.0)))
        // 31 m in mezzo secondo: salto.
        assertTrue(SkiCalc.isJump(first, point(31.0, 1_500L, altitude = 1500.0)))
        // 10 m/s: ok.
        assertFalse(SkiCalc.isJump(first, point(10.0, 2_000L, altitude = 1500.0)))
    }

    @Test
    fun smoothApplicaMediaMobileBreve() {
        val raw = listOf(
            point(0.0, 0L),
            point(10.0, 1_000L),
            point(20.0, 2_000L),
        )
        val smoothed = SkiCalc.smooth(raw, 2)
        assertEquals(3, smoothed.size)
        assertEquals(5.0, (smoothed[1].lat - 46.0) * 111194.9, 0.6)
    }

    @Test
    fun ilFiltroTieneSoloIPuntiValidi() {
        val raw = listOf(
            point(0.0, 0L),
            point(0.5, 1_000L), // troppo vicino
            point(10.0, 2_000L, accuracy = 120f), // impreciso
            point(10.0, 3_000L),
            point(20.0, 4_000L),
        )
        val filtered = SkiCalc.filter(raw)
        assertEquals(3, filtered.size)
        assertEquals(0.0, SkiCalc.distanceMeters(filtered[0].lat, filtered[0].lon, baseLat, baseLon), 0.01)
    }

    @Test
    fun tracciaDrittaCalcolaDistanzaVelocitaETempo() {
        // 10 punti a 10 m/s (36 km/h) per 9 secondi: circa 90 m.
        val raw = (0..9).map { i -> point(i * 10.0, i * 1000L) }
        val stats = SkiCalc.analyze(raw)
        assertEquals(90.0, stats.distanceM, 0.6)
        assertEquals("12,4", SkiCalc.formatKm(12_400.0))
        assertEquals("0,1", SkiCalc.formatKm(stats.distanceM))
        assertEquals(9_000L, stats.movingMs)
        assertEquals(9_000L, stats.totalMs)
        assertEquals(36.0, stats.maxSpeedKmh, 0.4)
        assertEquals(36.0, stats.avgSpeedKmh, 0.4)
        assertEquals(36.0, stats.currentSpeedMps * 3.6, 0.4)
    }

    @Test
    fun laSostaNonContaComeTempoInMovimento() {
        val raw = mutableListOf<SkiPoint>()
        // 3 secondi in movimento a 10 m/s: 0, 10, 20 m.
        raw += point(0.0, 0L)
        raw += point(10.0, 1_000L)
        raw += point(20.0, 2_000L)
        // Sosta di 10 secondi fermi a 20 m: punti ogni secondo, tutti filtrati.
        for (second in 3..12) raw += point(20.0, second * 1000L)
        // Riparte: 30 m al secondo 13, 40 m al secondo 14.
        raw += point(30.0, 13_000L)
        raw += point(40.0, 14_000L)
        val stats = SkiCalc.analyze(raw)
        assertEquals(40.0, stats.distanceM, 0.6)
        // 1 + 1 + 0 + 0 + 1 + 1 = 4 secondi in movimento su 14 totali.
        assertEquals(4_000L, stats.movingMs)
        assertEquals(14_000L, stats.totalMs)
        assertEquals(10.0, stats.avgSpeedMps, 0.2)
        assertEquals(36.0, stats.maxSpeedKmh, 0.4)
    }

    @Test
    fun ilDislivelloIgnoraIlRumoreDelSensore() {
        val raw = listOf(
            point(0.0, 0L, altitude = 100.0),
            point(10.0, 1_000L, altitude = 100.5), // rumore: ignorato
            point(20.0, 2_000L, altitude = 101.0), // +1
            point(30.0, 3_000L, altitude = 103.0), // +2
            point(40.0, 4_000L, altitude = 102.0), // -1
            point(50.0, 5_000L, altitude = 99.0), // -3
            point(60.0, 6_000L, altitude = 98.0), // -1
            point(70.0, 7_000L, altitude = 96.0), // -2
        )
        val stats = SkiCalc.analyze(raw)
        assertEquals(3.0, stats.ascentM, 0.001)
        assertEquals(7.0, stats.descentM, 0.001)
        assertEquals(96.0, stats.altitudeM!!, 0.001)
        assertEquals(103.0, stats.maxAltitudeM!!, 0.001)
        assertEquals(96.0, stats.minAltitudeM!!, 0.001)
    }

    @Test
    fun contaLeDisceseStimate() {
        // Due discese: 2000 -> 1850, risalita a 1900, poi 1900 -> 1750.
        val altitudes = listOf(
            2000.0, 1980.0, 1950.0, 1900.0, 1850.0,
            1870.0, 1890.0, 1905.0,
            1900.0, 1860.0, 1800.0, 1750.0,
        )
        val raw = altitudes.mapIndexed { i, alt -> point(i * 10.0, i * 1000L, altitude = alt) }
        val stats = SkiCalc.analyze(raw)
        assertEquals(2, stats.descents)
        // 2000 -> 1850 = 150 m, poi 1905 -> 1750 = 155 m.
        assertEquals(305.0, stats.descentM, 0.001)
        assertEquals(55.0, stats.ascentM, 0.001)
    }

    @Test
    fun unaSolaDiscesaInCorsoContaUno() {
        val raw = listOf(
            point(0.0, 0L, altitude = 2000.0),
            point(10.0, 1_000L, altitude = 1950.0),
            point(20.0, 2_000L, altitude = 1900.0),
        )
        assertEquals(1, SkiCalc.analyze(raw).descents)
    }

    @Test
    fun pochePuntiNonProduconoTracce() {
        assertEquals(SkiStats(), SkiCalc.analyze(emptyList()))
        assertEquals(0, SkiCalc.analyze(listOf(point(0.0, 0L))).descents)
    }

    @Test
    fun tracciaSimulataGiornataSci() {
        val raw = mutableListOf<SkiPoint>()
        var meters = 0.0
        var time = 0L
        // Discesa 1: 10 punti, scende di 200 m.
        for (i in 0..9) {
            raw += point(meters, time, altitude = 2000.0 - i * 20.0)
            meters += 10.0
            time += 1000L
        }
        // Risalita in seggiovia: 10 punti, sale di 200 m.
        for (i in 0..9) {
            raw += point(meters, time, altitude = 1800.0 + i * 20.0)
            meters += 5.0
            time += 1000L
        }
        // Pausa: punti fermi (filtrati, non contano).
        for (i in 0..4) raw += point(meters, time + i * 1000L, altitude = 2000.0)
        time += 5000L
        // Discesa 2: 10 punti, scende di 200 m.
        for (i in 0..9) {
            raw += point(meters, time, altitude = 2000.0 - i * 20.0)
            meters += 10.0
            time += 1000L
        }
        // Punto impreciso (scartato).
        raw += point(meters, time, altitude = 1500.0, accuracy = 150f)
        time += 1000L
        // Salto GPS impossibile (scartato).
        raw += point(meters + 200.0, time, altitude = 1500.0)
        time += 1000L
        raw += point(meters + 10.0, time, altitude = 1500.0)

        val stats = SkiCalc.analyze(raw)
        assertEquals(2, stats.descents)
        // Distanza solo in discesa: ~2 * 90 m (più piccoli tratti di transizione).
        assertEquals(210.0, stats.distanceM, 30.0)
        // Dislivello in discesa: accumulo su tutti i tratti in discesa.
        assertEquals(700.0, stats.descentM, 80.0)
        // Velocità massima filtrata: non oltre 36 km/h circa.
        assertTrue(stats.maxSpeedKmh <= 40.0)
        // Tempi separati.
        assertTrue(stats.skiMs > 0L)
        assertTrue(stats.liftMs > 0L)
        assertTrue(stats.pauseMs >= 0L)
        // Segmentazione classifica risalite.
        val segments = SkiCalc.segmentTrack(raw)
        assertTrue(segments.any { it.type == SkiSegmentType.LIFT })
        assertTrue(segments.count { it.type == SkiSegmentType.SKI } >= 2)
    }

    @Test
    fun piccoGpsAnomaloVieneFiltrato() {
        val raw = mutableListOf<SkiPoint>()
        // 5 punti normali a 10 m/s.
        for (i in 0..4) raw += point(i * 10.0, i * 1000L, altitude = 1500.0)
        // Picco: 100 m in 1 secondo (filtrato).
        raw += point(100.0, 5_000L, altitude = 1490.0)
        // Ritorno alla traccia.
        raw += point(50.0, 6_000L, altitude = 1480.0)
        val stats = SkiCalc.analyze(raw)
        // La velocità massima non è il picco.
        assertTrue(stats.maxSpeedKmh < 60.0)
        // Il salto non viene contato nella distanza.
        assertTrue(stats.distanceM < 200.0)
    }

    @Test
    fun quotaBarometricaRispettoAllaPressioneStandard() {
        assertEquals(0.0, SkiCalc.barometricAltitude(1013.25f), 0.05)
        // A 850 hPa l'atmosfera standard dà circa 1450 m.
        assertEquals(1450.0, SkiCalc.barometricAltitude(850f), 40.0)
    }

    @Test
    fun ilContestoChatVuotoSenzaUscite() {
        assertEquals("", skiChatContext(emptyList(), LocalDate.of(2026, 12, 20)))
    }

    @Test
    fun ilContestoChatContieneOggiEUltimaUscita() {
        val zone = ZoneId.of("Europe/Rome")
        val today = LocalDate.of(2026, 12, 20)
        fun at(day: Int, hour: Int): Long =
            LocalDate.of(2026, 12, day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        val todayOuting = SkiOuting(
            id = "oggi",
            startedAt = at(20, 9),
            endedAt = at(20, 11),
            distanceM = 12_400.0,
            movingMs = 3_600_000L,
            totalMs = 7_200_000L,
            maxSpeedMps = 62.3 / 3.6,
            avgSpeedMps = 12_400.0 / 3600.0,
            ascentM = 320.0,
            descentM = 1850.0,
            descents = 5,
        )
        val olderOuting = todayOuting.copy(
            id = "ieri",
            startedAt = at(19, 9),
            endedAt = at(19, 11),
            distanceM = 9_800.0,
            maxSpeedMps = 50.0 / 3.6,
            descents = 3,
        )
        val context = skiChatContext(listOf(olderOuting, todayOuting), today, zone)
        val lines = context.lines()
        assertTrue(lines[0].startsWith("Dati sci di oggi: 12,4 km"))
        assertTrue(lines[0].contains("dislivello in discesa 1850 m"))
        assertTrue(lines[0].contains("velocità massima 62,3 km/h"))
        assertTrue(lines[0].contains("discese stimate 5"))
        assertTrue(lines[1].startsWith("Ultima uscita (oggi):"))
        assertEquals(2, lines.size)

        val onlyOld = skiChatContext(listOf(olderOuting), today, zone)
        assertTrue(onlyOld.startsWith("Ultima uscita (19/12/2026):"))
        assertFalse(onlyOld.contains("Dati sci di oggi"))
        assertTrue(onlyOld.contains("9,8 km"))
    }
}
