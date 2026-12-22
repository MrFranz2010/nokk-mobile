package com.nokk.mobile.voice

/** Uscita audio in uso: serve sapere solo se ci sono cuffie collegate. */
enum class AudioRoute { NONE, WIRED, BLUETOOTH }

/** Classifica le uscite trovate: Bluetooth ha la precedenza, poi il filo. */
fun routeFor(wired: Boolean, bluetooth: Boolean): AudioRoute = when {
    bluetooth -> AudioRoute.BLUETOOTH
    wired -> AudioRoute.WIRED
    else -> AudioRoute.NONE
}

/** Ingressi che decidono se l'ascolto con le cuffie deve essere attivo. */
data class HeadsetInputs(
    val settingOn: Boolean = true,
    val route: AudioRoute = AudioRoute.NONE,
    /** Ascolto con il microfono del telefono anche senza cuffie. */
    val phoneMode: Boolean = false,
    /** Modello Vosk presente, permesso microfono concesso, sessione attiva. */
    val ready: Boolean = false,
    /** Lo Sci sta registrando: la voce la gestisce il servizio dello Sci. */
    val skiActive: Boolean = false,
) {
    val hasHeadphones: Boolean get() = route != AudioRoute.NONE

    /** L'ascolto parte con cuffie, oppure col telefono se phoneMode è acceso. */
    val shouldListen: Boolean get() = settingOn && (hasHeadphones || phoneMode) && ready && !skiActive
}

/**
 * Stato dell'ascolto con le cuffie: cambia solo quando cambia [HeadsetInputs.shouldListen].
 * La logica pura sta qui, così si prova con eventi finti nei test unitari.
 */
class HeadsetGate {
    var inputs: HeadsetInputs = HeadsetInputs()
        private set
    var listening: Boolean = false
        private set

    /** Aggiorna gli ingressi; vero se l'ascolto è partito o si è fermato. */
    fun update(next: HeadsetInputs = inputs): Boolean {
        inputs = next
        val want = next.shouldListen
        if (want == listening) return false
        listening = want
        return true
    }
}

/** Testo breve della notifica fissa dell'ascolto con le cuffie. */
fun headsetStatusText(inputs: HeadsetInputs, voiceState: VoiceState): String = when {
    !inputs.settingOn -> "Spento nelle Impostazioni."
    !inputs.ready -> "Apri NOKK e completa modello voce e permesso microfono."
    inputs.skiActive -> "Lo Sci sta usando la voce: riprende a fine registrazione."
    !inputs.hasHeadphones && !inputs.phoneMode -> "Collega le cuffie per usare «hey nokk» oppure accendi «Ascolta anche senza cuffie»."
    !inputs.hasHeadphones && inputs.phoneMode ->
        when (voiceState) {
            VoiceState.COMMAND_LISTENING -> "Ti ascolto… fai la domanda."
            VoiceState.WAITING_REPLY -> "Sto pensando alla risposta…"
            VoiceState.SPEAKING -> "Ti rispondo dal telefono."
            else -> "In ascolto col microfono del telefono: di' «hey nokk» e fai la domanda."
        }
    voiceState == VoiceState.COMMAND_LISTENING -> "Ti ascolto… fai la domanda."
    voiceState == VoiceState.WAITING_REPLY -> "Sto pensando alla risposta…"
    voiceState == VoiceState.SPEAKING -> if (inputs.hasHeadphones) "Ti rispondo nelle cuffie." else "Ti rispondo dal telefono."
    else -> if (inputs.hasHeadphones) "In ascolto con le cuffie: di' «hey nokk» e fai la domanda." else "In ascolto col microfono del telefono: di' «hey nokk» e fai la domanda."
}
