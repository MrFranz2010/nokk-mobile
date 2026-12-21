package com.nokk.mobile.data

import org.json.JSONObject

/** Ruolo del messaggio della chat che porta una scheda di approvazione. */
const val APPROVAL_ROLE = "approval"
const val APPROVAL_PENDING = "pending"
const val APPROVAL_APPROVED = "approved"
const val APPROVAL_REJECTED = "rejected"
const val APPROVAL_CLOSED = "closed"

const val APPROVAL_NETWORK_ERROR = "Server non raggiungibile: controlla la rete e riprova."
const val APPROVAL_STALE_MESSAGE =
    "Questa richiesta non è più in attesa: è già stata decisa da un altro dispositivo o è scaduta."
const val APPROVAL_MISSING_MESSAGE = "La richiesta non esiste più sul server: è scaduta."

/** Comando in attesa di approvazione, come lo manda il server in `job.action`. */
data class ApprovalRequest(
    val jobId: String,
    val actionId: String,
    val command: String,
    val workspace: String = "",
)

/** Scheda di approvazione mostrata in chat: richiesta, stato ed esito. */
data class ApprovalCard(
    val request: ApprovalRequest,
    val state: String = APPROVAL_PENDING,
    val note: String = "",
) {
    val jobId: String get() = request.jobId
    val actionId: String get() = request.actionId
    val command: String get() = request.command
    val workspace: String get() = request.workspace

    val pending: Boolean get() = state == APPROVAL_PENDING

    /** Riga breve con l'esito, in italiano. */
    val outcomeLabel: String
        get() = when (state) {
            APPROVAL_APPROVED -> "Approvato da telefono"
            APPROVAL_REJECTED -> "Rifiutato da telefono"
            APPROVAL_CLOSED -> "Richiesta chiusa"
            else -> "In attesa di approvazione"
        }
}

/**
 * Legge la richiesta di approvazione dal job di `GET /api/jobs/{id}`.
 * Restituisce null se il job non è in attesa o se manca l'azione da approvare.
 */
fun parseApprovalRequest(jobId: String, job: JSONObject): ApprovalRequest? {
    if (jobId.isBlank() || job.optString("status") != "awaiting_approval") return null
    val action = job.optJSONObject("action") ?: return null
    val actionId = action.optString("id")
    if (actionId.isBlank()) return null
    return ApprovalRequest(
        jobId = jobId,
        actionId = actionId,
        command = action.optString("command"),
        workspace = action.optString("workspace"),
    )
}

/** Id dei job in attesa nella lista di `GET /api/jobs`. */
fun pendingApprovalJobIds(payload: JSONObject): List<String> {
    val jobs = payload.optJSONArray("jobs") ?: return emptyList()
    val ids = mutableListOf<String>()
    for (index in 0 until jobs.length()) {
        val job = jobs.optJSONObject(index) ?: continue
        val id = job.optString("id")
        if (id.isNotBlank() && job.optString("status") == "awaiting_approval") ids.add(id)
    }
    return ids
}

/** Testo mostrato al posto della richiesta dopo la decisione presa dal telefono. */
fun decidedNote(approved: Boolean): String =
    if (approved) "Approvato da telefono. La chat continua con l'avanzamento."
    else "Rifiutato da telefono. Il comando non verrà eseguito."

/** Messaggio della chat che porta la scheda di approvazione. */
fun approvalMessage(card: ApprovalCard): ChatMessage = ChatMessage(
    role = APPROVAL_ROLE,
    content = card.command,
    extra = approvalExtra(card),
)

/** JSON della scheda, salvato nel campo extra del messaggio. */
fun approvalExtra(card: ApprovalCard): String = JSONObject()
    .put("job_id", card.jobId)
    .put("action_id", card.actionId)
    .put("command", card.command)
    .put("workspace", card.workspace)
    .put("state", card.state)
    .put("note", card.note)
    .toString()

/** Rilegge la scheda dal messaggio; null se il messaggio non è una scheda valida. */
fun approvalCardFromMessage(message: ChatMessage): ApprovalCard? {
    if (message.role != APPROVAL_ROLE) return null
    val extra = runCatching { JSONObject(message.extra) }.getOrNull() ?: return null
    val jobId = extra.optString("job_id")
    val actionId = extra.optString("action_id")
    if (jobId.isBlank() || actionId.isBlank()) return null
    return ApprovalCard(
        request = ApprovalRequest(
            jobId = jobId,
            actionId = actionId,
            command = extra.optString("command").ifBlank { message.content },
            workspace = extra.optString("workspace"),
        ),
        state = extra.optString("state").ifBlank { APPROVAL_PENDING },
        note = extra.optString("note"),
    )
}

/** Esito della chiamata a `POST /api/jobs/{id}/approval`. */
sealed class ApprovalResult {
    data class Sent(val approved: Boolean) : ApprovalResult()

    /** La richiesta non è più in attesa (409): decisa altrove o scaduta. */
    object Stale : ApprovalResult()

    /** Richiesta non trovata sul server (404). */
    object Missing : ApprovalResult()

    data class Failed(val message: String) : ApprovalResult()
}

/** Traduce la risposta HTTP del server in esito o in messaggio d'errore. */
fun readApprovalResponse(code: Int, body: JSONObject, approved: Boolean): ApprovalResult = when {
    code in 200..299 -> ApprovalResult.Sent(approved)
    code == 409 -> ApprovalResult.Stale
    code == 404 -> ApprovalResult.Missing
    else -> ApprovalResult.Failed(
        body.optString("error").ifBlank { "Invio non riuscito (codice $code)." },
    )
}
