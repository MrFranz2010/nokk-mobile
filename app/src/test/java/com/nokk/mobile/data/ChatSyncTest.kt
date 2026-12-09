package com.nokk.mobile.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSyncTest {

    private fun chat(
        id: String,
        updatedAt: Long,
        messages: List<ChatMessage> = listOf(ChatMessage("user", "ciao")),
    ) = Conversation(id = id, title = "Chat $id", messages = messages, updatedAt = updatedAt)

    @Test
    fun `la versione del server più recente vince`() {
        val local = listOf(chat("a", 1_000))
        val remote = listOf(chat("a", 2_000))
        val result = mergeChats(local, remote, "a")
        assertEquals(2_000L, result.conversations.single().updatedAt)
        assertTrue(result.upload.isEmpty())
    }

    @Test
    fun `la versione locale più recente resta e viene caricata`() {
        val local = listOf(chat("a", 3_000))
        val remote = listOf(chat("a", 2_000))
        val result = mergeChats(local, remote, "a")
        assertEquals(3_000L, result.conversations.single().updatedAt)
        assertEquals(listOf("a"), result.upload.map { it.id })
    }

    @Test
    fun `le chat nate sul telefono vengono caricate`() {
        val local = listOf(chat("nuova", 4_000))
        val remote = listOf(chat("web", 2_000))
        val result = mergeChats(local, remote, "nuova")
        assertEquals(listOf("nuova"), result.upload.map { it.id })
        assertEquals(2, result.conversations.size)
    }

    @Test
    fun `le chat vuote non vengono caricate`() {
        val local = listOf(chat("vuota", 5_000, emptyList()))
        val result = mergeChats(local, emptyList(), "vuota")
        assertTrue(result.upload.isEmpty())
    }

    @Test
    fun `l'ordine mette prima la chat più recente`() {
        val local = listOf(chat("vecchia", 1_000))
        val remote = listOf(chat("nuova", 9_000))
        val result = mergeChats(local, remote, "vecchia")
        assertEquals(listOf("nuova", "vecchia"), result.conversations.map { it.id })
        assertEquals("vecchia", result.activeId)
    }

    @Test
    fun `la chat aperta resta aperta`() {
        val local = listOf(chat("a", 1_000), chat("b", 2_000))
        val remote = listOf(chat("c", 3_000))
        val result = mergeChats(local, remote, "b")
        assertEquals("b", result.activeId)
    }

    @Test
    fun `le chat solo locali non spariscono e restano aperte`() {
        val local = listOf(chat("a", 1_000))
        val remote = listOf(chat("b", 3_000))
        val result = mergeChats(local, remote, "a")
        assertEquals(2, result.conversations.size)
        assertEquals("a", result.activeId)
        assertEquals(listOf("a"), result.upload.map { it.id })
    }

    @Test
    fun `al primo accesso si apre la chat più recente del server`() {
        val local = listOf(chat("vuota", 9_000, emptyList()))
        val remote = listOf(chat("web", 2_000), chat("web2", 4_000))
        val result = mergeChats(local, remote, "vuota")
        assertEquals("web2", result.activeId)
    }

    @Test
    fun `una chat cancellata dal web sparisce anche dal telefono`() {
        val local = listOf(chat("a", 1_000), chat("b", 2_000))
        val result = mergeChats(
            local = local,
            remote = listOf(chat("b", 2_000)),
            activeId = "a",
            syncedIds = setOf("a", "b"),
        )
        assertEquals(listOf("b"), result.conversations.map { it.id })
        assertEquals(setOf("a"), result.removedIds)
        assertEquals("b", result.activeId)
    }

    @Test
    fun `una chat mai sincronizzata non viene cancellata`() {
        val local = listOf(chat("nuova", 1_000))
        val result = mergeChats(local, emptyList(), "nuova")
        assertEquals(1, result.conversations.size)
        assertTrue(result.removedIds.isEmpty())
        assertEquals(listOf("nuova"), result.upload.map { it.id })
    }

    @Test
    fun `una cancellazione in attesa non riporta in vita la chat`() {
        val result = mergeChats(
            local = listOf(chat("c", 1_000)),
            remote = listOf(chat("b", 3_000), chat("c", 1_000)),
            activeId = "c",
            syncedIds = setOf("c"),
            pendingDeletes = setOf("b"),
        )
        assertEquals(listOf("c"), result.conversations.map { it.id })
    }

    @Test
    fun `il payload usa i secondi e conserva gli extra`() {
        val extra = JSONObject().put("artifacts", JSONObject().put("file", "report.pdf")).toString()
        val conversation = Conversation(
            id = "0123456789abcdef0123456789abcdef",
            title = "Titolo",
            messages = listOf(ChatMessage("assistant", "ecco", extra)),
            updatedAt = 1_700_000_000_000,
        )
        val payload = chatPayload(conversation)
        assertEquals(1_700_000_000.0, payload.getDouble("updated_at"), 0.0001)
        val message = payload.getJSONArray("messages").getJSONObject(0)
        assertEquals("assistant", message.getString("role"))
        assertEquals("ecco", message.getString("content"))
        assertEquals("report.pdf", message.getJSONObject("artifacts").getString("file"))
    }

    @Test
    fun `il payload taglia titolo e messaggi oltre i limiti`() {
        val longText = "x".repeat(MAX_CHAT_MESSAGE_CHARS + 50)
        val messages = (1..MAX_CHAT_MESSAGES + 20).map { ChatMessage("user", longText) }
        val payload = chatPayload(
            Conversation(id = "a", title = "t".repeat(MAX_CHAT_TITLE + 20), messages = messages, updatedAt = 0),
        )
        assertEquals(MAX_CHAT_TITLE, payload.getString("title").length)
        assertEquals(MAX_CHAT_MESSAGES, payload.getJSONArray("messages").length())
        assertEquals(
            MAX_CHAT_MESSAGE_CHARS,
            payload.getJSONArray("messages").getJSONObject(0).getString("content").length,
        )
    }

    @Test
    fun `il payload rifiuta i ruoli che il server non conosce`() {
        val payload = chatPayload(
            Conversation(
                id = "a",
                messages = listOf(ChatMessage("system", "ignorami"), ChatMessage("user", "ciao")),
            ),
        )
        assertEquals(1, payload.getJSONArray("messages").length())
    }

    @Test
    fun `messageExtra tiene solo artefatti e allegati`() {
        val message = JSONObject()
            .put("role", "assistant")
            .put("content", "testo")
            .put("artifacts", JSONObject().put("file", "a.pdf"))
            .put("attachments", JSONObject().put("name", "b.png"))
            .put("altro", "da scartare")
        val extra = JSONObject(messageExtra(message))
        assertTrue(extra.has("artifacts"))
        assertTrue(extra.has("attachments"))
        assertFalse(extra.has("altro"))
        assertEquals("", messageExtra(JSONObject().put("role", "user")))
    }
}
