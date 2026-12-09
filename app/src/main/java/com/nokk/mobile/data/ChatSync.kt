package com.nokk.mobile.data

import org.json.JSONArray
import org.json.JSONObject

/** Limiti uguali a quelli del server: oltre, la conversazione viene rifiutata. */
const val MAX_CHAT_TITLE = 120
const val MAX_CHAT_MESSAGES = 500
const val MAX_CHAT_MESSAGE_CHARS = 12000

/** Risultato dell'unione tra la cronologia del telefono e quella del server. */
data class ChatMerge(
    val conversations: List<Conversation>,
    val upload: List<Conversation>,
    val activeId: String,
    /** Chat cancellate dal web o dal telefono: vanno tolte anche in locale. */
    val removedIds: Set<String> = emptySet(),
)

/**
 * Unisce le chat locali con quelle del server.
 * Vince la versione con `updatedAt` più recente; le chat nate sul telefono
 * e quelle più recenti del server vengono restituite in `upload`.
 */
fun mergeChats(
    local: List<Conversation>,
    remote: List<Conversation>,
    activeId: String,
    syncedIds: Set<String> = emptySet(),
    pendingDeletes: Set<String> = emptySet(),
): ChatMerge {
    // Una chat che stiamo cancellando non deve tornare dalla copia del server.
    val usableRemote = remote.filterNot { it.id in pendingDeletes }
    val remoteIds = usableRemote.map { it.id }.toSet()
    val merged = local.associateBy { it.id }.toMutableMap()
    val upload = mutableListOf<Conversation>()
    for (chat in usableRemote) {
        val mine = merged[chat.id]
        if (mine == null || chat.updatedAt >= mine.updatedAt) {
            merged[chat.id] = chat
        } else {
            upload.add(mine)
        }
    }
    // Sparita dal server dopo essere stata sincronizzata: è stata cancellata dal web.
    val removed = merged.keys
        .filter { it in syncedIds && it !in remoteIds && it !in pendingDeletes }
        .toSet()
    for (id in removed) merged.remove(id)
    for (chat in merged.values.toList()) {
        if (chat.id !in remoteIds && chat.id !in syncedIds && chat.messages.isNotEmpty()) {
            upload.add(chat)
        }
    }
    val ordered = merged.values.sortedByDescending { it.updatedAt }
    if (ordered.isEmpty()) {
        return ChatMerge(emptyList(), emptyList(), activeId)
    }
    val freshInstall = local.size == 1 && local[0].messages.isEmpty()
    val active = when {
        // Primo accesso: si apre la chat più recente arrivata dal server.
        freshInstall && remote.isNotEmpty() ->
            ordered.firstOrNull { it.messages.isNotEmpty() }?.id ?: ordered.first().id
        ordered.any { it.id == activeId } -> activeId
        else -> ordered.first().id
    }
    return ChatMerge(ordered, upload.distinctBy { it.id }, active, removed)
}

/**
 * JSON di una conversazione per `POST /api/chats`, con i limiti del server.
 * I campi extra dei messaggi (artefatti, allegati) restano intatti.
 */
fun chatPayload(conversation: Conversation): JSONObject {
    val messages = JSONArray()
    for (message in conversation.messages.takeLast(MAX_CHAT_MESSAGES)) {
        if (message.role != "user" && message.role != "assistant") continue
        val item = JSONObject()
        if (message.extra.isNotBlank()) {
            runCatching { JSONObject(message.extra) }.getOrNull()?.let { extra ->
                for (key in extra.keys()) item.put(key, extra.get(key))
            }
        }
        item.put("role", message.role)
        item.put("content", message.content.take(MAX_CHAT_MESSAGE_CHARS))
        messages.put(item)
    }
    val title = conversation.title.trim().take(MAX_CHAT_TITLE).ifBlank { "Nuova chat" }
    return JSONObject()
        .put("id", conversation.id)
        .put("title", title)
        .put("updated_at", conversation.updatedAt / 1000.0)
        .put("messages", messages)
}

/** Conserva i campi del messaggio che il telefono non usa ma il web mostra. */
fun messageExtra(message: JSONObject): String {
    val extra = JSONObject()
    for (key in arrayOf("artifacts", "attachments")) {
        if (message.has(key) && !message.isNull(key)) extra.put(key, message.get(key))
    }
    return if (extra.length() > 0) extra.toString() else ""
}
