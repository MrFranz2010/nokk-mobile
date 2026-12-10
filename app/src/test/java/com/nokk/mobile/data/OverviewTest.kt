package com.nokk.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewTest {
    private fun task(title: String, due: String, done: Boolean = false) =
        PlannerItem(id = title, title = title, kind = "task", dueDate = due, completed = done)

    private fun pipeline(topic: String, status: String, error: String = "") =
        Pipeline(id = topic, topic = topic, status = status, error = error)

    private fun bot(name: String, runStatus: String) =
        Bot(id = name, name = name, emoji = "🤖", role = "", runs = listOf(BotRun("2026-12-10T08:00", runStatus, "testo")))

    @Test
    fun senzaProblemiLaSaluteEVerde() {
        val summary = eyeSummary(emptyList(), emptyList(), emptyList(), emptyList(), "2026-12-10")
        assertEquals("ok", summary.health)
        assertEquals(0, summary.attentionCount)
    }

    @Test
    fun ilWidgetMostraPrimaGliErrori() {
        val summary = eyeSummary(
            emptyList(),
            listOf(task("Tardi", "2026-12-01")),
            listOf(pipeline("Sito", "error")),
            emptyList(),
            "2026-12-10",
        )
        val card = eyeCard(summary)
        assertEquals("bad", card.health)
        assertEquals("⛔", card.lines.first().first)
    }

    @Test
    fun pipelineRottaPortaARosso() {
        val summary = eyeSummary(
            emptyList(),
            emptyList(),
            listOf(pipeline("Sito", "error")),
            emptyList(),
            "2026-12-10",
        )
        assertEquals("bad", summary.health)
        assertEquals(1, summary.failingPipelines.size)
    }

    @Test
    fun botInErrorePortaARosso() {
        val summary = eyeSummary(
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(bot("Cercatore", "error")),
            "2026-12-10",
        )
        assertEquals("bad", summary.health)
    }

    @Test
    fun attivitaInRitardoSonoElencate() {
        val summary = eyeSummary(
            emptyList(),
            listOf(task("Vecchia", "2026-12-01"), task("Oggi", "2026-12-10"), task("Fatta", "2026-12-01", true)),
            emptyList(),
            emptyList(),
            "2026-12-10",
        )
        assertEquals(listOf("Vecchia"), summary.overdueTasks.map { it.title })
        assertEquals(listOf("Oggi"), summary.dueTodayTasks.map { it.title })
        assertEquals("warn", summary.health)
    }

    @Test
    fun prossimoEventoSaltaQuelliPassati() {
        val events = listOf(
            PlannerItem("a", "Ieri", "event", startsAt = "2026-12-09T10:00"),
            PlannerItem("b", "Domani", "event", startsAt = "2026-12-11T09:00"),
        )
        val summary = eyeSummary(events, emptyList(), emptyList(), emptyList(), "2026-12-10")
        assertEquals("Domani", summary.nextEvent?.title)
    }

    @Test
    fun senzaEventiNonCENessunProssimo() {
        val summary = eyeSummary(emptyList(), emptyList(), emptyList(), emptyList(), "2026-12-10")
        assertNull(summary.nextEvent)
    }

    @Test
    fun ilWidgetRileggeIlRiepilogo() {
        val card = EyeCard("warn", 2, listOf("⚠️" to "Bollette in ritardo", "📌" to "Esame"))
        val decoded = decodeEyeCard(encodeEyeCard(card))
        assertEquals("warn", decoded?.health)
        assertEquals(2, decoded?.attention)
        assertEquals(card.lines, decoded?.lines)
    }

    @Test
    fun riepilogoRottoNonRompeIlWidget() {
        assertNull(decodeEyeCard(""))
        assertNull(decodeEyeCard("spazzatura"))
    }

    @Test
    fun pipelineInCorsoContanoComeLavoro() {
        val summary = eyeSummary(
            emptyList(),
            emptyList(),
            listOf(pipeline("Uno", "build_running"), pipeline("Due", "choosing")),
            emptyList(),
            "2026-12-10",
        )
        assertEquals(1, summary.runningPipelines.size)
        assertEquals(1, summary.waitingPipelines.size)
        assertTrue(summary.attentionCount > 0)
    }
}
