package com.nokk.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest {
    private fun task(id: String, title: String, due: String, done: Boolean = false) =
        PlannerItem(id = id, title = title, kind = "task", dueDate = due, completed = done)

    @Test
    fun ricordaSoloOggiEInRitardo() {
        val tasks = listOf(
            task("1", "Oggi", "2026-12-10"),
            task("2", "Ieri", "2026-12-09"),
            task("3", "Domani", "2026-12-11"),
            task("4", "Fatta", "2026-12-09", done = true),
        )
        val plan = planReminders(tasks, "2026-12-10", emptySet())
        assertEquals(2, plan.changes.size)
        assertEquals("Attività in ritardo", plan.changes[0].title)
        assertEquals("Ieri", plan.changes[0].text)
        assertEquals("Attività di oggi", plan.changes[1].title)
        assertEquals(2, plan.keys.size)
    }

    @Test
    fun nonRipeteLoStessoPromemoria() {
        val tasks = listOf(task("1", "Oggi", "2026-12-10"))
        val first = planReminders(tasks, "2026-12-10", emptySet())
        assertEquals(1, first.changes.size)
        assertTrue(planReminders(tasks, "2026-12-10", first.keys).changes.isEmpty())
    }

    @Test
    fun ilGiornoDopoTornaIlPromemoria() {
        val tasks = listOf(task("1", "Oggi", "2026-12-10"))
        val first = planReminders(tasks, "2026-12-10", emptySet())
        assertEquals(1, planReminders(tasks, "2026-12-11", first.keys).changes.size)
    }

    @Test
    fun senzaAttivitaNonAvvisa() {
        assertTrue(planReminders(emptyList(), "2026-12-10", emptySet()).changes.isEmpty())
    }

    @Test
    fun elencaAlMassimoTreNomi() {
        val tasks = (1..5).map { task("$it", "Titolo $it", "2026-12-10") }
        val plan = planReminders(tasks, "2026-12-10", emptySet())
        assertEquals("5 attività di oggi", plan.changes.first().title)
        assertTrue(plan.changes.first().text.contains("e altre 2"))
    }
}
