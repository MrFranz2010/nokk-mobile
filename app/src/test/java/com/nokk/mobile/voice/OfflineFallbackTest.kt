package com.nokk.mobile.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineFallbackTest {
    @Test
    fun errore530AttivaFallback() {
        assertTrue(isNetworkOrServerError("Richiesta non riuscita (codice 530)."))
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