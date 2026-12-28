package com.nokk.mobile.voice

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import java.io.File

/**
 * Servizio che gira in un processo Android separato (`:llm`) per isolare il
 * motore locale. Se MediaPipe LLM Inference va in crash nativo, muore solo
 * questo processo e l'app principale resta aperta.
 */
class LocalModelService : Service() {
    companion object {
        const val MSG_CLASSIFY = 1
        const val MSG_RESULT = 2
        const val MSG_GENERATE = 3
        const val MSG_TEXT = 4
        const val EXTRA_QUESTION = "q"
        const val EXTRA_INTENT = "intent"
        const val EXTRA_TEXT = "text"
        const val EXTRA_RAW = "raw"
    }

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private var engine: LocalModelEngine? = null

    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("nokk-llm").apply { start() }
        handler = Handler(thread.looper) { message ->
            when (message.what) {
                MSG_CLASSIFY -> {
                    val question = message.data?.getString(EXTRA_QUESTION).orEmpty()
                    val replyTo = message.replyTo
                    val intent = classify(question)
                    val result = Message.obtain(null, MSG_RESULT).apply {
                        data = Bundle().apply {
                            putInt(EXTRA_INTENT, intent?.ordinal ?: -1)
                        }
                    }
                    try {
                        replyTo?.send(result)
                    } catch (_: Throwable) {
                    }
                    true
                }
                MSG_GENERATE -> {
                    val question = message.data?.getString(EXTRA_QUESTION).orEmpty()
                    val raw = message.data?.getBoolean(EXTRA_RAW, false) ?: false
                    val replyTo = message.replyTo
                    val text = generate(question, raw)
                    val result = Message.obtain(null, MSG_TEXT).apply {
                        data = Bundle().apply {
                            putString(EXTRA_TEXT, text)
                        }
                    }
                    try {
                        replyTo?.send(result)
                    } catch (_: Throwable) {
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun modelFile(): File {
        val dir = File(filesDir, "local_model")
        return File(dir, com.nokk.mobile.voice.LocalModelManager.MODEL_NAME)
    }

    private fun ensureEngine(): LocalModelEngine? {
        val current = engine
        if (current != null && current.isAvailable()) return current
        runCatching { current?.close() }
        engine = null
        val file = modelFile()
        val created = MediaPipeLocalModelEngine(this, file)
        engine = if (created.isAvailable()) created else {
            created.close()
            null
        }
        return engine
    }

    private fun classify(question: String): LocalIntent? {
        val eng = ensureEngine() ?: return null
        val first = eng.classify(question)
        if (first != null) return first
        // Ricarica il motore e riprova una volta.
        runCatching { eng.close() }
        engine = null
        val reloaded = ensureEngine() ?: return null
        return reloaded.classify(question)
    }

    private fun generate(question: String, raw: Boolean = false): String? {
        val eng = ensureEngine() ?: return null
        val first = if (raw) eng.generateRaw(question) else eng.generate(question)
        if (!first.isNullOrBlank()) return first
        // Ricarica il motore e riprova una volta.
        runCatching { eng.close() }
        engine = null
        val reloaded = ensureEngine() ?: return null
        return if (raw) reloaded.generateRaw(question) else reloaded.generate(question)
    }

    override fun onBind(intent: Intent?): IBinder {
        return Messenger(handler).binder
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { engine?.close() }
        engine = null
        if (::thread.isInitialized) thread.quitSafely()
    }
}
