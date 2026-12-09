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
     * Send [text] as [account], append the reply (or an error note), save
     * the history and return it. Returns the updated message list plus an
     * error message when the API call failed (null on success).
     */
    suspend fun send(account: Account, text: String): Pair<List<ChatMessage>, String?> {
        val messages = loadMessages(account.id).toMutableList()
        messages += ChatMessage(role = "user", text = text)
        saveMessages(account.id, messages)

        return when (val result = api.sendMessage(account, text)) {
            is ApiResult.Ok -> {
                messages += ChatMessage(role = "assistant", text = result.value)
                saveMessages(account.id, messages)
                messages to null
            }
            is ApiResult.Err -> {
                messages += ChatMessage(
                    role = "system",
                    text = "Gagal terkirim: ${result.message}"
                )
                saveMessages(account.id, messages)
                messages to result.message
            }
        }
    }

    fun clearHistory(accountId: String) {
        try {
            chatFile(accountId).delete()
        } catch (_: Exception) {
            // Ignore.
        }
    }
}
