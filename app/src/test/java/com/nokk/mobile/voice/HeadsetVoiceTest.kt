package com.nokk.mobile.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadsetVoiceTest {
    private fun inputs(
        settingOn: Boolean = true,
        route: AudioRoute = AudioRoute.BLUETOOTH,
        phoneMode: Boolean = false,
        ready: Boolean = true,
        skiActive: Boolean = false,
    ) = HeadsetInputs(settingOn = settingOn, route = route, phoneMode = phoneMode, ready = ready, skiActive = skiActive)

    @Test
    fun senzaCuffieAscoltoSpento() {
        val gate = HeadsetGate()
        assertFalse(gate.listening)
        assertFalse(gate.update(inputs(route = AudioRoute.NONE)))
        assertFalse(gate.listening)
    }

    @Test
    fun cuffieBluetoothOConFiloAccendonoAscolto() {
        val gate = HeadsetGate()
        assertTrue(gate.update(inputs(route = AudioRoute.BLUETOOTH)))
        assertTrue(gate.listening)
        // Stessi ingressi: nessun nuovo avvio.
        assertFalse(gate.update(inputs(route = AudioRoute.BLUETOOTH)))
        assertTrue(gate.listening)
        // Si passa al filo: l'ascolto resta acceso, non cambia nulla.
        assertFalse(gate.update(inputs(route = AudioRoute.WIRED)))
        assertTrue(gate.listening)
    }

    @Test
    fun scollegareLeCuffieFermaAscoltoERicollegarleLoRiaccende() {
        val gate = HeadsetGate()
        assertTrue(gate.update(inputs(route = AudioRoute.WIRED)))
        assertTrue(gate.update(inputs(route = AudioRoute.NONE)))
        assertFalse(gate.listening)
        assertTrue(gate.update(inputs(route = AudioRoute.BLUETOOTH)))
        assertTrue(gate.listening)
    }

    @Test
    fun interruttoreSpentoFermaSubitoEConCuffieRestaSpento() {
        val gate = HeadsetGate()
        assertTrue(gate.update(inputs()))
        assertTrue(gate.update(inputs(settingOn = false)))
        assertFalse(gate.listening)
        // Cuffie collegate ma interruttore spento: l'ascolto non riparte.
        assertFalse(gate.update(inputs(settingOn = false, route = AudioRoute.WIRED)))
        assertFalse(gate.listening)
        // Riaccendendo l'interruttore con le cuffie ancora collegate riparte.
        assertTrue(gate.update(inputs(settingOn = true, route = AudioRoute.WIRED)))
        assertTrue(gate.listening)
    }

    @Test
    fun senzaModelloOPermessoNonParte() {
        val gate = HeadsetGate()
        assertFalse(gate.update(inputs(ready = false)))
        assertFalse(gate.listening)
        assertTrue(gate.update(inputs(ready = true)))
        assertTrue(gate.listening)
        // La sessione scade: l'ascolto si ferma.
        assertTrue(gate.update(inputs(ready = false)))
        assertFalse(gate.listening)
    }

    @Test
    fun duranteLoSciLAscoltoConLeCuffieSiFermaEPoiRiparte() {
        val gate = HeadsetGate()
        assertTrue(gate.update(inputs()))
        assertTrue(gate.listening)
        assertTrue(gate.update(inputs(skiActive = true)))
        assertFalse(gate.listening)
        // Cuffie scollegate durante lo Sci: a fine Sci non riparte.
        assertFalse(gate.update(inputs(skiActive = true, route = AudioRoute.NONE)))
        assertFalse(gate.update(inputs(skiActive = false, route = AudioRoute.NONE)))
        assertFalse(gate.listening)
        // Cuffie collegate durante lo Sci e ancora presenti a fine Sci: riparte da solo.
        assertFalse(gate.update(inputs(skiActive = true, route = AudioRoute.WIRED)))
        assertFalse(gate.listening)
        assertTrue(gate.update(inputs(skiActive = false, route = AudioRoute.WIRED)))
        assertTrue(gate.listening)
    }

    @Test
    fun classificaLeUsciteAudio() {
        assertEquals(AudioRoute.NONE, routeFor(wired = false, bluetooth = false))
        assertEquals(AudioRoute.WIRED, routeFor(wired = true, bluetooth = false))
        assertEquals(AudioRoute.BLUETOOTH, routeFor(wired = false, bluetooth = true))
        assertEquals(AudioRoute.BLUETOOTH, routeFor(wired = true, bluetooth = true))
        assertTrue(inputs(route = AudioRoute.WIRED).hasHeadphones)
        assertTrue(inputs(route = AudioRoute.BLUETOOTH).hasHeadphones)
        assertFalse(inputs(route = AudioRoute.NONE).hasHeadphones)
    }

    @Test
    fun testoDellaNotificaDiceCosaStaSuccedendo() {
        val listening = inputs()
        assertTrue(headsetStatusText(listening, VoiceState.WAKE_LISTENING).contains("In ascolto con le cuffie"))
        assertTrue(headsetStatusText(listening, VoiceState.COMMAND_LISTENING).contains("Ti ascolto"))
        assertTrue(headsetStatusText(listening, VoiceState.WAITING_REPLY).contains("Sto pensando"))
        assertTrue(headsetStatusText(listening, VoiceState.SPEAKING).contains("Ti rispondo"))
        assertTrue(
            headsetStatusText(inputs(route = AudioRoute.NONE), VoiceState.OFF).contains("Collega le cuffie"),
        )
        assertTrue(
            headsetStatusText(inputs(skiActive = true), VoiceState.OFF).contains("Sci"),
        )
        assertTrue(
            headsetStatusText(inputs(ready = false), VoiceState.OFF).contains("modello voce"),
        )
        assertTrue(
            headsetStatusText(inputs(settingOn = false), VoiceState.OFF).contains("Spento"),
        )
    }

    @Test
    fun senzaCuffieMaPhoneModeAccesoAscoltaDalTelefono() {
        val gate = HeadsetGate()
        assertTrue(gate.update(inputs(route = AudioRoute.NONE, phoneMode = true)))
        assertTrue(gate.listening)
        // resta acceso finché phoneMode è acceso
        assertFalse(gate.update(inputs(route = AudioRoute.NONE, phoneMode = true)))
        assertTrue(gate.listening)
    }

    @Test
    fun senzaCuffieEPhoneModeSpentoNonAscolta() {
        val gate = HeadsetGate()
        assertFalse(gate.update(inputs(route = AudioRoute.NONE, phoneMode = false)))
        assertFalse(gate.listening)
    }
}
