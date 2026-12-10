package com.nokk.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BotsCacheTest {
    @Test
    fun salvaERileggeTuttiICampi() {
        val bots = listOf(
            Bot(
                id = "b1",
                name = "Cercatore",
                emoji = "🔎",
                role = "Cerca notizie",
                terminal = true,
                appTools = false,
                scheduleEnabled = true,
                scheduleTime = "07:30",
                scheduleDays = listOf(1, 3, 5),
                schedulePrompt = "Cerca le novità",
                memory = listOf("Preferisce fonti italiane"),
                webhook = "https://example.test/hook",
                runs = listOf(BotRun("2026-12-10T07:30", "ok", "Fatto")),
            ),
        )
        val back = decodeBots(encodeBots(bots))
        assertEquals(bots, back)
    }

    @Test
    fun fileRottoNonFermaLaSchermata() {
        assertTrue(decodeBots("").isEmpty())
        assertTrue(decodeBots("non json").isEmpty())
        assertTrue(decodeBots("""[{"title":"senza id"}]""").isEmpty())
    }
}
