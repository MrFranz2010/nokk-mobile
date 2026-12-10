package com.nokk.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private val chats = listOf(
        Conversation("1", "Piano di studio", listOf(ChatMessage("user", "Prepara un piano per l'esame"))),
        Conversation("2", "Vacanze", listOf(ChatMessage("user", "Dove andare a luglio?"))),
    )

    @Test
    fun cercaNelTitoloDellaChat() {
        val hits = searchEverything("studio", chats, emptyList(), emptyList())
        assertEquals(1, hits.size)
        assertEquals("1", (hits.first() as SearchHit.Chat).id)
    }

    @Test
    fun cercaNelTestoDeiMessaggi() {
        val hits = searchEverything("esame", chats, emptyList(), emptyList())
        assertEquals(1, hits.size)
        assertTrue(hits.first().subtitle.contains("esame"))
    }

    @Test
    fun cercaNelleAttivita() {
        val tasks = listOf(PlannerItem("t1", "Comprare pane", "task", dueDate = "2026-12-11"))
        val hits = searchEverything("pane", emptyList(), tasks, emptyList())
        assertEquals(1, hits.size)
        assertEquals("Scade 2026-12-11", hits.first().subtitle)
    }

    @Test
    fun cercaNeiBot() {
        val bots = listOf(Bot("b1", "Cercatore", "🔎", "Trova notizie sul web"))
        val hits = searchEverything("notizie", emptyList(), emptyList(), bots)
        assertEquals(1, hits.size)
        assertTrue(hits.first() is SearchHit.Bot)
    }

    @Test
    fun unaLetteraNonBasta() {
        assertTrue(searchEverything("a", chats, emptyList(), emptyList()).isEmpty())
        assertTrue(searchEverything("  ", chats, emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun rispettaIlLimite() {
        val many = (1..50).map { Conversation(it.toString(), "Chat $it", emptyList()) }
        assertEquals(5, searchEverything("chat", many, emptyList(), emptyList(), limit = 5).size)
    }
}
