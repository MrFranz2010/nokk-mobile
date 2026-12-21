package com.nokk.mobile.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalTest {
    private fun action() = JSONObject()
        .put("id", "act1")
        .put("command", "rm -rf build && make")
        .put("workspace", "/home/franz/nokk")

    private fun job(status: String, action: JSONObject? = null): JSONObject {
        val job = JSONObject().put("status", status)
        if (action != null) job.put("action", action)
        return job
    }

    @Test
    fun parsesRequestWhenJobIsAwaitingApproval() {
        val request = parseApprovalRequest("job1", job("awaiting_approval", action()))
        assertNotNull(request)
        assertEquals("job1", request!!.jobId)
        assertEquals("act1", request.actionId)
        assertEquals("rm -rf build && make", request.command)
        assertEquals("/home/franz/nokk", request.workspace)
    }

    @Test
    fun ignoresJobsThatAreNotWaiting() {
        assertNull(parseApprovalRequest("job1", job("running", action())))
        assertNull(parseApprovalRequest("job1", job("complete", action())))
        assertNull(parseApprovalRequest("job1", job("failed")))
        assertNull(parseApprovalRequest("", job("awaiting_approval", action())))
    }

    @Test
    fun ignoresWaitingJobWithoutValidAction() {
        assertNull(parseApprovalRequest("job1", job("awaiting_approval")))
        assertNull(parseApprovalRequest("job1", job("awaiting_approval", JSONObject().put("command", "ls"))))
        assertNull(parseApprovalRequest("job1", job("awaiting_approval", JSONObject().put("id", "  "))))
        val noCommand = parseApprovalRequest(
            "job1",
            job("awaiting_approval", JSONObject().put("id", "act2")),
        )
        assertEquals("", noCommand?.command)
    }

    @Test
    fun pendingIdsComeOnlyFromWaitingJobs() {
        val payload = JSONObject().put(
            "jobs",
            JSONArray()
                .put(JSONObject().put("id", "j1").put("status", "awaiting_approval"))
                .put(JSONObject().put("id", "j2").put("status", "running"))
                .put(JSONObject().put("id", "j3").put("status", "complete"))
                .put(JSONObject().put("id", "").put("status", "awaiting_approval"))
                .put(JSONObject().put("id", "j4").put("status", "awaiting_approval")),
        )
        assertEquals(listOf("j1", "j4"), pendingApprovalJobIds(payload))
        assertEquals(emptyList<String>(), pendingApprovalJobIds(JSONObject()))
    }

    @Test
    fun cardSurvivesMessageRoundTrip() {
        val request = ApprovalRequest("job1", "act1", "ls -la", "/tmp")
        val card = ApprovalCard(request)
        assertTrue(card.pending)
        assertEquals("In attesa di approvazione", card.outcomeLabel)
        val message = approvalMessage(card)
        assertEquals(APPROVAL_ROLE, message.role)
        val back = approvalCardFromMessage(message)
        assertEquals(card, back)
        assertNull(approvalCardFromMessage(ChatMessage("assistant", "ciao")))
        assertNull(approvalCardFromMessage(ChatMessage(APPROVAL_ROLE, "x", "non json")))
        assertNull(approvalCardFromMessage(ChatMessage(APPROVAL_ROLE, "x", JSONObject().put("job_id", "j").toString())))
    }

    @Test
    fun decidedCardShowsOutcomeInItalian() {
        val request = ApprovalRequest("job1", "act1", "ls")
        val approved = ApprovalCard(request, state = APPROVAL_APPROVED, note = decidedNote(true))
        assertFalse(approved.pending)
        assertEquals("Approvato da telefono", approved.outcomeLabel)
        assertTrue(approved.note.contains("Approvato da telefono"))
        val rejected = ApprovalCard(request, state = APPROVAL_REJECTED, note = decidedNote(false))
        assertEquals("Rifiutato da telefono", rejected.outcomeLabel)
        assertTrue(rejected.note.contains("Rifiutato da telefono"))
        val closed = ApprovalCard(request, state = APPROVAL_CLOSED, note = APPROVAL_STALE_MESSAGE)
        assertEquals("Richiesta chiusa", closed.outcomeLabel)
        // Anche dopo la decisione la scheda si rilegge dal messaggio salvato.
        assertEquals(approved, approvalCardFromMessage(approvalMessage(approved)))
    }

    @Test
    fun mapsServerResponsesToResults() {
        assertEquals(ApprovalResult.Sent(true), readApprovalResponse(200, JSONObject().put("ok", true), true))
        assertEquals(ApprovalResult.Sent(false), readApprovalResponse(200, JSONObject(), false))
        assertEquals(ApprovalResult.Stale, readApprovalResponse(409, JSONObject().put("error", "x"), true))
        assertEquals(ApprovalResult.Missing, readApprovalResponse(404, JSONObject().put("error", "x"), false))
        val withText = readApprovalResponse(500, JSONObject().put("error", "Errore interno del server."), true)
        assertTrue(withText is ApprovalResult.Failed)
        assertEquals("Errore interno del server.", (withText as ApprovalResult.Failed).message)
        val noText = readApprovalResponse(400, JSONObject(), true) as ApprovalResult.Failed
        assertTrue(noText.message.contains("400"))
        assertTrue(APPROVAL_NETWORK_ERROR.contains("rete"))
    }

    @Test
    fun approvalCardsStayOnThePhoneWhenChatIsSynced() {
        val chat = Conversation(
            id = "c1",
            title = "Chat",
            messages = listOf(
                ChatMessage("user", "esegui il comando"),
                approvalMessage(ApprovalCard(ApprovalRequest("job1", "act1", "ls -la"))),
                ChatMessage("assistant", "Fatto."),
            ),
            updatedAt = 1000L,
        )
        val messages = chatPayload(chat).getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("user", messages.getJSONObject(0).getString("role"))
        assertEquals("assistant", messages.getJSONObject(1).getString("role"))
    }
}
