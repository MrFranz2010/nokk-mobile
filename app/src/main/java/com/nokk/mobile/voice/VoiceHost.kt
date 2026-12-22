package com.nokk.mobile.voice

import android.content.Context
import com.nokk.mobile.NokkApplication

/**
 * Componente condiviso della voce in cuffia: monta [VoiceSession] con i
 * collegamenti comuni (preferenze, dati sci, chat). Lo usano sia la
 * registrazione Sci sia l'ascolto con le cuffie: la logica resta una sola.
 */
class VoiceHost(
    context: Context,
    private val onState: (VoiceState) -> Unit,
) {
    private val appContext = context.applicationContext
    private var session: VoiceSession? = null

    /**
     * Avvia la sessione vocale. [wakeRequested] dice se la parola "hey nokk"
     * deve essere in ascolto; [useMediaButton] decide se il tasto play/pausa
     * delle cuffie avvia la domanda (nello Sci sì, con la musica no).
     */
    fun start(wakeRequested: Boolean, useMediaButton: Boolean = true) {
        stop()
        val app = appContext as? NokkApplication ?: return
        val created = VoiceSession(
            context = appContext,
            skiStore = app.skiStore,
            onAsk = { question, callback ->
                val handler = app.voiceAsk
                if (handler != null) handler(question, callback) else callback(null)
            },
            onState = onState,
            useMediaButton = useMediaButton,
            earconEnabled = app.prefs.wakeWordSound,
        )
        session = created
        created.start(wakeRequested)
    }

    /** Pulsante "Ascolta" della notifica o tasto delle cuffie. */
    fun trigger() {
        session?.trigger()
    }

    fun stop() {
        runCatching { session?.stop() }
        session = null
    }
}
