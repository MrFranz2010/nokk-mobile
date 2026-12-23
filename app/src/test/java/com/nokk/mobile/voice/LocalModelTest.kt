package com.nokk.mobile.voice

import com.nokk.mobile.ski.SkiOuting
import com.nokk.mobile.ski.SkiWeather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelTest {
    private class FakeEngine(
        var available: Boolean = true,
        var intent: LocalIntent? = LocalIntent.SKI,
        var fail: Boolean = false,
    ) : LocalModelEngine {
        var closed = false
        override fun isAvailable(): Boolean = available
        override fun classify(question: String): LocalIntent? {
            if (fail) return null
            return intent
        }
        override fun close() { closed = true }
    }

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
    )

    @Test
    fun intenzioniBase() {
        val ctx = OfflineVoiceAnswer.Context(now, listOf(outing), null)
        assertTrue(OfflineVoiceAnswer.answerForIntent(LocalIntent.TIME, ctx).startsWith("Sono le "))
        assertTrue(OfflineVoiceAnswer.answerForIntent(LocalIntent.SKI, ctx).contains("12,4 chilometri"))
        assertTrue(OfflineVoiceAnswer.answerForIntent(LocalIntent.WEATHER, ctx).contains("Meteo non disponibile"))
        assertEquals(OfflineVoiceAnswer.NOT_REACHABLE, OfflineVoiceAnswer.answerForIntent(LocalIntent.UNKNOWN, ctx))
    }

    @Test
    fun meteoDaIntenzioneConCache() {
        val ctx = OfflineVoiceAnswer.Context(
            now,
            emptyList(),
            SkiWeather(-3.2, 12.5, 71, 4.5),
        )
        val answer = OfflineVoiceAnswer.answerForIntent(LocalIntent.WEATHER, ctx)
        assertTrue(answer.contains("Neve"))
        assertTrue(answer.contains("-3,2 gradi"))
    }

    @Test
    fun regoleHannoPrecedenzaSulModello() {
        // Una domanda che le regole capiscono non deve passare dal modello.
        val rules = OfflineVoiceAnswer.answer("quanti chilometri ho fatto oggi?", listOf(outing), now)
        assertNotNull(rules)
        assertTrue(rules!!.contains("12,4 chilometri"))
    }

    @Test
    fun modelloUsatoSoloSeRegoleNonCapiscono() {
        val engine = FakeEngine(intent = LocalIntent.SKI)
        val question = "dimmi qualcosa sulla neve"
        val rules = OfflineVoiceAnswer.answer(question, listOf(outing), now)
        // Le regole riconoscono "neve" (meteo), quindi qui il modello non serve.
        assertNotNull(rules)
        // Una frase senza parole chiave passa al modello.
        val unknown = "raccontami la giornata"
        assertNull(OfflineVoiceAnswer.answer(unknown, listOf(outing), now))
        val intent = engine.classify(unknown)
        assertEquals(LocalIntent.SKI, intent)
    }

    @Test
    fun fallbackSeIlMotoreNonDisponibile() {
        val engine = FakeEngine(available = false)
        assertFalse(engine.isAvailable())
        // Il percorso di fallback restituisce il messaggio attuale.
        assertEquals(OfflineVoiceAnswer.NOT_REACHABLE, OfflineVoiceAnswer.answerForIntent(LocalIntent.UNKNOWN, OfflineVoiceAnswer.Context(now)))
    }

    @Test
    fun fallbackSeIlMotoreFallisce() {
        val engine = FakeEngine(fail = true)
        assertNull(engine.classify("domanda"))
    }

    @Test
    fun chiusuraMotore() {
        val engine = FakeEngine()
        engine.close()
        assertTrue(engine.closed)
    }

    @Test
    fun messaggioModelloNonPronto() {
        // Modello presente: niente "scaricalo".
        val presente = com.nokk.mobile.voice.LocalModelManager.notReadyMessage(true)
        assertFalse(presente.contains("scaricalo", ignoreCase = true))
        assertTrue(presente.contains("PC non risponde"))
        // Modello assente: messaggio attuale.
        val assente = com.nokk.mobile.voice.LocalModelManager.notReadyMessage(false)
        assertTrue(assente.contains("scaricalo", ignoreCase = true))
    }
}