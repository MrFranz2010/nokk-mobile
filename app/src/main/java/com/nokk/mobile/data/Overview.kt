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
