package com.nokk.mobile.data

/** Promemoria del piano: una notifica al giorno per le attività scadute o di oggi. */
data class ReminderPlan(
    val keys: Set<String> = emptySet(),
    val changes: List<JobChange> = emptyList(),
)

/**
 * Sceglie le attività da ricordare. [alreadyShown] contiene le chiavi
 * `id|giorno` già avvisate, così un promemoria non si ripete.
 */
fun planReminders(
    tasks: List<PlannerItem>,
    today: String,
    alreadyShown: Set<String>,
): ReminderPlan {
    val pending = tasks.filter {
        !it.completed && it.dueDate.isNotBlank() && it.dueDate <= today
    }
    val keys = pending.map { "${it.id}|$today" }.toSet()
    val fresh = pending.filter { "${it.id}|$today" !in alreadyShown }
    if (fresh.isEmpty()) return ReminderPlan(keys, emptyList())

    val late = fresh.filter { it.dueDate < today }
    val now = fresh.filter { it.dueDate == today }
    val changes = mutableListOf<JobChange>()
    if (late.isNotEmpty()) {
        val names = late.take(3).joinToString(", ") { it.title }
        changes.add(
            JobChange(
                if (late.size == 1) "Attività in ritardo" else "${late.size} attività in ritardo",
                if (late.size > 3) "$names e altre ${late.size - 3}." else names,
            ),
        )
    }
    if (now.isNotEmpty()) {
        val names = now.take(3).joinToString(", ") { it.title }
        changes.add(
            JobChange(
                if (now.size == 1) "Attività di oggi" else "${now.size} attività di oggi",
                if (now.size > 3) "$names e altre ${now.size - 3}." else names,
            ),
        )
    }
    return ReminderPlan(keys, changes)
}
