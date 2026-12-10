package com.nokk.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JobSnapshotTest {
    @Test
    fun primaVoltaAvvisaSoloPerICambi() {
        val pipelines = listOf(Pipeline("p1", "Sito", "done"))
        val changes = detectJobChanges("", pipelines, emptyList())
        assertEquals(1, changes.size)
        assertEquals("Pipeline completata", changes.first().title)
    }

    @Test
    fun nessunAvvisoSeLoStatoNonCambia() {
        val pipelines = listOf(Pipeline("p1", "Sito", "done"))
        val snapshot = jobSnapshot(pipelines, emptyList())
        assertTrue(detectJobChanges(snapshot, pipelines, emptyList()).isEmpty())
    }

    @Test
    fun avvisaQuandoServeUnaScelta() {
        val pipelines = listOf(Pipeline("p1", "App", "choosing"))
        val changes = detectJobChanges("", pipelines, emptyList())
        assertEquals("Serve una scelta", changes.first().title)
    }

    @Test
    fun avvisaIlBotInErroreSoloUnaVolta() {
        val bots = listOf(
            Bot("b1", "Cercatore", "🔎", "", runs = listOf(BotRun("2026-12-10T10:00", "error", "Rete assente"))),
        )
        val first = detectJobChanges("", emptyList(), bots)
        assertEquals(1, first.size)
        assertTrue(first.first().text.contains("Rete assente"))
        val snapshot = jobSnapshot(emptyList(), bots)
        assertTrue(detectJobChanges(snapshot, emptyList(), bots).isEmpty())
    }

    @Test
    fun unaNuovaEsecuzioneRiuscitaNonAvvisa() {
        val bots = listOf(
            Bot("b1", "Cercatore", "🔎", "", runs = listOf(BotRun("2026-12-10T11:00", "ok", "Fatto"))),
        )
        assertTrue(detectJobChanges("", emptyList(), bots).isEmpty())
    }
}
