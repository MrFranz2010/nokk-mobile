package com.nokk.mobile.data

import org.json.JSONArray
import org.json.JSONObject

/** Messaggio scritto senza rete: resta in coda finché il server risponde. */
data class PendingMessage(
    val chatId: String,
    val text: String,
    val at: Long,
)

/** Legge la coda salvata. Un JSON rotto non deve fermare l'app. */
fun decodeOutbox(raw: String): List<PendingMessage> {
    if (raw.isBlank()) return emptyList()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val text = item.optString("text")
            if (text.isBlank()) continue
            add(
                PendingMessage(
                    chatId = item.optString("chat_id"),
                    text = text,
                    at = item.optLong("at"),
                ),
            )
        }
    }
}

fun encodeOutbox(items: List<PendingMessage>): String {
    val array = JSONArray()
    for (item in items) {
        array.put(
            JSONObject()
                .put("chat_id", item.chatId)
                .put("text", item.text)
                .put("at", item.at),
        )
    }
    return array.toString()
}

/** Aggiunge un messaggio, senza superare il tetto: i più vecchi restano fuori. */
fun addPending(
    items: List<PendingMessage>,
    item: PendingMessage,
    max: Int = 20,
): List<PendingMessage> {
    val next = items + item
    return if (next.size <= max) next else next.takeLast(max)
}

/** Toglie il messaggio inviato. */
fun removePending(
    items: List<PendingMessage>,
    item: PendingMessage,
): List<PendingMessage> = items.filterNot { it.at == item.at && it.chatId == item.chatId && it.text == item.text }
