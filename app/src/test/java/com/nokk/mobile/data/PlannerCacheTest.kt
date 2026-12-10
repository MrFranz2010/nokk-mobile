package com.nokk.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerCacheTest {
    @Test
    fun salvaERileggeEventiEAttivita() {
        val payload = PlannerPayload(
            events = listOf(
                PlannerItem("e1", "Dentista", "event", startsAt = "2026-12-11T09:00", description = "Portare i documenti"),
            ),
            tasks = listOf(
                PlannerItem("t1", "Bollette", "task", dueDate = "2026-12-12"),
                PlannerItem("t2", "Fatta", "task", dueDate = "2026-12-01", completed = true),
            ),
        )
        val back = decodePlanner(encodePlanner(payload))
        assertEquals(payload.events, back.events)
        assertEquals(payload.tasks, back.tasks)
    }

    @Test
    fun senzaCopiaIlPianoEVeoto() {
        assertTrue(decodePlanner("").all.isEmpty())
        assertTrue(decodePlanner("non json").all.isEmpty())
    }

    @Test
    fun scartaElementiSenzaId() {
        val raw = """{"tasks":[{"title":"Senza id"},{"id":"ok","title":"Con id"}]}"""
        val back = decodePlanner(raw)
        assertEquals(1, back.tasks.size)
        assertEquals("Con id", back.tasks.first().title)
    }
}
