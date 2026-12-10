package com.nokk.mobile.data

import org.json.JSONObject

/** Un avviso da mostrare: titolo e testo della notifica. */
data class JobChange(val title: String, val text: String)

/**
 * Confronta lo stato precedente con quello nuovo e restituisce solo le novità
 * che meritano una notifica: pipeline finite o rotte, scelta richiesta, bot in errore.
 */
fun detectJobChanges(
    previous: String,
    pipelines: List<Pipeline>,
    bots: List<Bot>,
): List<JobChange> {
    val old = runCatching { JSONObject(previous.ifBlank { "{}" }) }.getOrNull() ?: JSONObject()
    val oldPipelines = old.optJSONObject("pipelines") ?: JSONObject()
    val oldBots = old.optJSONObject("bots") ?: JSONObject()
    val changes = mutableListOf<JobChange>()

    for (pipeline in pipelines) {
        val before = oldPipelines.optString(pipeline.id)
        if (before == pipeline.status) continue
        val topic = pipeline.topic.ifBlank { "Pipeline" }.take(60)
        when (pipeline.status) {
            "done" -> changes.add(JobChange("Pipeline completata", topic))
            "error" -> changes.add(
                JobChange("Pipeline in errore", pipeline.error.ifBlank { topic }.take(120)),
            )
            "choosing" -> changes.add(JobChange("Serve una scelta", "$topic: apri il bot per scegliere l'idea."))
        }
    }

    for (bot in bots) {
        val run = bot.lastRun ?: continue
        val before = oldBots.optString(bot.id)
        if (before == run.at) continue
        val status = run.status.lowercase()
        if (status.contains("error") || status.contains("fail")) {
            changes.add(
                JobChange(
                    "${bot.emoji} ${bot.name} in errore",
                    run.text.replace('\n', ' ').take(140).ifBlank { "L'ultima esecuzione non è riuscita." },
                ),
            )
        }
    }
    return changes
}

/** Fotografia compatta dello stato, da confrontare al giro dopo. */
fun jobSnapshot(pipelines: List<Pipeline>, bots: List<Bot>): String {
    val pipe = JSONObject()
    for (pipeline in pipelines) pipe.put(pipeline.id, pipeline.status)
    val botJson = JSONObject()
    for (bot in bots) botJson.put(bot.id, bot.lastRun?.at.orEmpty())
    return JSONObject().put("pipelines", pipe).put("bots", botJson).toString()
}
