package com.nokk.mobile.voice

import com.nokk.mobile.ski.SkiCalc
import com.nokk.mobile.ski.SkiOuting
import com.nokk.mobile.ski.SkiStats
import com.nokk.mobile.ski.SkiWeather
import com.nokk.mobile.ski.SkiWeatherParser
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Risposte locali quando il server NOKK non è raggiungibile: il telefono usa
 * i dati che ha già (ora, uscite sci, meteo in cache). Le domande che il
 * telefono non può sapere (comandi, calendario, memoria, ricerca) non hanno
 * risposta locale e vanno rimandate al PC.
 */
object OfflineVoiceAnswer {
    const val NOT_REACHABLE = "NOKK sul PC non è raggiungibile, riprova quando è acceso."
    const val MODEL_DISABLED = "Modello locale disattivato in Impostazioni."
    const val MODEL_NO_REPLY = "Il modello sul telefono non ha risposto, riprova."
    const val OFFLINE_LABEL = "Risposta dal telefono (offline): "
    const val PHONE_MODEL_LABEL = "Risposta dal modello sul telefono: "

    data class Context(
        val nowMillis: Long = System.currentTimeMillis(),
        val outings: List<SkiOuting> = emptyList(),
        val cachedWeather: SkiWeather? = null,
        val weather: SkiWeather? = null,
        val batteryPercent: Int? = null,
        val locationText: String? = null,
    ) {
        val weatherOrNull: SkiWeather? get() = cachedWeather ?: weather
    }

    private val nonAnswerable = listOf(
        "apri", "chiudi", "avvia", "ferma", "registra", "salva", "cancella",
        "elimina", "crea", "aggiungi", "invia", "accendi", "spegni", "calendario",
        "appuntamento", "impegno", "domani", "ieri", "settimana", "agenda",
        "evento", "ricorda", "memoria", "ricordi", "cerca", "ricerca", "notizie",
        "news", "wikipedia", "internet", "web", "google", "bot", "pipeline",
        "chat", "messaggio", "email", "mail", "comando", "comandi",
        "promemoria", "reminder", "scrivi", "leggi",
    )

    private val timeKeywords = listOf(
        "ora", "ore", "adesso", "attuale", "che ora", "che ore", "ora esatta",
        "che giorno", "che data", "data di oggi",
    )
    private val dateKeywords = listOf("data", "giorno", "giornata", "che giorno", "che data")
    private val batteryKeywords = listOf("batteria")
    private val locationKeywords = listOf("dove sono", "posizione", "dove mi trovo")

    val greetingKeywords = listOf(
        "yo", "ciao", "salve", "hey", "ehi", "buongiorno", "buonasera",
        "buonanotte", "hello", "hi", "saluti", "hola",
    )

    private val weatherKeywords = listOf(
        "meteo", "temperatura", "vento", "neve", "cielo", "gradi", "tempo",
        "pioggia", "sole", "nubi", "nuvoloso", "previsioni",
    )

    private val skiKeywords = listOf(
        "km", "chilometri", "distanza", "velocità", "velocita", "dislivello",
        "salita", "discesa", "quota", "altitudine", "metri", "uscita",
        "ultima", "discese", "durata", "statistiche", "dati", "velocità massima",
        "velocita massima", "media", "massima", "minima", "percorso", "sci",
    )

    val plannerKeywords = listOf(
        "compiti", "compito", "task", "to-do", "to do", "todo", "cosa devo fare",
        "riassumi la giornata", "riassumi giornata", "riassumi i compiti",
    )

    private fun isDateQuestion(q: String): Boolean =
        q.contains("che giorno") || q.contains("che data") ||
            q.split(" ").any { it == "giorno" || it == "data" }

    fun normalize(q: String): String =
        q.lowercase()
            .replace(Regex("[^a-zàèéìòù0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun normalizeQuestion(q: String): String = normalize(q)

    /** Intenzione riconosciuta solo dalle regole (senza modello), o null. */
    fun ruleIntent(question: String): LocalIntent? {
        val q = normalize(question)
        if (q.isBlank()) return null
        if (nonAnswerable.any { q.contains(it) }) return null
        if (plannerKeywords.any { q.contains(it) }) return null
        return when {
            timeKeywords.any { q.contains(it) } || isDateQuestion(q) -> LocalIntent.TIME
            weatherKeywords.any { q.contains(it) } -> LocalIntent.WEATHER
            skiKeywords.any { q.contains(it) } -> LocalIntent.SKI
            else -> null
        }
    }

    /** Vero se la frase è un saluto semplice. */
    fun isGreeting(question: String): Boolean {
        val q = normalize(question)
        if (q.isBlank()) return false
        return greetingKeywords.any { q == it || q.startsWith("$it ") }
    }

    fun isGreetingQuestion(question: String): Boolean = isGreeting(question)
    fun isSimpleGreeting(question: String): Boolean = isGreeting(question)

    /** Risposta di saluto, senza PC né impostazioni. */
    fun greetingAnswer(): String = "Ciao! Sono NOKK. Come posso aiutarti?"
    fun greetingReply(): String = greetingAnswer()
    fun greetingMessage(): String = greetingAnswer()

    /** Vero se la domanda riguarda i compiti o il piano. */
    fun isPlannerQuestion(question: String): Boolean {
        val q = normalize(question)
        return plannerKeywords.any { q.contains(it) }
    }

    /** Vero se la domanda si può rispondere con i dati del telefono. */
    fun isOfflineAnswerable(question: String): Boolean {
        val q = normalize(question)
        if (q.isBlank()) return false
        if (nonAnswerable.any { q.contains(it) }) return false
        if (plannerKeywords.any { q.contains(it) }) return false
        if (isGreeting(q)) return true
        return timeKeywords.any { q.contains(it) } ||
            isDateQuestion(q) ||
            weatherKeywords.any { q.contains(it) } ||
            skiKeywords.any { q.contains(it) } ||
            batteryKeywords.any { q.contains(it) } ||
            locationKeywords.any { q.contains(it) }
    }

    /**
     * Accorcia una risposta per la voce: una sola frase, con i numeri che servono,
     * senza preamboli. La chat può tenere il testo completo.
     */
    fun shortenForVoice(text: String): String {
        val t = text.trim()
        if (t.isEmpty()) return t
        // Toglie preamboli comuni.
        val noPreamble = t.replace(
            Regex("^(ecco|certo|ovviamente|la risposta è|risposta:)\\s*", RegexOption.IGNORE_CASE),
            "",
        ).trim()
        val source = noPreamble.ifEmpty { t }
        // Prende la prima frase utile.
        var end = -1
        for (i in source.indices) {
            val c = source[i]
            if (c == '.' || c == '!' || c == '?') {
                val next = source.getOrNull(i + 1)
                if (next == null || next.isWhitespace()) { end = i; break }
            }
        }
        val first = if (end >= 0) source.substring(0, end + 1) else source
        val cleaned = first.trim()
        if (cleaned.length <= 150) return cleaned
        // Taglia all'ultima parola intera entro 150 caratteri.
        val cut = cleaned.take(150)
        val lastSpace = cut.lastIndexOf(' ')
        return if (lastSpace > 40) cut.substring(0, lastSpace).trim() + "…" else cut.trim() + "…"
    }

    /** Risposta locale guidata dall'intenzione scelta dal modello locale. */
    fun answerForIntent(intent: LocalIntent, context: Context): String = when (intent) {
        LocalIntent.TIME -> timeAnswer(context.nowMillis)
        LocalIntent.SKI -> skiSentence(context)
        LocalIntent.WEATHER -> weatherSentence(context.weatherOrNull)
        LocalIntent.UNKNOWN -> NOT_REACHABLE
    }

    private fun timeAnswer(nowMillis: Long): String {
        val time = DateTimeFormatter.ofPattern("HH:mm")
            .format(Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalTime())
        return "Sono le $time."
    }

    /** Costruisce la risposta locale, oppure null se non rispondibile. */
    fun answer(question: String, context: Context): String? {
        if (!isOfflineAnswerable(question)) return null
        val q = normalize(question)
        if (isGreeting(q)) return greetingAnswer()
        val timeIntent = timeKeywords.any { q.contains(it) }
        val dateIntent = isDateQuestion(q)
        val weatherIntent = weatherKeywords.any { q.contains(it) }
        val batteryIntent = batteryKeywords.any { q.contains(it) }
        val locationIntent = locationKeywords.any { q.contains(it) }
        val skiIntent = skiKeywords.any { q.contains(it) } || (!timeIntent && !dateIntent && !weatherIntent && !batteryIntent && !locationIntent)

        val parts = ArrayList<String>()
        if (timeIntent) {
            val time = DateTimeFormatter.ofPattern("HH:mm")
                .format(Instant.ofEpochMilli(context.nowMillis).atZone(ZoneId.systemDefault()).toLocalTime())
            parts.add("Sono le $time.")
        }
        if (dateIntent) {
            val date = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ITALY)
                .format(Instant.ofEpochMilli(context.nowMillis).atZone(ZoneId.systemDefault()).toLocalDate())
            parts.add("Oggi è $date.")
        }
        if (batteryIntent) {
            val pct = context.batteryPercent
            if (pct != null) parts.add("Batteria al $pct%.") else parts.add("Batteria non disponibile offline.")
        }
        if (locationIntent) {
            val loc = context.locationText
            if (!loc.isNullOrBlank()) parts.add("Posizione: $loc.") else parts.add("Posizione non disponibile offline.")
        }
        if (skiIntent) {
            parts.add(skiSentence(context))
        }
        if (weatherIntent) {
            parts.add(weatherSentence(context.weatherOrNull))
        }
        if (parts.isEmpty()) return null
        return parts.joinToString(" ")
    }

    /** Sovraccarico comodo per i test e per i chiamanti senza Context. */
    fun answer(
        question: String,
        outings: List<SkiOuting>,
        nowMillis: Long = System.currentTimeMillis(),
        cachedWeather: SkiWeather? = null,
    ): String? = answer(question, Context(nowMillis, outings, cachedWeather))

    private fun skiSentence(context: Context): String {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(context.nowMillis).atZone(zone).toLocalDate()
        val todayOutings = context.outings.filter {
            Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() == today
        }
        return if (todayOutings.isNotEmpty()) {
            val stats = SkiCalc.aggregate(todayOutings)
            val altitude = todayOutings.maxByOrNull { it.startedAt }?.stats?.altitudeM
            buildSkiLine("Dati sci di oggi", stats, altitude)
        } else {
            val last = context.outings.maxByOrNull { it.startedAt }
            if (last != null) {
                buildSkiLine("Ultima uscita", last.stats, last.stats.altitudeM)
            } else {
                "Non ho dati sci salvati sul telefono."
            }
        }
    }

    private fun buildSkiLine(label: String, stats: SkiStats, altitude: Double?): String {
        val bits = ArrayList<String>()
        bits.add("$label: ${SkiCalc.formatKm(stats.distanceM)} chilometri")
        bits.add("tempo in movimento ${SkiCalc.formatDuration(stats.movingMs)}")
        if (stats.maxSpeedMps > 0.0) {
            bits.add("velocità massima ${SkiCalc.formatKmh(stats.maxSpeedMps)} chilometri orari")
        }
        bits.add("dislivello in discesa ${SkiCalc.formatMeters(stats.descentM)} metri")
        if (stats.ascentM > 0.0) {
            bits.add("in salita ${SkiCalc.formatMeters(stats.ascentM)} metri")
        }
        altitude?.let { bits.add("quota ${SkiCalc.formatMeters(it)} metri") }
        return bits.joinToString(", ") + "."
    }

    private fun weatherSentence(w: SkiWeather?): String {
        if (w == null) return "Meteo non disponibile offline."
        val bits = ArrayList<String>()
        w.weatherCode?.let { bits.add(SkiWeatherParser.weatherCodeLabel(it)) }
        w.temperatureC?.let { bits.add(String.format(Locale.ITALY, "%.1f", it) + " gradi") }
        w.windKmh?.let { bits.add("vento " + String.format(Locale.ITALY, "%.1f", it) + " km/h") }
        w.snowfallCm?.let { if (it > 0.0) bits.add("neve fresca " + String.format(Locale.ITALY, "%.1f", it) + " cm") }
        if (bits.isEmpty()) return "Meteo non disponibile offline."
        return "Meteo: " + bits.joinToString(", ") + "."
    }
}

// Alias comodi per i chiamanti e per i test.
typealias OfflineVoice = OfflineVoiceAnswer
typealias OfflineAnswer = OfflineVoiceAnswer

fun offlineAnswer(question: String, context: OfflineVoiceAnswer.Context): String? =
    OfflineVoiceAnswer.answer(question, context)

fun offlineAnswer(
    question: String,
    outings: List<SkiOuting>,
    nowMillis: Long = System.currentTimeMillis(),
    cachedWeather: SkiWeather? = null,
): String? = OfflineVoiceAnswer.answer(question, outings, nowMillis, cachedWeather)

fun offlineReply(question: String, context: OfflineVoiceAnswer.Context): String? =
    OfflineVoiceAnswer.answer(question, context)

fun offlineReply(
    question: String,
    outings: List<SkiOuting>,
    nowMillis: Long = System.currentTimeMillis(),
    cachedWeather: SkiWeather? = null,
): String? = OfflineVoiceAnswer.answer(question, outings, nowMillis, cachedWeather)

fun answerOffline(question: String, context: OfflineVoiceAnswer.Context): String? =
    OfflineVoiceAnswer.answer(question, context)

fun answerOffline(
    question: String,
    outings: List<SkiOuting>,
    nowMillis: Long = System.currentTimeMillis(),
    cachedWeather: SkiWeather? = null,
): String? = OfflineVoiceAnswer.answer(question, outings, nowMillis, cachedWeather)

fun isOfflineQuestion(question: String): Boolean = OfflineVoiceAnswer.isOfflineAnswerable(question)

fun isOfflineAnswerable(question: String): Boolean = OfflineVoiceAnswer.isOfflineAnswerable(question)
fun shortenForVoice(text: String): String = OfflineVoiceAnswer.shortenForVoice(text)
