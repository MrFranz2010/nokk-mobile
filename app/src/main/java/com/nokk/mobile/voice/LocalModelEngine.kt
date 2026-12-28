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
    /** Chat libera in italiano, per le chiacchiere e le domande semplici. */
    fun generate(question: String): String? = null
    /** Risposta grezza del modello, senza pulizia: serve per capire cosa produce. */
    fun generateRaw(question: String): String? = generate(question)
    fun close()
}

/** Alias per i chiamanti che usano altri nomi. */
typealias LocalLlmEngine = LocalModelEngine
typealias OfflineModelEngine = LocalModelEngine

/**
 * Normalizza la frase per il modello locale: minuscolo, senza punteggiatura inutile,
 * spazi singoli. Serve sia al prompt sia ai tentativi multipli di classificazione.
 */
fun normalizeQuestion(question: String): String =
    question.lowercase()
        .replace(Regex("[^a-zàèéìòù0-9\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

/**
 * Costruisce il prompt nel formato chat (ChatML) atteso da Qwen2.5-Instruct.
 * Senza il template il modello base/instruct non segue le istruzioni.
 */
fun buildChatPrompt(question: String): String {
    val q = normalizeQuestion(question)
    return buildString {
        append("<start_of_turn>system\n")
        append("Sei NOKK, assistente vocale italiano. Rispondi in modo breve e naturale, al massimo due frasi. Se non sai, ammettilo. Non inventare dati. Niente markdown o elenchi.\n")
        append("<end_of_turn>\n")
        append("<start_of_turn>user\n")
        append(q)
        append("\n<end_of_turn>\n")
        append("<start_of_turn>model\n")
    }
}

fun buildClassificationPrompt(question: String): String {
    val q = normalizeQuestion(question)
    return buildString {
        append("<start_of_turn>system\n")
        append("Sei un classificatore di intenzioni. Rispondi con UNA SOLA etichetta tra: TIME, SKI, WEATHER, UNKNOWN.\n")
        append("TIME = domande su ora o data. SKI = dati sci. WEATHER = meteo. UNKNOWN = tutto il resto.\n")
        append("Rispondi solo con l'etichetta.\n")
        append("<end_of_turn>\n")
        append("<start_of_turn>user\n")
        append(q)
        append("\n<end_of_turn>\n")
        append("<start_of_turn>model\n")
    }
}

/** Estrae l'intenzione dalla risposta del modello, in modo robusto. */
fun parseIntentLabel(text: String): LocalIntent {
    val upper = text.uppercase()
    val match = Regex("\\b(TIME|SKI|WEATHER|UNKNOWN)\\b").find(upper)
    return when (match?.groupValues?.get(1)) {
        "TIME" -> LocalIntent.TIME
        "SKI" -> LocalIntent.SKI
        "WEATHER" -> LocalIntent.WEATHER
        "UNKNOWN" -> LocalIntent.UNKNOWN
        else -> {
            when {
                upper.contains("TIME") -> LocalIntent.TIME
                upper.contains("WEATHER") -> LocalIntent.WEATHER
                upper.contains("SKI") -> LocalIntent.SKI
                else -> LocalIntent.UNKNOWN
            }
        }
    }
}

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
        com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "init: file=${modelFile.absolutePath} exists=${modelFile.exists()} size=${modelFile.length()}")
        runCatching {
            if (!modelFile.exists() || modelFile.length() <= 0L) {
                com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "init: file mancante o vuoto")
                return@runCatching
            }
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelFile.absolutePath)
                .setMaxTokens(1024)
                .setMaxTopK(40)
                .build()
            llm = LlmInference.createFromOptions(context, options)
            available = llm != null
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "init: createFromOptions esito available=$available")
        }.onFailure { t ->
            available = false
            runCatching { llm?.close() }
            llm = null
            android.util.Log.e("NOKK_LLM", "init failed", t)
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", t, "init fallito: ${t.message}")
        }
    }

    override fun isAvailable(): Boolean = available && llm != null

    override fun classify(question: String): LocalIntent? {
        val engine = llm ?: return null
        return runCatching {
            val prompt = buildClassificationPrompt(question)
            val tokenCount = engine.sizeInTokens(prompt)
            android.util.Log.d("NOKK_LLM", "classify prompt tokens: $tokenCount")
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "classify prompt tokens: $tokenCount")
            val response = engine.generateResponse(prompt)
            android.util.Log.d("NOKK_LLM", "raw classify response: " + response)
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "raw classify response: " + response)
            parseIntentLabel(response)
        }.onFailure { t ->
            android.util.Log.e("NOKK_LLM", "classify failed", t)
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", t, "classify fallito: ${t.message}")
        }.getOrNull()
    }

    override fun generate(question: String): String? {
        val engine = llm ?: return null
        return runCatching {
            val prompt = buildChatPrompt(question)
            val tokenCount = engine.sizeInTokens(prompt)
            android.util.Log.d("NOKK_LLM", "generate prompt tokens: $tokenCount")
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "generate prompt tokens: $tokenCount")
            val response = engine.generateResponse(prompt)
            android.util.Log.d("NOKK_LLM", "raw generate response: " + response)
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "raw generate response: " + response)
            val cleaned = cleanChatResponse(response)
            android.util.Log.d("NOKK_LLM", "cleaned generate response: " + cleaned)
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "cleaned generate response: " + cleaned)
            if (cleaned.isNotBlank()) cleaned else response.trim()
        }.onFailure { t ->
            android.util.Log.e("NOKK_LLM", "generate failed", t)
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", t, "generate fallito: ${t.message}")
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    override fun generateRaw(question: String): String? {
        val engine = llm ?: return null
        return runCatching {
            val prompt = buildChatPrompt(question)
            val tokenCount = engine.sizeInTokens(prompt)
            android.util.Log.d("NOKK_LLM", "generateRaw prompt tokens: $tokenCount")
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "generateRaw prompt tokens: $tokenCount")
            val response = engine.generateResponse(prompt)
            android.util.Log.d("NOKK_LLM", "raw generate response: " + response)
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", null, "raw generate response: " + response)
            response
        }.onFailure { t ->
            android.util.Log.e("NOKK_LLM", "generateRaw failed", t)
            com.nokk.mobile.data.ErrorLog.log(context, "LocalModel", t, "generateRaw fallito: ${t.message}")
        }.getOrNull()
    }

    private fun cleanChatResponse(text: String): String {
        var out = text
        val end1 = out.indexOf("<end_of_turn>")
        if (end1 >= 0) out = out.substring(0, end1)
        val end2 = out.indexOf("<|im_end|>")
        if (end2 >= 0) out = out.substring(0, end2)
        out = out.trim()
        // Toglie eventuali prefissi del modello.
        out = out.replace(Regex("^assistant\\s*:?\\s*", RegexOption.IGNORE_CASE), "").trim()
        return out
    }

    override fun close() {
        runCatching { llm?.close() }
        llm = null
        available = false
    }

    private fun parseIntent(text: String): LocalIntent = parseIntentLabel(text)
}