package com.museholder.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Result of an API call. Errors carry a user-facing message in Indonesian. */
sealed class ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>()
    data class Err(val message: String) : ApiResult<Nothing>()
}

/**
 * Cookie-based client for the Muse chat API (MusangAPI pattern).
 *
 * Every request sends the account's session cookie as a `Cookie` header to
 * [MuseApiConfig.BASE_URL] only, over HTTPS. The cookie value is never
 * logged and never stored anywhere by this class.
 *
 * All calls are best-effort: the endpoints are placeholders (see
 * [MuseApiConfig]) and the response parsing is lenient on purpose, so a
 * changed API shape fails with a clear message instead of crashing.
 */
class MuseApiClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(MuseApiConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(MuseApiConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    /** Send one message and return the assistant's reply text. */
    suspend fun sendMessage(
        account: Account,
        text: String,
        conversationId: String? = null
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("message", text)
                if (conversationId != null) put("conversation_id", conversationId)
            }.toString()

            val request = Request.Builder()
                .url(MuseApiConfig.BASE_URL + MuseApiConfig.SEND_MESSAGE_PATH)
                .header("Cookie", account.sessionCookie)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("User-Agent", MuseApiConfig.USER_AGENT)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            http.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext ApiResult.Err(
                        "Server menjawab ${response.code}. Endpoint API mungkin sudah berubah — " +
                            "coba buka lewat Web."
                    )
                }
                val reply = extractReply(raw)
                    ?: return@withContext ApiResult.Err(
                        "Respons server tidak bisa dibaca. Endpoint API mungkin sudah berubah — " +
                            "coba buka lewat Web."
                    )
                ApiResult.Ok(reply)
            }
        } catch (e: Exception) {
            ApiResult.Err("Tidak bisa terhubung: ${e.message ?: "kesalahan jaringan"}")
        }
    }

    /** List the account's conversations (best-effort; empty list on any failure). */
    suspend fun fetchConversations(account: Account): ApiResult<List<ConversationSummary>> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(MuseApiConfig.BASE_URL + MuseApiConfig.CONVERSATIONS_PATH)
                    .header("Cookie", account.sessionCookie)
                    .header("Accept", "application/json")
                    .header("User-Agent", MuseApiConfig.USER_AGENT)
                    .get()
                    .build()

                http.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext ApiResult.Err("Server menjawab ${response.code}.")
                    }
                    ApiResult.Ok(parseConversations(raw))
                }
            } catch (e: Exception) {
                ApiResult.Err("Tidak bisa terhubung: ${e.message ?: "kesalahan jaringan"}")
            }
        }

    /** Try several common JSON shapes for the assistant's reply text. */
    private fun extractReply(raw: String): String? {
        return try {
            val json = JSONObject(raw)
            val keys = listOf("reply", "message", "text", "content", "answer")
            keys.firstNotNullOfOrNull { key ->
                json.optString(key).takeIf { it.isNotBlank() }
            } ?: json.optJSONObject("data")?.let { data ->
                keys.firstNotNullOfOrNull { key ->
                    data.optString(key).takeIf { it.isNotBlank() }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseConversations(raw: String): List<ConversationSummary> {
        return try {
            val root = JSONObject(raw)
            val arr: JSONArray? = when {
                root.has("conversations") -> root.optJSONArray("conversations")
                root.has("data") -> root.optJSONArray("data")
                else -> null
            } ?: return emptyList()
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ConversationSummary(
                    id = o.optString("id"),
                    title = o.optString("title").ifBlank { "Obrolan" },
                    preview = o.optString("preview"),
                    updatedAtMillis = o.optLong("updated_at")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
