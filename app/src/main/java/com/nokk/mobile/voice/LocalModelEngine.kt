package com.nokk.mobile.voice

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import java.io.File

/** Intenzioni che il modello locale può scegliere. I dati li mette il codice. */
enum class LocalIntent { TIME, SKI, WEATHER, UNKNOWN }

/** Motore locale opzionale: può essere finto nei test. */
interface LocalModelEngine {
    fun isAvailable(): Boolean
    fun classify(question: String): LocalIntent?
    fun close()
}

/** Alias per i chiamanti che usano altri nomi. */
typealias LocalLlmEngine = LocalModelEngine
typealias OfflineModelEngine = LocalModelEngine

/**
 * Implementazione con MediaPipe LLM Inference. Se il modello non si carica
 * (dispositivo non supportato, file mancante), resta non disponibile e non
 * fa crashare l'app.
 */
class MediaPipeLocalModelEngine(
    private val context: Context,
    private val modelFile: File,
) : LocalModelEngine {
    private var llm: LlmInference? = null
    private var available: Boolean = false

    init {
        runCatching {
            if (!modelFile.exists() || modelFile.length() <= 0L) return@runCatching
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelFile.absolutePath)
                .setMaxTokens(32)
                .build()
            llm = LlmInference.createFromOptions(context, options)
            available = true
        }.onFailure {
            available = false
            runCatching { llm?.close() }
            llm = null
        }
    }

    override fun isAvailable(): Boolean = available && llm != null

    override fun classify(question: String): LocalIntent? {
        val engine = llm ?: return null
        return runCatching {
            val prompt = buildString {
                append("Classify the question into exactly one label: TIME, SKI, WEATHER or UNKNOWN.\n")
                append("Question: $question\nLabel:")
            }
            val response = engine.generateResponse(prompt)
            parseIntent(response)
        }.getOrNull()
    }

    override fun close() {
        runCatching { llm?.close() }
        llm = null
        available = false
    }

    private fun parseIntent(text: String): LocalIntent {
        val upper = text.uppercase()
        return when {
            upper.contains("TIME") -> LocalIntent.TIME
            upper.contains("WEATHER") -> LocalIntent.WEATHER
            upper.contains("SKI") -> LocalIntent.SKI
            else -> LocalIntent.UNKNOWN
        }
    }
}