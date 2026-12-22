package com.nokk.mobile.voice

import com.nokk.mobile.ski.SkiCalc
import com.nokk.mobile.ski.SkiOuting
import com.nokk.mobile.ski.SkiWeather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class OfflineVoiceAnswerTest {
    private val now = System.currentTimeMillis()
    private val outing = SkiOuting(
        id = "x",
        startedAt = now,
        endedAt = now + 3_600_000L,
        distanceM = 12_400.0,
        movingMs = 3_600_000L,
        totalMs = 7_200_000L,
        maxSpeedMps = 62.3 / 3.6,
        avgSpeedMps = 12_400.0 / 3600.0,
        ascentM = 300.0,
        descentM = 1850.0,
        descents = 5,
        points = listOf(
            com.nokk.mobile.ski.SkiPoint(45.0, 6.0, altitudeM = 2100.0, timeMs = now),
        ),
    )

    @Test
    fun riconosceDomandaDistanza() {
        assertTrue(isOfflineQuestion("quanti chilometri ho fatto oggi?"))
        assertTrue(OfflineVoiceAnswer.isOfflineAnswerable("quanti km ho fatto?"))
    }

    @Test
    fun riconosceOraAttuale() {
        assertTrue(isOfflineQuestion("che ora è?"))
        assertTrue(isOfflineQuestion("che ore sono?"))
    }

    @Test
    fun riconosceMeteo() {
        assertTrue(isOfflineQuestion("com'è il meteo?"))
        assertTrue(isOfflineQuestion("che temperatura fa?"))
    }

    @Test
    fun nonRiconosceComandi() {
        assertFalse(isOfflineQuestion("apri il calendario"))
        assertFalse(isOfflineQuestion("cancella il messaggio"))
        assertFalse(isOfflineQuestion("avvia la registrazione"))
    }

    @Test
    fun nonRiconosceCalendario() {
        assertFalse(isOfflineQuestion("quali appuntamenti ho domani?"))
        assertFalse(isOfflineQuestion("aprimi il calendario"))
    }

    @Test
    fun nonRiconosceMemoria() {
        assertFalse(isOfflineQuestion("cosa ti ricordi di me?"))
        assertFalse(isOfflineQuestion("memoria"))
    }

    @Test
    fun nonRiconosceRicerca() {
        assertFalse(isOfflineQuestion("cerca notizie sul meteo"))
        assertFalse(isOfflineQuestion("cerca su internet"))
    }

    @Test
    fun rispostaDistanzaContieneDati() {
        val answer = offlineAnswer("quanti chilometri ho fatto oggi?", listOf(outing), now)
        assertNotNull(answer)
        assertTrue(answer!!.contains("12,4 chilometri"))
        assertTrue(answer.contains("62,3 chilometri orari"))
        assertTrue(answer.contains("1850 metri"))
    }

    @Test
    fun rispostaOraContieneOra() {
        val answer = offlineAnswer("che ora è?", emptyList(), now)
        assertNotNull(answer)
        assertTrue(answer!!.startsWith("Sono le "))
    }

    @Test
    fun rispostaSenzaUsciteDiceNessunDato() {
        val answer = offlineAnswer("quanti km ho fatto?", emptyList(), now)
        assertNotNull(answer)
        assertTrue(answer!!.contains("Non ho dati sci salvati"))
    }

    @Test
    fun rispostaMeteoConCache() {
        val weather = SkiWeather(temperatureC = -3.2, windKmh = 12.5, weatherCode = 71, snowfallCm = 4.5)
        val answer = offlineAnswer("com'è il meteo?", emptyList(), now, weather)
        assertNotNull(answer)
        assertTrue(answer!!.contains("Neve"))
        assertTrue(answer.contains("-3,2 gradi"))
        assertTrue(answer.contains("12,5 km/h"))
    }

    @Test
    fun rispostaMeteoSenzaCacheDiceNonDisponibile() {
        val answer = offlineAnswer("com'è il meteo?", emptyList(), now)
        assertNotNull(answer)
        assertTrue(answer!!.contains("Meteo non disponibile offline"))
    }

    @Test
    fun domandaNonRispondibileRestituisceNull() {
        assertNull(offlineAnswer("apri il calendario", emptyList(), now))
    }

    @Test
    fun notReachableCostante() {
        assertEquals("NOKK sul PC non è raggiungibile, riprova quando è acceso.", OfflineVoiceAnswer.NOT_REACHABLE)
    }

    @Test
    fun aliasFunzionano() {
        assertTrue(isOfflineAnswerable("quanti km?"))
        assertNotNull(offlineReply("quanti km?", listOf(outing), now))
        assertNotNull(answerOffline("quanti km?", listOf(outing), now))
    }


    @Test
    fun shortenForVoiceRiduceRispostaLunga() {
        val long = "Oggi hai fatto 12.4 km con velocità massima 62.3 km/h. Inoltre il dislivello è di 1850 metri e la durata è di due ore. Buona sciata!"
        val short = shortenForVoice(long)
        assertTrue(short.length < long.length)
        assertTrue(short.startsWith("Oggi hai fatto 12.4 km"))
    }

    @Test
    fun shortenForVoiceMantieneRispostaBreve() {
        val t = "Sono le 14:30."
        assertEquals(t, shortenForVoice(t))
    }

    @Test
    fun shortenForVoiceMantieneNumeriEUnita() {
        val t = "Velocità massima 62.3 km/h, distanza 12.4 km, dislivello 1850 m."
        val s = shortenForVoice(t)
        assertTrue(s.contains("62.3"))
        assertTrue(s.contains("km/h"))
        assertTrue(s.contains("12.4"))
    }
}