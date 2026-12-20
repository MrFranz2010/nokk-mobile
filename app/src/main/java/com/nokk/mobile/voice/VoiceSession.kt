package com.nokk.mobile.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.KeyEvent
import android.media.session.MediaSession
import androidx.core.content.ContextCompat
import com.nokk.mobile.data.NokkPrefs
import com.nokk.mobile.data.SkiStore
import java.util.Locale

/**
 * Voce in cuffia durante la registrazione Sci: parola "hey nokk" con Vosk
 * offline, domanda con il riconoscimento vocale di Android, pausa e ripresa
 * della musica, risposta con la sintesi vocale italiana.
 */
class VoiceSession(
    private val context: Context,
    private val prefs: NokkPrefs,
    private val skiStore: SkiStore,
    private val onAsk: (String, (String?) -> Unit) -> Unit,
    private val onState: (VoiceState) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var started = false
    private var voice: VoiceAssistant? = null
    private var wake: WakeWordEngine? = null
    private var commandRecognizer: SpeechRecognizer? = null
    private var commandTimeout: Runnable? = null
    private var commandActive = false
    private var mediaSession: MediaSession? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null
    private var currentUtteranceId = ""
    private var utteranceCounter = 0
    private var speakingActive = false
    private var hasTtsFocus = false

    private val ttsFocusRequest: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(ttsAttributes())
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { }
            .build()
    }

    private val duckFocusRequest: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(ttsAttributes())
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { }
            .build()
    }

    private fun ttsAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val musicActions = object : MusicActions {
        override fun isMusicActive(): Boolean = runCatching { audioManager.isMusicActive }.getOrDefault(false)

        override fun pauseMedia() = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)

        override fun playMedia() = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)

        override fun requestTransientDuck() {
            runCatching { audioManager.requestAudioFocus(duckFocusRequest) }
        }

        override fun releaseTransientDuck() {
            runCatching { audioManager.abandonAudioFocusRequest(duckFocusRequest) }
        }
    }

    private val musicGate = MusicGate(musicActions)

    fun start() {
        if (started) return
        started = true
        voice = VoiceAssistant(
            effects = object : VoiceEffects {
                override fun startWakeListening() {
                    mainHandler.post { startWakeNow() }
                }

                override fun stopWakeListening() {
                    mainHandler.post { stopWakeNow() }
                }

                override fun startCommandListening() {
                    mainHandler.post { startCommandNow() }
                }

                override fun stopCommandListening() {
                    mainHandler.post { stopCommandNow() }
                }

                override fun ask(question: String) {
                    mainHandler.post {
                        onAsk(question) { reply ->
                            mainHandler.post {
                                val assistant = voice ?: return@post
                                if (!started) return@post
                                if (reply == null) {
                                    assistant.onAskFailed()
                                } else {
                                    val summary = spokenSkiSummary(skiStore.load())
                                    assistant.onReply(speakableReply(reply, summary))
                                }
                            }
                        }
                    }
                }

                override fun speak(spoken: String) {
                    mainHandler.post { speakNow(spoken) }
                }

                override fun stopSpeaking() {
                    mainHandler.post { stopTtsNow() }
                }
            },
            music = musicGate,
            onState = onState,
        )
        initTts()
        activateMediaSession()
        val wakeAvailable = prefs.voiceAssistant &&
            VoskModel.isInstalled(context) &&
            hasPermission(Manifest.permission.RECORD_AUDIO)
        voice?.start(wakeAvailable)
    }

    fun stop() {
        if (!started) return
        started = false
        voice?.stop()
        voice = null
        mainHandler.removeCallbacksAndMessages(null)
        stopWakeNow()
        stopCommandNow()
        stopTtsNow()
        releaseMediaSession()
        restoreAudioRoute()
        abandonTtsFocus()
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
    }

    /** Tasto play/pausa delle cuffie o azione "Ascolta" della notifica. */
    fun trigger() {
        mainHandler.post {
            val assistant = voice ?: return@post
            if (!started) return@post
            assistant.onManualTrigger()
            scheduleMusicCheck()
        }
    }

    private fun scheduleMusicCheck() {
        mainHandler.postDelayed({
            val assistant = voice ?: return@postDelayed
            if (!started) return@postDelayed
            assistant.onMusicPauseCheck(musicActions.isMusicActive())
        }, 600L)
    }

    // --- Parola di attivazione (Vosk offline) ---

    private fun startWakeNow() {
        stopWakeNow()
        val engine = WakeWordEngine(VoskModel.modelDir(context)) {
            mainHandler.post {
                val assistant = voice ?: return@post
                if (!started) return@post
                assistant.onWakeWord()
                scheduleMusicCheck()
            }
        }
        wake = engine
        engine.start()
    }

    private fun stopWakeNow() {
        runCatching { wake?.stop() }
        wake = null
    }

    // --- Domanda (riconoscimento vocale di Android) ---

    @SuppressLint("MissingPermission")
    private fun startCommandNow() {
        stopRecognizerOnly()
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            voice?.onCommandResult("")
            return
        }
        routeToHeadsetMic()
        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (recognizer == null) {
            restoreAudioRoute()
            voice?.onCommandResult("")
            return
        }
        commandRecognizer = recognizer
        commandActive = true
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                mainHandler.post { finishCommand("") }
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                mainHandler.post { finishCommand(text) }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "it-IT")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        val timeout = Runnable { finishCommand("") }
        commandTimeout = timeout
        mainHandler.postDelayed(timeout, COMMAND_TIMEOUT_MS)
        runCatching { recognizer.startListening(intent) }.onFailure { finishCommand("") }
    }

    private fun finishCommand(text: String) {
        if (!commandActive) return
        stopCommandNow()
        voice?.onCommandResult(text)
    }

    private fun stopCommandNow() {
        commandActive = false
        commandTimeout?.let { mainHandler.removeCallbacks(it) }
        commandTimeout = null
        stopRecognizerOnly()
        if (started) restoreAudioRoute()
    }

    private fun stopRecognizerOnly() {
        runCatching {
            commandRecognizer?.stopListening()
            commandRecognizer?.cancel()
            commandRecognizer?.destroy()
        }
        commandRecognizer = null
    }

    // --- Sintesi vocale (TTS italiano) ---

    private fun initTts() {
        if (tts != null) return
        val engine = TextToSpeech(context) { status ->
            mainHandler.post { onTtsInit(status) }
        }
        tts = engine
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                mainHandler.post { finishSpeech(utteranceId) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { finishSpeech(utteranceId) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post { finishSpeech(utteranceId) }
            }
        })
    }

    private fun onTtsInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            val hadPending = pendingSpeech != null
            pendingSpeech = null
            if (hadPending && started) voice?.onSpeakFinished()
            return
        }
        val language = engine.setLanguage(Locale.ITALIAN)
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.getDefault())
        }
        engine.setSpeechRate(0.95f)
        engine.setPitch(1.0f)
        engine.setAudioAttributes(ttsAttributes())
        ttsReady = true
        val pending = pendingSpeech
        if (pending != null) {
            pendingSpeech = null
            startSpeakNow(pending)
        }
    }

    private fun speakNow(spoken: String) {
        speakingActive = true
        utteranceCounter++
        currentUtteranceId = "nokk-$utteranceCounter"
        if (!ttsReady) {
            pendingSpeech = spoken
            initTts()
            return
        }
        startSpeakNow(spoken)
    }

    private fun startSpeakNow(spoken: String) {
        val engine = tts
        if (engine == null) {
            speakingActive = false
            voice?.onSpeakFinished()
            return
        }
        abandonTtsFocus()
        requestTtsFocus()
        val utteranceId = currentUtteranceId
        val result = runCatching {
            engine.speak(spoken, TextToSpeech.QUEUE_FLUSH, Bundle(), utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        if (result == TextToSpeech.ERROR) finishSpeech(utteranceId)
    }

    private fun finishSpeech(utteranceId: String?) {
        if (!speakingActive) return
        if (utteranceId != null && utteranceId != currentUtteranceId) return
        speakingActive = false
        abandonTtsFocus()
        if (started) voice?.onSpeakFinished()
    }

    private fun stopTtsNow() {
        pendingSpeech = null
        speakingActive = false
        currentUtteranceId = ""
        runCatching { tts?.stop() }
        abandonTtsFocus()
    }

    private fun requestTtsFocus() {
        if (hasTtsFocus) return
        runCatching {
            if (audioManager.requestAudioFocus(ttsFocusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                hasTtsFocus = true
            }
        }
    }

    private fun abandonTtsFocus() {
        if (!hasTtsFocus) return
        runCatching { audioManager.abandonAudioFocusRequest(ttsFocusRequest) }
        hasTtsFocus = false
    }

    // --- Tasto cuffie e instradamento audio ---

    private fun activateMediaSession() {
        if (mediaSession != null) return
        val session = MediaSession(context, "NokkVoice")
        session.setCallback(object : MediaSession.Callback() {
            override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                val event = mediaKeyEvent(mediaButtonIntent)
                if (event != null && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    when (event.keyCode) {
                        KeyEvent.KEYCODE_HEADSETHOOK,
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_PLAY,
                        -> {
                            trigger()
                            return true
                        }
                    }
                }
                return super.onMediaButtonEvent(mediaButtonIntent)
            }
        }, mainHandler)
        session.isActive = true
        mediaSession = session
    }

    private fun mediaKeyEvent(intent: Intent): KeyEvent? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
    }.getOrNull()

    private fun releaseMediaSession() {
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
    }

    private fun dispatchMediaKey(keyCode: Int) {
        runCatching {
            val now = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }

    /** Manda microfono e audio verso le cuffie Bluetooth (SCO) se ci sono. */
    @SuppressLint("MissingPermission")
    private fun routeToHeadsetMic() {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val sco = audioManager.availableCommunicationDevices
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                if (sco != null) audioManager.setCommunicationDevice(sco)
            } else {
                if (audioManager.isBluetoothScoAvailableOffCall) {
                    @Suppress("DEPRECATION")
                    audioManager.startBluetoothSco()
                    @Suppress("DEPRECATION")
                    audioManager.isBluetoothScoOn = true
                }
            }
        }
    }

    /** Torna ad audio normale (musica e altoparlante). */
    private fun restoreAudioRoute() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.stopBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = false
            }
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val COMMAND_TIMEOUT_MS = 8_000L
    }
}
