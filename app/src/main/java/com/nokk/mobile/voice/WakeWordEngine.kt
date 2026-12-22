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
 *
 * Per ridurre i falsi avvii da vento, rumore e musica: la parola viene cercata
 * solo nei risultati finali oppure in due risultati parziali consecutivi
 * ([WakeWordDetector]); i buffer troppo silenziosi vengono ignorati.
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
            recognizer = createRecognizer(model)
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
            val detector = WakeWordDetector()
            while (running.get()) {
                val read = record.read(buffer, 0, buffer.size)
                if (read <= 0) {
                    if (read == AudioRecord.ERROR_INVALID_OPERATION ||
                        read == AudioRecord.ERROR_BAD_VALUE
                    ) {
                        break
                    }
                    Thread.sleep(10)
                    continue
                }
                // Ignora i buffer troppo silenziosi: vento e rumore di fondo
                // basso non devono accumulare risultati parziali.
                if (rms(buffer, read) < MIN_RMS) {
                    detector.reset()
                    continue
                }
                val matched = if (recognizer.acceptWaveForm(buffer, read)) {
                    val text = runCatching {
                        JSONObject(recognizer.result).optString("text")
                    }.getOrDefault("")
                    detector.onFinal(text)
                } else {
                    val partial = runCatching {
                        JSONObject(recognizer.partialResult).optString("partial")
                    }.getOrDefault("")
                    detector.onPartial(partial)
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

    private fun createRecognizer(model: Model): Recognizer {
        return try {
            Recognizer(model, SAMPLE_RATE.toFloat(), GRAMMAR)
        } catch (_: Throwable) {
            Recognizer(model, SAMPLE_RATE.toFloat())
        }
    }

    private fun rms(buffer: ShortArray, count: Int): Double {
        if (count <= 0) return 0.0
        var sum = 0.0
        for (i in 0 until count) {
            val v = buffer[i].toDouble()
            sum += v * v
        }
        return kotlin.math.sqrt(sum / count)
    }

    private companion object {
        const val SAMPLE_RATE = 16000
        const val MIN_RMS = 200.0
        const val GRAMMAR = """["hey nokk","hey nok","ehi nokk","ehi nok","ei nokk","ei nok","nokk","nok","noc","nock","noch","[unk]"]"""
    }
}