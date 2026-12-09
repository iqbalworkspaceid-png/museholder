package com.museholder.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local chat history, stored as one JSON file per account in the app's
 * private internal storage (no other app can read it, and it is never
 * uploaded anywhere). The API client is only used to send a message and
 * fetch the assistant's reply; the history itself stays on the device.
 */
class ChatRepository(
    private val context: Context,
    private val api: MuseApiClient = MuseApiClient()
) {

    private fun chatFile(accountId: String): File {
        val dir = File(context.filesDir, "chats").apply { if (!exists()) mkdirs() }
        return File(dir, "$accountId.json")
    }

    fun loadMessages(accountId: String): List<ChatMessage> {
        val file = chatFile(accountId)
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ChatMessage(
                    id = o.optString("id"),
                    role = o.optString("role"),
                    text = o.optString("text"),
                    timestampMillis = o.optLong("timestampMillis")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveMessages(accountId: String, messages: List<ChatMessage>) {
        try {
            val arr = JSONArray()
            messages.forEach { m ->
                arr.put(JSONObject().apply {
                    put("id", m.id)
                    put("role", m.role)
                    put("text", m.text)
                    put("timestampMillis", m.timestampMillis)
                })
            }
            chatFile(accountId).writeText(arr.toString())
        } catch (_: Exception) {
            // Local history is a convenience; a write failure must not break chatting.
        }
    }

    /**
     * Send [text] as [account], stream the reply into the chat as it
     * arrives, save the history and return it. [onProgress] is called
     * with the updated message list every time a new piece of the reply
     * arrives, so the UI can show it word by word. Returns the updated
     * message list plus an error message when the API call failed (null
     * on success).
     */
    suspend fun send(
        account: Account,
        text: String,
        onProgress: (List<ChatMessage>) -> Unit = {}
    ): Pair<List<ChatMessage>, String?> {
        val messages = loadMessages(account.id).toMutableList()
        messages += ChatMessage(role = "user", text = text)
        saveMessages(account.id, messages)
        onProgress(messages.toList())

        val replyId = java.util.UUID.randomUUID().toString()
        messages += ChatMessage(
            id = replyId,
            role = "assistant",
            text = "Menunggu jawaban..."
        )
        saveMessages(account.id, messages)
        onProgress(messages.toList())

        val updateReply: (String) -> Unit = { partial ->
            val index = messages.indexOfFirst { it.id == replyId }
            if (index >= 0) {
                messages[index] = messages[index].copy(text = partial)
                saveMessages(account.id, messages)
                onProgress(messages.toList())
            }
        }

        return when (
            val result = api.sendMessage(account, text, onPartial = updateReply)
        ) {
            is ApiResult.Ok -> {
                updateReply(result.value)
                messages to null
            }
            is ApiResult.Err -> {
                val index = messages.indexOfFirst { it.id == replyId }
                if (index >= 0) {
                    messages[index] = messages[index].copy(
                        role = "system",
                        text = "Gagal terkirim: ${result.message}"
                    )
                    saveMessages(account.id, messages)
                    onProgress(messages.toList())
                }
                messages to result.message
            }
        }
    }

    /**
     * Sambungkan ulang akun ini sekarang (login + handshake baru).
     * Dipakai tombol "Sambungkan ulang" setelah koneksi putus.
     */
    suspend fun reconnect(account: Account): ApiResult<Unit> = api.reconnect(account)

    fun clearHistory(accountId: String) {
        try {
            chatFile(accountId).delete()
        } catch (_: Exception) {
            // Ignore.
        }
    }
}
