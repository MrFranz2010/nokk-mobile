package com.nokk.mobile.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Copia locale del piano: senza rete l'app mostra l'ultima versione scaricata
 * invece di una schermata vuota.
 */
fun encodePlanner(payload: PlannerPayload): String {
    fun items(list: List<PlannerItem>): JSONArray {
        val array = JSONArray()
        for (item in list) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("kind", item.kind)
                    .put("starts_at", item.startsAt)
                    .put("due_date", item.dueDate)
                    .put("completed", item.completed)
                    .put("description", item.description),
            )
        }
        return array
    }
    return JSONObject()
        .put("events", items(payload.events))
        .put("tasks", items(payload.tasks))
        .toString()
}

fun decodePlanner(raw: String): PlannerPayload {
    if (raw.isBlank()) return PlannerPayload()
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return PlannerPayload()

    fun items(array: JSONArray?): List<PlannerItem> {
        val source = array ?: return emptyList()
        return buildList {
            for (index in 0 until source.length()) {
                val item = source.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id.isEmpty()) continue
                add(
                    PlannerItem(
                        id = id,
                        title = item.optString("title"),
                        kind = item.optString("kind", "task"),
                        startsAt = item.optString("starts_at"),
                        dueDate = item.optString("due_date"),
                        completed = item.optBoolean("completed", false),
                        description = item.optString("description"),
                    ),
                )
            }
        }
    }
    return PlannerPayload(
        events = items(root.optJSONArray("events")),
        tasks = items(root.optJSONArray("tasks")),
    )
}
