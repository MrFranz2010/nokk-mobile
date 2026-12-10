package com.nokk.mobile.data

/** Riepilogo per la schermata "Occhio": cosa richiede attenzione adesso. */
data class EyeSummary(
    val runningPipelines: List<Pipeline> = emptyList(),
    val waitingPipelines: List<Pipeline> = emptyList(),
    val failingPipelines: List<Pipeline> = emptyList(),
    val failingBots: List<Bot> = emptyList(),
    val overdueTasks: List<PlannerItem> = emptyList(),
    val dueTodayTasks: List<PlannerItem> = emptyList(),
    val nextEvent: PlannerItem? = null,
) {
    /** "bad" se qualcosa è rotto, "warn" se c'è lavoro da guardare, "ok" altrimenti. */
    val health: String
        get() = when {
            failingPipelines.isNotEmpty() || failingBots.isNotEmpty() -> "bad"
            waitingPipelines.isNotEmpty() || overdueTasks.isNotEmpty() -> "warn"
            else -> "ok"
        }

    val attentionCount: Int
        get() = failingPipelines.size + failingBots.size + overdueTasks.size + waitingPipelines.size
}

private fun botBroken(bot: Bot): Boolean {
    val status = bot.lastRun?.status.orEmpty().lowercase()
    return status.contains("error") || status.contains("fail")
}

/**
 * Calcola il riepilogo da dati già scaricati.
 * [today] è una data ISO `yyyy-MM-dd`, così la funzione resta semplice da provare.
 */
fun eyeSummary(
    events: List<PlannerItem>,
    tasks: List<PlannerItem>,
    pipelines: List<Pipeline>,
    bots: List<Bot>,
    today: String,
): EyeSummary {
    val running = pipelines.filter {
        it.status in setOf("ideas_running", "build_running", "review_running")
    }
    val waiting = pipelines.filter { it.status == "choosing" }
    val failing = pipelines.filter { it.status == "error" }
    val overdue = tasks
        .filter { !it.completed && it.dueDate.isNotBlank() && it.dueDate < today }
        .sortedBy { it.dueDate }
    val due = tasks.filter { !it.completed && it.dueDate == today }
    val next = events
        .filter { it.startsAt.isNotBlank() && it.startsAt.take(10) >= today }
        .minByOrNull { it.startsAt }
    return EyeSummary(
        runningPipelines = running,
        waitingPipelines = waiting,
        failingPipelines = failing,
        failingBots = bots.filter(::botBroken),
        overdueTasks = overdue,
        dueTodayTasks = due,
        nextEvent = next,
    )
}

/** Etichetta breve di una pipeline per il riepilogo. */
fun pipelineLabel(pipeline: Pipeline): String = when (pipeline.status) {
    "ideas_running" -> "Idee in corso"
    "choosing" -> "Aspetta una tua scelta"
    "build_running" -> "Sviluppo in corso"
    "review_running" -> "Revisione in corso"
    "done" -> "Completata"
    "error" -> "Errore"
    else -> if (pipeline.status.isBlank()) "In attesa" else pipeline.status
}

/** Dati minimi del widget: stato, quante cose guardare, tre righe. */
data class EyeCard(
    val health: String,
    val attention: Int,
    val lines: List<Pair<String, String>> = emptyList(),
)

/** Testo salvato nelle preferenze: una riga per campo, righe "emoji|testo". */
fun encodeEyeCard(card: EyeCard): String = buildString {
    append(card.health).append('\n')
    append(card.attention).append('\n')
    for ((emoji, text) in card.lines.take(3)) {
        append(emoji).append('|').append(text.replace('\n', ' ')).append('\n')
    }
}

fun decodeEyeCard(raw: String): EyeCard? {
    if (raw.isBlank()) return null
    val rows = raw.lines()
    val health = rows.getOrNull(0)?.takeIf { it in setOf("ok", "warn", "bad") } ?: return null
    val attention = rows.getOrNull(1)?.toIntOrNull() ?: 0
    val lines = rows.drop(2).mapNotNull { row ->
        val parts = row.split("|", limit = 2)
        if (parts.size == 2 && parts[1].isNotBlank()) parts[0] to parts[1] else null
    }
    return EyeCard(health, attention, lines)
}

/** Costruisce le tre righe più utili per il widget. */
fun eyeCard(summary: EyeSummary): EyeCard {
    val lines = buildList {
        summary.failingPipelines.firstOrNull()?.let { add("⛔" to it.topic.ifBlank { "Pipeline in errore" }) }
        summary.waitingPipelines.firstOrNull()?.let { add("🤔" to it.topic.ifBlank { "Scegli un'idea" }) }
        summary.failingBots.firstOrNull()?.let { add(it.emoji to "${it.name} in errore") }
        summary.overdueTasks.firstOrNull()?.let { add("⚠️" to "${it.title} in ritardo") }
        summary.dueTodayTasks.firstOrNull()?.let { add("📌" to "${it.title} scade oggi") }
        summary.nextEvent?.let { add("📅" to it.title) }
        summary.runningPipelines.firstOrNull()?.let {
            add("⚙️" to it.topic.ifBlank { "Pipeline in corso" })
        }
    }
    return EyeCard(summary.health, summary.attentionCount, lines)
}
