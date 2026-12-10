package com.nokk.mobile.data

import org.json.JSONArray
import org.json.JSONObject

/** Copia locale dei bot: la sezione Bot resta leggibile senza rete. */
fun encodeBots(bots: List<Bot>): String {
    val array = JSONArray()
    for (bot in bots) {
        val runs = JSONArray()
        for (run in bot.runs.takeLast(5)) {
            runs.put(JSONObject().put("at", run.at).put("status", run.status).put("text", run.text))
        }
        array.put(
            JSONObject()
                .put("id", bot.id)
                .put("name", bot.name)
                .put("emoji", bot.emoji)
                .put("role", bot.role)
                .put("terminal", bot.terminal)
                .put("app_tools", bot.appTools)
                .put("schedule_enabled", bot.scheduleEnabled)
                .put("schedule_time", bot.scheduleTime)
                .put("schedule_prompt", bot.schedulePrompt)
                .put("webhook", bot.webhook)
                .put("memory", JSONArray(bot.memory))
                .put("days", JSONArray(bot.scheduleDays))
                .put("runs", runs),
        )
    }
    return array.toString()
}

fun decodeBots(raw: String): List<Bot> {
    if (raw.isBlank()) return emptyList()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id")
            if (id.isEmpty()) continue
            val runs = mutableListOf<BotRun>()
            item.optJSONArray("runs")?.let { saved ->
                for (position in 0 until saved.length()) {
                    val run = saved.optJSONObject(position) ?: continue
                    runs.add(
                        BotRun(
                            at = run.optString("at"),
                            status = run.optString("status"),
                            text = run.optString("text"),
                        ),
                    )
                }
            }
            val memory = mutableListOf<String>()
            item.optJSONArray("memory")?.let { saved ->
                for (position in 0 until saved.length()) {
                    saved.optString(position).takeIf { it.isNotBlank() }?.let(memory::add)
                }
            }
            val days = mutableListOf<Int>()
            item.optJSONArray("days")?.let { saved ->
                for (position in 0 until saved.length()) days.add(saved.optInt(position))
            }
            add(
                Bot(
                    id = id,
                    name = item.optString("name", "Bot"),
                    emoji = item.optString("emoji", "🤖"),
                    role = item.optString("role"),
                    terminal = item.optBoolean("terminal", false),
                    appTools = item.optBoolean("app_tools", true),
                    scheduleEnabled = item.optBoolean("schedule_enabled", false),
                    scheduleTime = item.optString("schedule_time", "08:00"),
                    scheduleDays = days,
                    schedulePrompt = item.optString("schedule_prompt"),
                    memory = memory,
                    webhook = item.optString("webhook"),
                    runs = runs,
                ),
            )
        }
    }
}
