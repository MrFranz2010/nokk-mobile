package com.nokk.mobile.data

/** Un risultato della ricerca globale: chat, attività del piano o bot. */
sealed class SearchHit {
    abstract val title: String
    abstract val subtitle: String

    data class Chat(val id: String, override val title: String, override val subtitle: String) : SearchHit()
    data class Task(val id: String, override val title: String, override val subtitle: String) : SearchHit()
    data class Bot(val id: String, override val title: String, override val subtitle: String) : SearchHit()
}

/** Minuscolo e senza spazi doppi: la ricerca non deve dipendere dai dettagli. */
private fun clean(text: String): String = text.lowercase().trim()

/**
 * Cerca in chat, piano e bot. Prima i titoli, poi i contenuti.
 * Restituisce al massimo [limit] risultati.
 */
fun searchEverything(
    query: String,
    conversations: List<Conversation>,
    plannerTasks: List<PlannerItem>,
    bots: List<Bot>,
    limit: Int = 40,
): List<SearchHit> {
    val needle = clean(query)
    if (needle.length < 2) return emptyList()
    val hits = mutableListOf<SearchHit>()

    for (chat in conversations) {
        val titleMatch = clean(chat.title).contains(needle)
        val message = chat.messages.lastOrNull { clean(it.content).contains(needle) }
        if (!titleMatch && message == null) continue
        val subtitle = when {
            message != null -> message.content.replace('\n', ' ').take(90)
            else -> "${chat.messages.size} messaggi"
        }
        hits.add(SearchHit.Chat(chat.id, chat.title, subtitle))
    }

    for (task in plannerTasks) {
        val titleMatch = clean(task.title).contains(needle)
        val bodyMatch = clean(task.description).contains(needle)
        if (!titleMatch && !bodyMatch) continue
        val whenText = when {
            task.dueDate.isNotBlank() -> if (task.completed) "Fatta · ${task.dueDate}" else "Scade ${task.dueDate}"
            else -> "Attività"
        }
        hits.add(SearchHit.Task(task.id, task.title, whenText))
    }

    for (bot in bots) {
        val titleMatch = clean(bot.name).contains(needle)
        val roleMatch = clean(bot.role).contains(needle)
        if (!titleMatch && !roleMatch) continue
        val subtitle = bot.role.replace('\n', ' ').take(90).ifBlank { "Bot" }
        hits.add(SearchHit.Bot(bot.id, "${bot.emoji} ${bot.name}", subtitle))
    }

    return hits.take(limit)
}
