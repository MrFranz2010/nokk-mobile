package com.nokk.mobile.voice

import com.nokk.mobile.ski.SkiCalc
import com.nokk.mobile.ski.SkiOuting
import java.time.LocalDate

/** Stato della voce in cuffia durante la registrazione Sci. */
enum class VoiceState {
    /** Nessun ascolto: voce spenta o parola di attivazione non disponibile. */
    OFF,

    /** In ascolto della parola di attivazione "hey nokk". */
    WAKE_LISTENING,

    /** La domanda di Franz viene ascoltata dal microfono (cuffie se presenti). */
    COMMAND_LISTENING,

    /** Domanda inviata a NOKK, in attesa della risposta. */
    WAITING_REPLY,

    /** NOKK sta leggendo la risposta ad alta voce. */
    SPEAKING,
}

/** Azioni verso l'esterno (motore vocale, TTS, chat). I test usano un finto. */
interface VoiceEffects {
    fun startWakeListening()
    fun stopWakeListening()
    fun startCommandListening()
    fun stopCommandListening()
    fun ask(question: String)
    fun speak(spoken: String)
    fun stopSpeaking()
    /** Breve suono di conferma quando parte l'ascolto della domanda. */
    fun playEarcon()
}

/** Comandi verso il lettore musicale di un'altra app. */
interface MusicActions {
    fun isMusicActive(): Boolean
    fun pauseMedia()
    fun playMedia()
    fun requestTransientDuck()
    fun releaseTransientDuck()
}

/**
 * Mette in pausa la musica quando parte l'ascolto e la fa ripartire dopo la
 * risposta. Se la pausa non funziona, abbassa temporaneamente il volume con
 * il focus audio. Non cambia mai il volume di sistema in modo permanente.
 */
class MusicGate(private val actions: MusicActions) {
    var paused = false
        private set
    var ducked = false
        private set

    /** Mette in pausa la musica se sta suonando. Vero se è stata messa in pausa. */
    fun silence(): Boolean {
        if (paused || ducked) return false
        if (!actions.isMusicActive()) return false
        actions.pauseMedia()
        paused = true
        return true
    }

    /** Dopo la pausa: se la musica suona ancora, chiede il focus temporaneo. */
    fun onStillPlayingAfterPause(stillActive: Boolean): Boolean {
        if (paused && !ducked && stillActive) {
            actions.requestTransientDuck()
            ducked = true
            return true
        }
        return false
    }

    /** Rimanda play e rilascia il focus temporaneo, se erano stati usati. */
    fun restore() {
        if (paused) actions.playMedia()
        if (ducked) actions.releaseTransientDuck()
        paused = false
        ducked = false
    }
}

/**
 * Macchina a stati della voce in cuffia:
 * attesa parola -> ascolto domanda -> attesa risposta -> risposta -> attesa parola.
 * La parola di attivazione resta spenta durante ascolto e risposta.
 */
class VoiceAssistant(
    private val effects: VoiceEffects,
    private val music: MusicGate,
    private val onState: (VoiceState) -> Unit = {},
    /** Vero se va suonato il breve earcon di conferma all'inizio dell'ascolto. */
    var earconEnabled: Boolean = true,
) {
    var wakeEnabled: Boolean = false
        private set
    var state: VoiceState = VoiceState.OFF
        private set

    private fun setState(next: VoiceState) {
        if (state == next) return
        state = next
        onState(next)
    }

    /** Chiamato quando parte la registrazione Sci. */
    fun start(wakeEnabled: Boolean) {
        this.wakeEnabled = wakeEnabled
        if (wakeEnabled) {
            setState(VoiceState.WAKE_LISTENING)
            effects.startWakeListening()
        } else {
            setState(VoiceState.OFF)
        }
    }

    /** Chiamato quando la registrazione Sci finisce. */
    fun stop() {
        effects.stopWakeListening()
        effects.stopCommandListening()
        effects.stopSpeaking()
        music.restore()
        setState(VoiceState.OFF)
    }

    /** La parola "hey nokk" è stata riconosciuta. */
    fun onWakeWord() {
        if (state != VoiceState.WAKE_LISTENING) return
        beginCommand()
    }

    /** Tasto play/pausa delle cuffie o azione "Ascolta" della notifica. */
    fun onManualTrigger() {
        if (state == VoiceState.WAKE_LISTENING || state == VoiceState.OFF) beginCommand()
    }

    private fun beginCommand() {
        effects.stopWakeListening()
        music.silence()
        setState(VoiceState.COMMAND_LISTENING)
        // Breve suono di conferma, prima che parta l'ascolto vero e proprio,
        // così Franz sa che NOKK lo sta ascoltando. Non copre la domanda.
        if (earconEnabled) effects.playEarcon()
        effects.startCommandListening()
    }

    /** Testo riconosciuto dal riconoscimento vocale di Android (vuoto = niente). */
    fun onCommandResult(text: String) {
        if (state != VoiceState.COMMAND_LISTENING) return
        effects.stopCommandListening()
        val clean = text.trim()
        if (clean.isEmpty()) {
            backToWake()
            return
        }
        setState(VoiceState.WAITING_REPLY)
        effects.ask(clean)
    }

    /** La risposta di NOKK è pronta: si legge ad alta voce. */
    fun onReply(spoken: String) {
        if (state != VoiceState.WAITING_REPLY) return
        setState(VoiceState.SPEAKING)
        effects.speak(spoken)
    }

    /** La sintesi vocale ha finito: la musica riparte e la parola torna in ascolto. */
    fun onSpeakFinished() {
        if (state != VoiceState.SPEAKING) return
        backToWake()
    }

    /** La chat non ha risposto (rete o sessione): si torna in attesa. */
    fun onAskFailed() {
        if (state != VoiceState.WAITING_REPLY) return
        backToWake()
    }

    /** Errore durante ascolto o risposta. */
    fun onError() {
        when (state) {
            VoiceState.COMMAND_LISTENING -> effects.stopCommandListening()
            VoiceState.SPEAKING -> effects.stopSpeaking()
            else -> return
        }
        backToWake()
    }

    /** Controllo dopo la pausa: se la musica suona ancora, si abbassa il volume. */
    fun onMusicPauseCheck(stillActive: Boolean): Boolean = music.onStillPlayingAfterPause(stillActive)

    private fun backToWake() {
        music.restore()
        if (wakeEnabled) {
            setState(VoiceState.WAKE_LISTENING)
            effects.startWakeListening()
        } else {
            setState(VoiceState.OFF)
        }
    }
}

private val WakePattern = Regex("\\b(?:nok+|nokk+e|nok+e|noc+|nock+|noch+e?)\\b")

/**
 * Riconoscimento più flessibile per i risultati concatenati di Vosk, in cui
 * la parola può arrivare senza spazi ("heynokk"). Non deve accettare parole
 * più lunghe come "nokia".
 */
private val WakeFallback = Regex("nok{1,2}(?![a-zàèéìòù])|noc(?!k?[a-zàèéìòù])|nock(?![a-zàèéìòù])|noch(?![a-zàèéìòù])")

/**
 * Riconosce la parola "hey nokk" nel testo del motore offline. Il modello
 * piccolo italiano può scriverla in modi diversi ("hey nok", "ehi noc",
 * "nokk"): basta un token che assomigli a "nok/noc".
 */
/**
 * Riduce i falsi avvii: la parola deve comparire in due risultati parziali
 * consecutivi oppure in un risultato finale. Così un singolo frammento
 * instabile (vento, musica) non fa partire l'ascolto.
 */
class WakeWordDetector(private val requiredStreak: Int = 2) {
    private var streak = 0

    fun onPartial(text: String): Boolean {
        if (matchesWakeWord(text)) {
            streak++
            if (streak >= requiredStreak) {
                reset()
                return true
            }
        } else {
            streak = 0
        }
        return false
    }

    fun onFinal(text: String): Boolean {
        val matched = matchesWakeWord(text)
        reset()
        return matched
    }

    fun reset() {
        streak = 0
    }
}

fun matchesWakeWord(text: String): Boolean {
    val clean = text.lowercase()
        .replace(Regex("[^a-zàèéìòù\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    if (clean.isEmpty()) return false
    if (WakePattern.containsMatchIn(clean)) return true
    // Risultati concatenati di Vosk senza spazi: accetta solo se la parola
    // non è parte di una parola più lunga (es. "nokia" resta esclusa).
    val joined = clean.replace(" ", "")
    return WakeFallback.containsMatchIn(joined)
}

/** Toglie simboli markdown e link: il testo deve suonare naturale. */
fun cleanForSpeech(text: String): String = text
    .replace(Regex("```[\\s\\S]*?```"), " ")
    .replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
    .replace(Regex("https?://\\S+"), " ")
    .replace(Regex("[*_#`>|~]"), " ")
    .replace(Regex("^\\s*[-•]\\s*", RegexOption.MULTILINE), " ")
    .replace(Regex("\\s+"), " ")
    .trim()

/** Lunghezza massima di una risposta letta per intero. */
const val SPOKEN_FULL_LIMIT = 220

/** Riassunto brevissimo dei dati sci di oggi, adatto alla voce. */
fun spokenSkiSummary(outings: List<SkiOuting>, today: LocalDate = LocalDate.now()): String {
    val todayOutings = outings.filter { it.dateKey == today.toString() }
    if (todayOutings.isEmpty()) return ""
    val stats = SkiCalc.aggregate(todayOutings)
    return "Dati sci di oggi: ${SkiCalc.formatKm(stats.distanceM)} chilometri, " +
        "dislivello in discesa ${SkiCalc.formatMeters(stats.descentM)} metri, " +
        "velocità massima ${SkiCalc.formatKmh(stats.maxSpeedMps)} chilometri orari."
}

/**
 * Testo da leggere ad alta voce. Se la risposta è lunga, legge l'inizio e un
 * riassunto breve dei dati sci; il testo intero resta nella chat.
 */
fun speakableReply(reply: String, skiSummary: String = ""): String {
    val clean = cleanForSpeech(reply)
    if (clean.isEmpty()) return "Fatto."
    if (clean.length <= SPOKEN_FULL_LIMIT) return clean
    val firstSentence = clean.split(Regex("(?<=[.!?])\\s+")).firstOrNull().orEmpty().trim()
    val opening = when {
        firstSentence.isEmpty() -> ""
        firstSentence.length <= 160 -> firstSentence
        else -> firstSentence.take(160).substringBeforeLast(' ').trimEnd(',', ';', ':') + "."
    }
    val parts = ArrayList<String>()
    if (opening.isNotBlank()) parts.add(opening)
    if (skiSummary.isNotBlank()) parts.add(skiSummary)
    parts.add("Il testo completo è nella chat.")
    return parts.joinToString(" ")
}
