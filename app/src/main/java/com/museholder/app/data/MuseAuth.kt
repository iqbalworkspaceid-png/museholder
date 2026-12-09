package com.museholder.app.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID

/**
 * HTTPS authentication against muse.ai, mirroring muse-cli's gateway.py.
 *
 * Every call sends full browser headers (User-Agent, Referer, Origin and
 * Sec-Fetch-*): Muse answers POSTs without them with 403. The account's
 * session cookie is sent as-is as the `Cookie` header and is never logged.
 *
 * Flow: [fetchSessionInfo] (discovers vm_id) -> [fetchAccessToken] ->
 * [fetchHatchToken] (gateway token for the Noise WebSocket URL).
 * [wakeVm] is only called when the gateway WebSocket upgrade fails with
 * 502/503/504; a 403 from wake means the VM is already running and is
 * NORMAL, not an error.
 */
object MuseAuth {

    private val JSON = "application/json".toMediaType()

    /** Session cookie expired / rejected by the server. */
    class AuthException(message: String) : Exception(message)

    /** The personal VM is down/restarting (no vm_id in /api/session). */
    class VmUnavailableException(message: String) : Exception(message)

    data class SessionInfo(val vmId: String, val status: String)

    private fun hatchHeaders(cookie: String, accessToken: String? = null): Request.Builder {
        val b = Request.Builder()
            .header("User-Agent", MuseApiConfig.USER_AGENT)
            .header("Referer", "https://muse.ai/")
            .header("Origin", "https://muse.ai")
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("Cookie", cookie)
        if (accessToken != null) b.header("Authorization", "Bearer $accessToken")
        return b
    }

    /** POST /api/auth/check with an empty body -> {access_token}. */
    fun fetchAccessToken(http: OkHttpClient, cookie: String): String {
        val request = hatchHeaders(cookie)
            .url(MuseApiConfig.BASE_URL + MuseApiConfig.AUTH_CHECK_PATH)
            .post(ByteArray(0).toRequestBody(JSON))
            .build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (response.code != 200) {
                throw AuthException("auth/check -> ${response.code}")
            }
            return JSONObject(raw).optString("access_token")
                .takeIf { it.isNotBlank() }
                ?: throw AuthException("auth/check tidak mengembalikan access_token")
        }
    }

    /** GET /api/session -> {status, vm_id, vm_state}. */
    fun fetchSessionInfo(http: OkHttpClient, cookie: String): SessionInfo {
        val request = hatchHeaders(cookie)
            .url(MuseApiConfig.BASE_URL + MuseApiConfig.SESSION_PATH)
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (response.code != 200) {
                throw AuthException("api/session -> ${response.code}")
            }
            val json = try {
                JSONObject(raw)
            } catch (_: Exception) {
                throw AuthException("api/session mengembalikan bukan JSON")
            }
            val vmId = json.optString("vm_id")
            if (vmId.isBlank()) {
                throw VmUnavailableException(
                    "VM tidak tersedia (${json.optString("status")}); coba lagi sebentar lagi"
                )
            }
            return SessionInfo(vmId = vmId, status = json.optString("status"))
        }
    }

    /** POST /api/hatch/token -> {token} (the gateway auth token). */
    fun fetchHatchToken(
        http: OkHttpClient,
        cookie: String,
        accessToken: String,
        vmId: String
    ): String {
        val body = JSONObject().apply {
            put("vmAddress", "wss://$vmId.metaaivm.com/")
            put("vmName", vmId)
        }.toString()
        val request = hatchHeaders(cookie, accessToken)
            .url(MuseApiConfig.BASE_URL + MuseApiConfig.HATCH_TOKEN_PATH)
            .post(body.toRequestBody(JSON))
            .build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (response.code != 200) {
                throw AuthException("hatch/token -> ${response.code}")
            }
            return JSONObject(raw).optString("token")
                .takeIf { it.isNotBlank() }
                ?: throw AuthException("hatch/token tidak mengembalikan token")
        }
    }

    /**
     * POST /api/hatch/vm/wake. Returns the HTTP status code; any code is
     * acceptable here (403 = VM already running). The caller retries the
     * WebSocket connect afterwards.
     */
    fun wakeVm(
        http: OkHttpClient,
        cookie: String,
        accessToken: String,
        vmId: String
    ): Int {
        val body = JSONObject().apply {
            put("vm_id", vmId)
            put("retry_count", 0)
            put("connect_attempt_id", UUID.randomUUID().toString())
        }.toString()
        val request = hatchHeaders(cookie, accessToken)
            .url(MuseApiConfig.BASE_URL + MuseApiConfig.VM_WAKE_PATH)
            .post(body.toRequestBody(JSON))
            .build()
        http.newCall(request).execute().use { response ->
            // Drain the body so the connection can be reused.
            response.body?.string()
            return response.code
        }
    }
}
