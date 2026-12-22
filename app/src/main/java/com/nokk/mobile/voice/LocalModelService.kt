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
        const val EXTRA_QUESTION = "q"
        const val EXTRA_INTENT = "intent"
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
                else -> false
            }
        }
    }

    private fun modelFile(): File {
        val dir = File(filesDir, "local_model")
        return File(dir, "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task")
    }

    private fun classify(question: String): LocalIntent? {
        if (engine == null) {
            val file = modelFile()
            val created = MediaPipeLocalModelEngine(this, file)
            engine = if (created.isAvailable()) created else {
                created.close()
                null
            }
        }
        return engine?.classify(question)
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
