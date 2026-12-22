package com.nokk.mobile.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineFallbackTest {
    @Test
    fun errore530ConCorpoHtmlAttivaFallback() {
        // Cosi' arriva dal client quando Cloudflare risponde 530 con pagina HTML.
        assertTrue(isNetworkOrServerError("Richiesta non riuscita (codice 530)."))
        val reply = com.nokk.mobile.voice.OfflineVoiceAnswer.answer(
            "Che ore sono",
            emptyList(),
            System.currentTimeMillis(),
        )
        assertNotNull(reply)
        assertTrue(reply!!.startsWith("Sono le"))
    }

    @Test
    fun erroreReteAttivaFallback() {
        assertTrue(isNetworkOrServerError("Server non raggiungibile: controlla la rete."))
    }

    @Test
    fun erroreAltroNonAttiva() {
        assertFalse(isNetworkOrServerError("Accesso negato."))
    }
}