package com.nokk.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutboxTest {
    @Test
    fun testoVuotoNonDaMessaggi() {
        assertTrue(decodeOutbox("").isEmpty())
        assertTrue(decodeOutbox("non json").isEmpty())
    }

    @Test
    fun salvaERileggeLaCoda() {
        val items = listOf(
            PendingMessage("abc", "primo", 1L),
            PendingMessage("abc", "secondo", 2L),
        )
        assertEquals(items, decodeOutbox(encodeOutbox(items)))
    }

    @Test
    fun laCodaHaUnTetto() {
        var items = emptyList<PendingMessage>()
        repeat(25) { index -> items = addPending(items, PendingMessage("c", "m$index", index.toLong())) }
        assertEquals(20, items.size)
        assertEquals("m5", items.first().text)
    }

    @Test
    fun toglieSoloIlMessaggioInviato() {
        val first = PendingMessage("abc", "primo", 1L)
        val second = PendingMessage("abc", "secondo", 2L)
        assertEquals(listOf(second), removePending(listOf(first, second), first))
    }
}
