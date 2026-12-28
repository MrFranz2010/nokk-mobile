package com.nokk.mobile.voice

import com.nokk.mobile.ski.SkiOuting
import com.nokk.mobile.ski.SkiWeather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelIntentTest {

    @Test
    fun normalizeRimuovePunteggiaturaEMinuscolo() {
        assertEquals("che ora è", normalizeQuestion("Che ora è?!"))
        assertEquals("quanti km ho fatto", normalizeQuestion("  Quanti   KM ho fatto?  "))
    }

    @Test
    fun promptChatContieneSistema() {
        val p = buildChatPrompt("ciao")
        assertTrue(p.contains("<|im_start|>system"))
        assertTrue(p.contains("NOKK"))
        assertTrue(p.contains("ciao"))
    }

    @Test
    fun promptContieneTemplateEsempi() {
        val p = buildClassificationPrompt("Che ora è?")
        assertTrue(p.contains("<|im_start|>system"))
        assertTrue(p.contains("<|im_start|>user"))
        assertTrue(p.contains("che ora è"))
        assertTrue(p.contains("TIME"))
        assertTrue(p.contains("SKI"))
        assertTrue(p.contains("WEATHER"))
        assertTrue(p.contains("UNKNOWN"))
    }

    @Test
    fun parseRiconosceEtichetta() {
        assertEquals(LocalIntent.TIME, parseIntentLabel("TIME"))
        assertEquals(LocalIntent.SKI, parseIntentLabel("La risposta è SKI."))
        assertEquals(LocalIntent.WEATHER, parseIntentLabel("weather"))
        assertEquals(LocalIntent.UNKNOWN, parseIntentLabel("boh"))
    }

    @Test
    fun costantiModelloCoerenti() {
        assertEquals("Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task", LocalModelManager.MODEL_NAME)
        assertEquals(546660344L, LocalModelManager.EXPECTED_SIZE_BYTES)
        assertEquals(64, LocalModelManager.EXPECTED_SHA256.length)
    }

    @Test
    fun regoleRiconosconoFrasiItaliane() {
        assertTrue(OfflineVoiceAnswer.isOfflineAnswerable("che ora è?"))
        assertTrue(OfflineVoiceAnswer.isOfflineAnswerable("quanti chilometri ho fatto oggi?"))
        assertTrue(OfflineVoiceAnswer.isOfflineAnswerable("com'è il meteo?"))
        assertNotNull(OfflineVoiceAnswer.answer("che ore sono adesso?", emptyList(), System.currentTimeMillis()))
        assertNotNull(OfflineVoiceAnswer.answer("quanti km ho fatto oggi?", listOf(), System.currentTimeMillis()))
    }

    @Test
    fun regoleRiconosconoFormeDialettaliSemplici() {
        // forme con parole chiave presenti
        assertTrue(OfflineVoiceAnswer.isOfflineAnswerable("che ora xe?"))
        assertTrue(OfflineVoiceAnswer.isOfflineAnswerable("meteo de oggi"))
    }

    @Test
    fun compitiNonDiventanoSci() {
        assertEquals(null, OfflineVoiceAnswer.ruleIntent("riassumi i compiti di oggi"))
        assertFalse(OfflineVoiceAnswer.isOfflineAnswerable("riassumi i compiti di oggi"))
        assertTrue(OfflineVoiceAnswer.isPlannerQuestion("riassumi i compiti di oggi"))
        assertTrue(OfflineVoiceAnswer.isPlannerQuestion("cosa devo fare oggi"))
        assertTrue(OfflineVoiceAnswer.isPlannerQuestion("to-do"))
    }

    @Test
    fun sciRestaSci() {
        assertEquals(LocalIntent.SKI, OfflineVoiceAnswer.ruleIntent("quanti km ho fatto oggi?"))
        assertEquals(LocalIntent.SKI, OfflineVoiceAnswer.ruleIntent("dislivello dell'ultima uscita"))
    }

    @Test
    fun pcSpentoSaluto() {
        assertTrue(OfflineVoiceAnswer.isOfflineAnswerable("yo"))
        assertTrue(OfflineVoiceAnswer.isGreeting("yo"))
        val reply = OfflineVoiceAnswer.answer("yo", emptyList(), System.currentTimeMillis())
        assertNotNull(reply)
        assertFalse(reply!!.contains("PC", ignoreCase = true))
        assertFalse(reply.contains("Impostazioni", ignoreCase = true))
    }

    @Test
    fun pcSpentoDomandaGenerica() {
        assertFalse(OfflineVoiceAnswer.isOfflineAnswerable("raccontami una storia"))
        val msg = LocalModelManager.notReadyMessage(true)
        assertTrue(msg.contains("PC non risponde"))
        assertFalse(msg.contains("non ha capito", ignoreCase = true))
    }

    @Test
    fun modelloDisattivato() {
        assertEquals(OfflineVoiceAnswer.MODEL_DISABLED, "Modello locale disattivato in Impostazioni.")
        val msg = LocalModelManager.notReadyMessage(false)
        assertTrue(msg.contains("scaricalo", ignoreCase = true))
    }

    @Test
    fun ruleIntentFunziona() {
        assertEquals(LocalIntent.TIME, OfflineVoiceAnswer.ruleIntent("che ora è?"))
        assertEquals(LocalIntent.SKI, OfflineVoiceAnswer.ruleIntent("quanti km ho fatto?"))
        assertEquals(LocalIntent.WEATHER, OfflineVoiceAnswer.ruleIntent("che temperatura fa?"))
        assertEquals(null, OfflineVoiceAnswer.ruleIntent("apri il calendario"))
    }
}