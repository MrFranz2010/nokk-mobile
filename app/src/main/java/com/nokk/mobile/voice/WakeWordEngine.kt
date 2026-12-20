package com.nokk.mobile.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ascolta il microfono in sottofondo con Vosk (modello italiano sul telefono)
 * e chiama [onWake] quando sente "hey nokk". Nessuna rete.
 */
class WakeWordEngine(
    private val modelDir: File,
    private val onWake: () -> Unit,
) {
    private val running = AtomicBoolean(false)
    private var thread: Thread? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        thread = Thread({ loop() }, "nokk-wake").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running.set(false)
    }

    @SuppressLint("MissingPermission")
    private fun loop() {
        var model: Model? = null
        var recognizer: Recognizer? = null
        var record: AudioRecord? = null
        try {
            model = Model(modelDir.absolutePath)
            recognizer = Recognizer(model, SAMPLE_RATE.toFloat())
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val bufferSize = maxOf(minBuffer, 3200 * 2 * 2)
            record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) return
            record.startRecording()
            val buffer = ShortArray(3200)
            while (running.get()) {
                val read = record.read(buffer, 0, buffer.size)
                if (read <= 0) continue
                val matched = if (recognizer.acceptWaveForm(buffer, read)) {
                    val text = runCatching {
                        JSONObject(recognizer.result).optString("text")
                    }.getOrDefault("")
                    matchesWakeWord(text)
                } else {
                    val partial = runCatching {
                        JSONObject(recognizer.partialResult).optString("partial")
                    }.getOrDefault("")
                    matchesWakeWord(partial)
                }
                if (matched) {
                    running.set(false)
                    onWake()
                    break
                }
            }
        } catch (_: Throwable) {
            // Microfono occupato, permesso mancante o modello rovinato: nessun crash.
        } finally {
            runCatching { record?.stop() }
            runCatching { record?.release() }
            runCatching { recognizer?.close() }
            runCatching { model?.close() }
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16000
    }
}
