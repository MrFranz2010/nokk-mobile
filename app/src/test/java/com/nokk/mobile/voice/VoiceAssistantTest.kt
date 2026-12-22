package com.nokk.mobile.voice

import com.nokk.mobile.ski.SkiOuting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAssistantTest {
    private class FakeEffects : VoiceEffects {
        val calls = mutableListOf<String>()
        override fun startWakeListening() { calls += "startWake" }
        override fun stopWakeListening() { calls += "stopWake" }
        override fun startCommandListening() { calls += "startCommand" }
        override fun stopCommandListening() { calls += "stopCommand" }
        override fun ask(question: String) { calls += "ask:$question" }
        override fun speak(spoken: String) { calls += "speak:$spoken" }
        override fun stopSpeaking() { calls += "stopSpeaking" }
        override fun playEarcon() { calls += "playEarcon" }
    }

    private class FakeMusicActions(var active: Boolean) : MusicActions {
        val calls = mutableListOf<String>()
        override fun isMusicActive(): Boolean = active
        override fun pauseMedia() { calls += "pause" }
        override fun playMedia() { calls += "play" }
        override fun requestTransientDuck() { calls += "duck" }
        override fun releaseTransientDuck() { calls += "unduck" }
    }

    private fun setup(active: Boolean, wake: Boolean): Triple<VoiceAssistant, FakeEffects, FakeMusicActions> {
        val effects = FakeEffects()
        val music = FakeMusicActions(active)
        val assistant = VoiceAssistant(effects, MusicGate(music))
        assistant.start(wake)
        effects.calls.clear()
        music.calls.clear()
        return Triple(assistant, effects, music)
    }

    @Test
    fun conVoceSpentaIlTastoManualeAvviaLaDomanda() {
        val (assistant, effects, music) = setup(active = true, wake = false)
        assertEquals(VoiceState.OFF, assistant.state)
        assertFalse(effects.calls.contains("startWake"))
        // La parola non è attiva: "hey nokk" non fa nulla.
        assistant.onWakeWord()
        assertEquals(VoiceState.OFF, assistant.state)
        // Il pulsante Ascolta / tasto cuffie invece funziona.
        assistant.onManualTrigger()
        assertEquals(VoiceState.COMMAND_LISTENING, assistant.state)
        assertEquals(listOf("stopWake", "playEarcon", "startCommand"), effects.calls)
        assertEquals(listOf("pause"), music.calls)
    }

    @Test
    fun cicloCompletoParolaDomandaRispostaMusica() {
        val (assistant, effects, music) = setup(active = true, wake = true)
        assertEquals(VoiceState.WAKE_LISTENING, assistant.state)

        // "hey nokk": prima si ferma l'ascolto della parola, poi si mette in pausa la musica.
        assistant.onWakeWord()
        assertEquals(VoiceState.COMMAND_LISTENING, assistant.state)
        assertEquals(listOf("stopWake", "playEarcon", "startCommand"), effects.calls)
        assertEquals(listOf("pause"), music.calls)
        effects.calls.clear()

        assistant.onCommandResult("quanti chilometri ho fatto oggi?")
        assertEquals(VoiceState.WAITING_REPLY, assistant.state)
        assertEquals(listOf("stopCommand", "ask:quanti chilometri ho fatto oggi?"), effects.calls)
        effects.calls.clear()

        // Durante la risposta la parola di attivazione resta spenta.
        assistant.onReply("Oggi hai fatto 12,4 chilometri.")
        assertEquals(VoiceState.SPEAKING, assistant.state)
        assertEquals(listOf("speak:Oggi hai fatto 12,4 chilometri."), effects.calls)
        effects.calls.clear()

        // Finita la risposta: prima riparte la musica, poi torna l'ascolto della parola.
        assistant.onSpeakFinished()
        assertEquals(VoiceState.WAKE_LISTENING, assistant.state)
        assertEquals(listOf("startWake"), effects.calls)
        assertEquals(listOf("pause", "play"), music.calls)
    }

    @Test
    fun senzaMusicaNonInviaPausaNePlay() {
        val (assistant, effects, music) = setup(active = false, wake = true)
        assistant.onManualTrigger()
        assertEquals(VoiceState.COMMAND_LISTENING, assistant.state)
        assertTrue(music.calls.isEmpty())
        assistant.onCommandResult("qual è la mia velocità massima?")
        assistant.onReply("La velocità massima è 62,3 chilometri orari.")
        assistant.onSpeakFinished()
        assertEquals(VoiceState.WAKE_LISTENING, assistant.state)
        assertTrue(music.calls.isEmpty())
        assertTrue(effects.calls.contains("startWake"))
    }

    @Test
    fun seLaMusicaNonSiFermaSiAbbassaIlVolumePoiSiRipristina() {
        val (assistant, effects, music) = setup(active = true, wake = true)
        assistant.onWakeWord()
        assertEquals(listOf("pause"), music.calls)
        // Dopo la pausa la musica suona ancora: si chiede il focus temporaneo.
        assertTrue(assistant.onMusicPauseCheck(stillActive = true))
        assertEquals(listOf("pause", "duck"), music.calls)
        // Comando vuoto (nessuna domanda): la musica riparte e si torna in attesa.
        assistant.onCommandResult("")
        assertEquals(VoiceState.WAKE_LISTENING, assistant.state)
        assertEquals(listOf("pause", "duck", "play", "unduck"), music.calls)
        assertTrue(effects.calls.contains("startWake"))
        assertFalse(effects.calls.any { it.startsWith("ask:") })
    }

    @Test
    fun seLaPausaFunzionaNonSiAbbassaIlVolume() {
        val (assistant, _, music) = setup(active = true, wake = true)
        assistant.onWakeWord()
        assertFalse(assistant.onMusicPauseCheck(stillActive = false))
        assertEquals(listOf("pause"), music.calls)
    }

    @Test
    fun seLaChatNonRispondeLaMusicaRiparte() {
        val (assistant, effects, music) = setup(active = true, wake = true)
        assistant.onManualTrigger()
        assistant.onCommandResult("quanti km?")
        assistant.onAskFailed()
        assertEquals(VoiceState.WAKE_LISTENING, assistant.state)
        assertEquals(listOf("pause", "play"), music.calls)
        assertTrue(effects.calls.contains("startWake"))
    }

    @Test
    fun erroreDuranteLaRispostaRipristinaMusicaEAttesa() {
        val (assistant, effects, music) = setup(active = true, wake = true)
        assistant.onManualTrigger()
        assistant.onCommandResult("domanda")
        assistant.onReply("risposta lunga")
        effects.calls.clear()
        assistant.onError()
        assertEquals(VoiceState.WAKE_LISTENING, assistant.state)
        assertEquals(listOf("stopSpeaking", "startWake"), effects.calls)
        assertEquals(listOf("pause", "play"), music.calls)
    }

    @Test
    fun stopDuranteLaRegistrazioneRilasciaTutto() {
        val (assistant, effects, music) = setup(active = true, wake = true)
        assistant.onManualTrigger()
        assistant.onCommandResult("domanda")
        assistant.onReply("risposta")
        effects.calls.clear()
        assistant.stop()
        assertEquals(VoiceState.OFF, assistant.state)
        assertTrue(effects.calls.contains("stopSpeaking"))
        assertTrue(effects.calls.contains("stopWake"))
        assertEquals(listOf("pause", "play"), music.calls)
    }

    @Test
    fun ilTriggerManualeNonInterrompeAscoltoORisposta() {
        val (assistant, effects, _) = setup(active = true, wake = true)
        assistant.onManualTrigger()
        effects.calls.clear()
        assistant.onManualTrigger()
        assistant.onCommandResult("domanda")
        effects.calls.clear()
        assistant.onManualTrigger()
        assertTrue(effects.calls.isEmpty())
        assertEquals(VoiceState.WAITING_REPLY, assistant.state)
    }

    @Test
    fun riconosceLaParolaHeyNokkInVarieForme() {
        assertTrue(matchesWakeWord("hey nokk"))
        assertTrue(matchesWakeWord("Hey Nokk, quanti km?"))
        assertTrue(matchesWakeWord("ehi nok"))
        assertTrue(matchesWakeWord("ei noc"))
        assertTrue(matchesWakeWord("nokk"))
        assertTrue(matchesWakeWord("hey nock"))
        assertFalse(matchesWakeWord(""))
        assertFalse(matchesWakeWord("ciao come stai"))
        assertFalse(matchesWakeWord("no"))
        assertFalse(matchesWakeWord("un altro no"))
        assertFalse(matchesWakeWord("ok"))
        assertFalse(matchesWakeWord("nokia"))
    }

    @Test
    fun rispostaBreveVieneLettaIntera() {
        val reply = "La velocità massima è 62,3 km/h."
        assertEquals(reply, speakableReply(reply))
    }

    @Test
    fun rispostaLungaLeggeUnRiassuntoEIoTTestoRestaInChat() {
        val long = buildString {
            append("Oggi hai fatto una bella giornata sulla neve. ")
            repeat(12) { append("Hai fatto molte discese veloci e la qualità della neve era ottima. ") }
        }
        val summary = "Dati sci di oggi: 12,4 chilometri, dislivello in discesa 1850 metri, velocità massima 62,3 chilometri orari."
        val spoken = speakableReply("**$long**", summary)
        assertTrue(spoken.startsWith("Oggi hai fatto una bella giornata sulla neve."))
        assertTrue(spoken.contains(summary))
        assertTrue(spoken.contains("Il testo completo è nella chat."))
        assertFalse(spoken.contains("**"))
        assertTrue(spoken.length < cleanForSpeech(long).length)
    }

    @Test
    fun rispostaLungaSenzaDatiSciChiudeConIndicazioneChat() {
        val long = "Prima frase breve. " + "Altre parole ".repeat(40)
        val spoken = speakableReply(long)
        assertTrue(spoken.startsWith("Prima frase breve."))
        assertTrue(spoken.endsWith("Il testo completo è nella chat."))
    }

    @Test
    fun riassuntoVociosoSoloSeCiSonoUsciteDiOggi() {
        val now = System.currentTimeMillis()
        val outing = SkiOuting(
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
        val summary = spokenSkiSummary(listOf(outing))
        assertTrue(summary.contains("12,4 chilometri"))
        assertTrue(summary.contains("1850 metri"))
        assertTrue(summary.contains("62,3 chilometri orari"))
        val old = outing.copy(startedAt = now - 3L * 24 * 3600 * 1000)
        assertEquals("", spokenSkiSummary(listOf(old)))
    }

    @Test
    fun wakeWordDetectorRichiedeDueParzialiConsecutivi() {
        val detector = WakeWordDetector()
        // Un frammento instabile da solo non fa scattare.
        assertFalse(detector.onPartial("ciao"))
        // Due parziali consecutivi con la parola fanno scattare.
        assertFalse(detector.onPartial("hey nokk"))
        assertTrue(detector.onPartial("hey nokk"))
        // Si è resettato: un altro parziale da solo non basta.
        assertFalse(detector.onPartial("hey nokk"))
    }

    @Test
    fun wakeWordDetectorScattaSulRisultatoFinale() {
        val detector = WakeWordDetector()
        assertTrue(detector.onFinal("hey nokk"))
        assertFalse(detector.onFinal("ciao"))
    }

    @Test
    fun earconSuonaQuandoAttivo() {
        val effects = FakeEffects()
        val music = FakeMusicActions(true)
        val assistant = VoiceAssistant(effects, MusicGate(music), earconEnabled = true)
        assistant.start(true)
        effects.calls.clear()
        assistant.onWakeWord()
        assertTrue(effects.calls.contains("playEarcon"))
    }

    @Test
    fun earconNonSuonaQuandoDisattivo() {
        val effects = FakeEffects()
        val music = FakeMusicActions(true)
        val assistant = VoiceAssistant(effects, MusicGate(music), earconEnabled = false)
        assistant.start(true)
        effects.calls.clear()
        assistant.onWakeWord()
        assertFalse(effects.calls.contains("playEarcon"))
        assertTrue(effects.calls.contains("startCommand"))
    }

    @Test
    fun matchesWakeWordAccettaRisultatiConcatenatiMaNonNokia() {
        assertTrue(matchesWakeWord("heynokk"))
        assertTrue(matchesWakeWord("heynok"))
        assertFalse(matchesWakeWord("nokia"))
        assertFalse(matchesWakeWord(""))
    }
}
