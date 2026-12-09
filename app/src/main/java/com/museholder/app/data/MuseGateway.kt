package com.museholder.app.data

import com.southernstorm.noise.protocol.CipherState
import com.southernstorm.noise.protocol.HandshakeState
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.random.Random

/**
 * One authenticated connection to the user's personal Muse VM gateway.
 *
 * Transport (mirrors muse-cli's gateway.py):
 *  1. HTTPS auth via [MuseAuth] (session -> access token -> hatch token).
 *  2. WebSocket to wss://hatch.metaaivm.com/v1/noise?vm_id=..&auth_token=..
 *     (shared gateway host; plain TLS to the per-VM host is reset at the edge).
 *  3. Noise XX handshake (Noise_XX_25519_AESGCM_SHA256, empty payloads)
 *     using noise-java; then protobuf envelopes ([NoiseEnvelope]) carrying
 *     ApplicationRequests (chat.stream, chat.history, sessions.list, ...).
 *
 * Chat flow (mirrors muse-cli's chat.py `send`):
 *  - read the newest history `seq` BEFORE sending (a failed baseline read
 *    aborts the send: a baseline of 0 could return an old reply as new);
 *  - fire `chat.stream` (a subscription; its echo is NOT read here);
 *  - poll `chat.history` until a genuine assistant reply appears
 *    (event_name == "message.assistant", seq > baseline, no
 *    reply_to_message_id, payload.status set, non-empty display_text),
 *    then keep polling until 10 s of silence to catch follow-ups.
 *
 * All methods are BLOCKING and must be called off the main thread
 * (MuseApiClient runs them on Dispatchers.IO). One gateway serves one
 * account and is meant to be KEPT OPEN and reused across sends
 * (MuseApiClient caches one gateway per account): logging in once and
 * reusing the connection is what makes the second message fast. The
 * Noise decrypt is stateful, so a gateway must never be used by two
 * sends at the same time — MuseApiClient serialises sends per account
 * with a Mutex, and group chat uses one gateway per member account.
 * If the socket dies, the gateway is useless afterwards: close it and
 * open a fresh one (see [didSendStream] for whether a retry is safe).
 *
 * Nothing sensitive (cookies, tokens, message bodies) is ever logged.
 */
class MuseGateway private constructor(
    private val socket: WebSocket,
    private val listener: GatewaySocketListener,
    private var sender: CipherState?,
    private var receiver: CipherState?
) : Closeable {

    // -- exceptions -------------------------------------------------------

    /** The gateway answered with a non-2xx status inside the tunnel. */
    class GatewayException(message: String, val status: Int = -1) : Exception(message)

    /** A step took longer than its deadline. */
    class TimeoutException(message: String) : Exception(message)

    /** The WebSocket or the Noise handshake failed. */
    class HandshakeException(message: String) : Exception(message)

    // -- wire events ------------------------------------------------------

    private sealed class WsEvent {
        object Opened : WsEvent()
        data class Binary(val data: ByteArray) : WsEvent()
        object Closed : WsEvent()
        data class Failed(val error: Throwable, val httpStatus: Int?) : WsEvent()
    }

    private class GatewaySocketListener : WebSocketListener() {
        val events = LinkedBlockingQueue<WsEvent>()
        override fun onOpen(webSocket: WebSocket, response: Response) {
            events.put(WsEvent.Opened)
        }

        override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
            events.put(WsEvent.Binary(bytes.toByteArray()))
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            // Text frames are never expected; ignore them.
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            events.put(WsEvent.Closed)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            events.put(WsEvent.Closed)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            events.put(WsEvent.Failed(t, response?.code))
        }
    }

    private class SocketHandle(val socket: WebSocket, val listener: GatewaySocketListener)

    // -- low-level framing -------------------------------------------------

    private var nextStreamId = 1L
    private val chunkBuffers = mutableMapOf<Long, MutableMap<Int, ByteArray>>()

    private fun sendRaw(bytes: ByteArray) {
        if (!socket.send(bytes.toByteString())) {
            throw HandshakeException("WebSocket tertutup saat mengirim")
        }
    }

    /** Blocks until one binary frame arrives or the deadline passes. */
    private fun recvRaw(timeoutMs: Long): ByteArray {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) {
                throw TimeoutException("habis waktu menunggu balasan gateway")
            }
            val event = listener.events.poll(remaining, TimeUnit.MILLISECONDS)
                ?: throw TimeoutException("habis waktu menunggu balasan gateway")
            when (event) {
                is WsEvent.Binary -> return event.data
                is WsEvent.Closed -> throw HandshakeException("WebSocket ditutup server")
                is WsEvent.Failed -> throw HandshakeException(
                    "WebSocket gagal: ${event.error.message ?: "kesalahan jaringan"}"
                )
                is WsEvent.Opened -> { /* already connected; ignore */ }
            }
        }
    }

    /** Encrypts one ServiceRequest and sends it as one or more Noise frames. */
    private fun sendEnvelope(service: Int, frameBytes: ByteArray) {
        val request = NoiseEnvelope.encodeServiceRequest(service, frameBytes)
        // A Noise message holds at most 65535 bytes of plaintext; split big
        // requests into frames sharing one chunk_id (server reassembles them).
        val maxChunk = 65000
        val total = (request.size + maxChunk - 1) / maxChunk
        val chunkId = Random.nextLong()
        var offset = 0
        var index = 0
        while (offset < request.size) {
            val end = min(offset + maxChunk, request.size)
            val slice = request.copyOfRange(offset, end)
            val plain = NoiseEnvelope.TransportFrame(chunkId, index, total, slice).encode()
            val cipher = ByteArray(plain.size + 16)
            val n = senderOrThrow().encryptWithAd(ByteArray(0), plain, 0, cipher, 0, plain.size)
            sendRaw(cipher.copyOf(n))
            offset = end
            index++
        }
    }

    /**
     * Reads and decrypts frames until one complete ServiceFrame is assembled
     * (multi-chunk replies are joined by chunk_id first).
     */
    private fun readFrame(deadlineMs: Long): NoiseEnvelope.ServiceFrame {
        val deadline = System.currentTimeMillis() + deadlineMs
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) {
                throw TimeoutException("habis waktu menunggu respons gateway")
            }
            val raw = recvRaw(remaining)
            val plain = ByteArray(raw.size)
            val n = try {
                receiverOrThrow().decryptWithAd(ByteArray(0), raw, 0, plain, 0, raw.size)
            } catch (e: Exception) {
                throw HandshakeException("gagal mendekripsi balasan gateway")
            }
            val frame = NoiseEnvelope.TransportFrame.decode(plain.copyOf(n))
            val total = frame.totalChunks.takeIf { it > 0 } ?: 1
            if (total == 1) {
                return decodeServiceFrame(frame.payload)
            }
            val parts = chunkBuffers.getOrPut(frame.chunkId) { mutableMapOf() }
            parts[frame.chunkIndex] = frame.payload
            if ((0 until total).all { it in parts }) {
                chunkBuffers.remove(frame.chunkId)
                val size = parts.values.sumOf { it.size }
                val joined = ByteArray(size)
                var pos = 0
                for (i in 0 until total) {
                    val p = parts[i]!!
                    p.copyInto(joined, pos)
                    pos += p.size
                }
                return decodeServiceFrame(joined)
            }
            // Chunk incomplete; keep reading.
        }
    }

    private fun decodeServiceFrame(payload: ByteArray): NoiseEnvelope.ServiceFrame {
        val responsePayload = NoiseEnvelope.decodeServiceResponse(payload)
        return NoiseEnvelope.ServiceFrame.decode(responsePayload)
    }

    private fun senderOrThrow(): CipherState =
        sender ?: throw HandshakeException("handshake Noise belum selesai")

    private fun receiverOrThrow(): CipherState =
        receiver ?: throw HandshakeException("handshake Noise belum selesai")

    // -- request/response --------------------------------------------------

    private data class NoiseRoute(val http: String, val path: String)

    private fun routeOf(method: String): NoiseRoute = when (method) {
        "chat.stream" -> NoiseRoute("POST", "/chat/stream")
        "chat.history" -> NoiseRoute("GET", "/chat/history")
        "sessions.list" -> NoiseRoute("GET", "/api/session/list")
        else -> throw IllegalArgumentException("rute Noise tidak dikenal: $method")
    }

    /**
     * Builds an ApplicationRequest and sends it. Returns the stream id;
     * the response is read by [exchange] (for subscriptions like
     * chat.stream, the caller intentionally does NOT read the response).
     */
    private fun openRequest(
        method: String,
        query: Map<String, String>? = null,
        jsonBody: JSONObject? = null
    ): Long {
        val route = routeOf(method)
        var path = route.path
        if (route.http == "GET" && !query.isNullOrEmpty()) {
            val qs = query.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }
            path += if ("?" in path) "&$qs" else "?$qs"
        }
        val bodyBytes = if (route.http == "GET") {
            ByteArray(0)
        } else {
            jsonBody?.toString()?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
        }
        val headers = mutableListOf(
            NoiseEnvelope.Header("x-request-id", UUID.randomUUID().toString())
        )
        if (bodyBytes.isNotEmpty()) {
            headers.add(NoiseEnvelope.Header("content-type", "application/json"))
        }
        val appRequest = NoiseEnvelope.ApplicationRequest(
            verb = route.http,
            path = path,
            headers = headers,
            body = bodyBytes,
            endBody = true
        )
        val sid = nextStreamId++
        val frame = NoiseEnvelope.ServiceFrame(
            streamId = sid,
            kind = NoiseEnvelope.ServiceFrameKind.Request(appRequest)
        )
        sendEnvelope(NoiseEnvelope.Service.DAEMON, frame.encode())
        return sid
    }

    private data class ExchangeResult(
        val status: Int,
        val headers: Map<String, String>,
        val body: ByteArray
    )

    /** Sends one unary request and collects its full response body. */
    private fun exchange(
        method: String,
        query: Map<String, String>? = null,
        jsonBody: JSONObject? = null,
        timeoutMs: Long = MuseApiConfig.GATEWAY_REQUEST_TIMEOUT_SECONDS * 1000
    ): ExchangeResult {
        val sid = openRequest(method, query, jsonBody)
        val deadline = System.currentTimeMillis() + timeoutMs
        var status: Int? = null
        var headers: Map<String, String> = emptyMap()
        val bodyOut = ByteArrayOutputStream()
        val errOut = ByteArrayOutputStream()
        var done = false
        while (System.currentTimeMillis() < deadline && !done) {
            val sf = readFrame(deadline - System.currentTimeMillis())
            if (sf.streamId != sid) continue // frame of another stream (e.g. chat.stream)
            when (val kind = sf.kind) {
                is NoiseEnvelope.ServiceFrameKind.Response -> {
                    status = kind.value.status
                    headers = kind.value.headers.associate {
                        it.key.lowercase() to it.value
                    }
                    val sink = if (status in 200..299) bodyOut else errOut
                    sink.write(kind.value.body)
                    done = kind.value.endBody
                }
                is NoiseEnvelope.ServiceFrameKind.BodyChunk -> {
                    if (status != null) {
                        val sink = if (status in 200..299) bodyOut else errOut
                        sink.write(kind.value.data)
                        done = kind.value.endBody
                    }
                }
                is NoiseEnvelope.ServiceFrameKind.Reset ->
                    throw GatewayException(
                        "stream di-reset ${kind.value.code}: ${kind.value.reason}"
                    )
                is NoiseEnvelope.ServiceFrameKind.Request -> {
                    // A request frame from the server; ignore it.
                }
            }
        }
        val st = status ?: throw TimeoutException("tidak ada respons untuk $method")
        if (st !in 200..299) {
            throw GatewayException(
                "gateway status=$st: ${String(errOut.toByteArray(), Charsets.UTF_8).take(300)}",
                st
            )
        }
        if (!done) {
            throw TimeoutException("respons $method tidak selesai dalam waktu yang ditentukan")
        }
        return ExchangeResult(st, headers, bodyOut.toByteArray())
    }

    /** Unary JSON call: returns the "result" object when present, else the whole body. */
    fun callJson(
        method: String,
        query: Map<String, String>? = null,
        jsonBody: JSONObject? = null,
        timeoutMs: Long = MuseApiConfig.GATEWAY_REQUEST_TIMEOUT_SECONDS * 1000
    ): JSONObject {
        val result = exchange(method, query, jsonBody, timeoutMs)
        val raw = result.body.toString(Charsets.UTF_8)
        val json = try {
            JSONObject(raw)
        } catch (_: Exception) {
            throw GatewayException("respons bukan JSON untuk $method")
        }
        if (json.has("ok") && !json.optBoolean("ok")) {
            throw GatewayException("api error: ${json.optString("error")}")
        }
        return json.optJSONObject("result") ?: json
    }

    // -- chat ---------------------------------------------------------------

    data class ChatReply(val seq: Long, val text: String)

    private fun historyEvents(
        limit: Int,
        sessionId: String?
    ): List<JSONObject> {
        val query = mutableMapOf("limit" to limit.toString())
        if (sessionId != null) query["session_id"] = sessionId
        val d = callJson("chat.history", query = query)
        val arr = d.optJSONArray("chat_events") ?: return emptyList()
        val out = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { out.add(it) }
        }
        out.sortBy { it.optLong("seq", 0L) }
        return out
    }

    /** Newest history seq (0 when there is no history yet). */
    fun lastSeq(sessionId: String?): Long {
        val events = historyEvents(limit = 1, sessionId = sessionId)
        return events.maxOfOrNull { it.optLong("seq", 0L) } ?: 0L
    }

    /** Genuine assistant replies after [after] (excludes background pushes). */
    fun newReplies(after: Long, sessionId: String?): List<ChatReply> {
        val found = mutableListOf<ChatReply>()
        for (ev in historyEvents(limit = 15, sessionId = sessionId)) {
            if (ev.optString("event_name") != "message.assistant") continue
            val seq = ev.optLong("seq", 0L)
            if (seq <= after) continue
            // Background/proactive pushes quote another message; a genuine
            // reply leaves reply_to_message_id empty.
            if (ev.optString("reply_to_message_id").isNotBlank()) continue
            val p = ev.optJSONObject("payload") ?: continue
            if (p.optString("reply_to_message_id").isNotBlank()) continue
            if (!isTruthyStatus(p)) continue
            val text = p.optString("display_text").ifBlank { p.optString("content") }
            if (text.isBlank()) continue
            found.add(ChatReply(seq, text))
        }
        return found.sortedBy { it.seq }
    }

    private fun isTruthyStatus(payload: JSONObject): Boolean {
        if (!payload.has("status") || payload.isNull("status")) return false
        return when (val v = payload.opt("status")) {
            is Boolean -> v
            is String -> v.isNotBlank()
            null -> false
            else -> true
        }
    }

    /**
     * Sends one message and returns the assistant's reply text.
     *
     * Mirrors muse-cli: baseline seq first (a failed baseline aborts the
     * send), then fire chat.stream, then poll history until the first reply
     * and 10 s of silence afterwards (the agent often sends follow-ups).
     * [onPartial] is called on every poll that finds new text, so the UI
     * can show the reply word by word like the web does instead of
     * waiting for the whole answer.
     */
    fun sendChatMessage(
        text: String,
        sessionId: String?,
        nodeId: String,
        onPartial: ((String) -> Unit)? = null
    ): String {
        streamOpened = false
        val baseline = lastSeq(sessionId)
        val body = JSONObject().apply {
            put(
                "items",
                JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "text")
                        put("text", text)
                    })
                }
            )
            put("node_id", nodeId)
            put("capabilities", JSONObject())
            if (sessionId != null) put("session_id", sessionId)
        }
        // Subscription: the send echo arrives on this stream, but the reply
        // itself is read from history (see class docs).
        openRequest("chat.stream", jsonBody = body)
        streamOpened = true

        val waitMs = 300_000L
        val quietMs = 10_000L
        val pollMs = 800L
        var deadline = System.currentTimeMillis() + waitMs
        var seen = baseline
        val replies = mutableListOf<String>()
        var gotAny = false
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(pollMs)
            val found = try {
                newReplies(seen, sessionId)
            } catch (_: Exception) {
                continue // transient read failure: keep polling
            }
            for (r in found) {
                replies.add(r.text)
                if (r.seq > seen) seen = r.seq
            }
            if (found.isNotEmpty()) {
                gotAny = true
                deadline = System.currentTimeMillis() + quietMs
                onPartial?.invoke(replies.joinToString("\n\n"))
            }
        }
        if (!gotAny) {
            throw TimeoutException("Muse belum membalas dalam 5 menit")
        }
        return replies.joinToString("\n\n")
    }

    /**
     * True once this gateway's current send has fired chat.stream.
     * A connection failure BEFORE this is true means the message was
     * never sent, so the caller may safely reconnect and retry. A
     * failure AFTER it means the message may already be on its way:
     * retrying would send it twice, so the caller must NOT retry and
     * should tell the user to check the web instead.
     */
    @Volatile
    var streamOpened: Boolean = false
        private set

    /** Lists the account's conversations (side chats + main chat). */
    fun listSessions(): List<ConversationSummary> {
        val d = callJson("sessions.list")
        val arr = d.optJSONArray("sessions") ?: return emptyList()
        val out = mutableListOf<ConversationSummary>()
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            if (s.optBoolean("archived", false)) continue
            val id = s.optString("session_id").ifBlank { s.optString("id") }
            if (id.isBlank()) continue
            out.add(
                ConversationSummary(
                    id = id,
                    title = s.optString("title").ifBlank { "Obrolan" },
                    preview = "",
                    updatedAtMillis = s.optLong("updated_at_ms", 0L)
                )
            )
        }
        return out
    }

    override fun close() {
        try {
            socket.close(1000, null)
        } catch (_: Exception) {
        }
        try {
            sender?.destroy()
        } catch (_: Exception) {
        }
        try {
            receiver?.destroy()
        } catch (_: Exception) {
        }
        sender = null
        receiver = null
    }

    companion object {
        private const val HANDSHAKE_TIMEOUT_MS = 20_000L

        /**
         * Opens a fully authenticated gateway for [account]: HTTPS auth,
         * WebSocket upgrade (waking the VM once on 502/503/504), then the
         * Noise XX handshake. The caller must close the returned gateway.
         */
        fun connect(http: OkHttpClient, account: Account): MuseGateway {
            val cookie = account.sessionCookie
            val session = MuseAuth.fetchSessionInfo(http, cookie)
            val accessToken = MuseAuth.fetchAccessToken(http, cookie)
            val hatchToken = MuseAuth.fetchHatchToken(http, cookie, accessToken, session.vmId)
            val url = "wss://${MuseApiConfig.GATEWAY_HOST}/v1/noise" +
                "?vm_id=${URLEncoder.encode(session.vmId, "UTF-8")}" +
                "&auth_token=${URLEncoder.encode(hatchToken, "UTF-8")}" +
                "&app_id=${MuseApiConfig.GATEWAY_APP_ID}"
            val handle = openWebSocketWithRetry(http, url) {
                MuseAuth.wakeVm(http, cookie, accessToken, session.vmId)
            }
            val gateway = MuseGateway(handle.socket, handle.listener, null, null)
            try {
                gateway.doHandshake()
            } catch (e: Exception) {
                gateway.close()
                throw e
            }
            return gateway
        }

        /**
         * Stable per-account node id for chat.stream, derived from the
         * account id (muse-cli generates one random id and reuses it; the
         * server only uses it to tell sending devices apart).
         */
        fun nodeIdFor(account: Account): String {
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(account.id.toByteArray(Charsets.UTF_8))
            return hash.take(8).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        }

        private fun openWebSocketWithRetry(
            http: OkHttpClient,
            url: String,
            onRetryableFailure: () -> Unit
        ): SocketHandle {
            val deadline =
                System.currentTimeMillis() + MuseApiConfig.GATEWAY_CONNECT_TIMEOUT_SECONDS * 1000
            val delays = listOf(2000L, 3000L)
            var attempt = 0
            var woke = false
            while (true) {
                val listener = GatewaySocketListener()
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", MuseApiConfig.USER_AGENT)
                    .header("Origin", "https://muse.ai")
                    .header("Sec-Fetch-Dest", "websocket")
                    .header("Sec-Fetch-Mode", "websocket")
                    .header("Sec-Fetch-Site", "same-origin")
                    .build()
                val socket = http.newWebSocket(request, listener)
                val outcome = waitForOpen(listener, deadline)
                when (outcome) {
                    is WsEvent.Opened -> return SocketHandle(socket, listener)
                    is WsEvent.Failed -> {
                        socket.cancel()
                        val code = outcome.httpStatus
                        if (code != null && code in listOf(502, 503, 504)) {
                            if (!woke) {
                                woke = true
                                try {
                                    onRetryableFailure()
                                } catch (_: Exception) {
                                    // Waking is best-effort; the retry below decides.
                                }
                            }
                            if (attempt < delays.size &&
                                System.currentTimeMillis() + delays[attempt] < deadline
                            ) {
                                Thread.sleep(delays[attempt])
                                attempt++
                                continue
                            }
                            throw TimeoutException(
                                "gateway Muse belum siap (HTTP $code). Coba lagi sebentar lagi."
                            )
                        }
                        if (code != null && code >= 300) {
                            throw HandshakeException(
                                "gateway menolak koneksi WebSocket (HTTP $code)"
                            )
                        }
                        throw HandshakeException(
                            "tidak bisa membuka WebSocket ke gateway: " +
                                (outcome.error.message ?: "kesalahan jaringan")
                        )
                    }
                    is WsEvent.Closed -> {
                        socket.cancel()
                        throw HandshakeException("WebSocket ditutup sebelum handshake")
                    }
                    is WsEvent.Binary -> {
                        // Cannot happen before open; treat as a failed attempt.
                        socket.cancel()
                        throw HandshakeException("WebSocket mengirim data sebelum terbuka")
                    }
                    null -> {
                        socket.cancel()
                        throw TimeoutException("habis waktu membuka WebSocket ke gateway")
                    }
                }
            }
        }

        /** Waits for the Opened event (ignoring stray binary frames). Null on timeout. */
        private fun waitForOpen(
            listener: GatewaySocketListener,
            deadline: Long
        ): WsEvent? {
            while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) return null
                val event = listener.events.poll(remaining, TimeUnit.MILLISECONDS) ?: return null
                if (event is WsEvent.Binary) continue
                return event
            }
        }
    }

    // -- Noise XX handshake ---------------------------------------------------

    /**
     * Runs the Noise XX handshake over the open WebSocket (empty payloads
     * both ways, like muse-cli) and splits into transport ciphers.
     */
    private fun doHandshake() {
        val handshake = HandshakeState(
            MuseApiConfig.NOISE_PROTOCOL,
            HandshakeState.INITIATOR
        )
        try {
            handshake.localKeyPair.generateKeyPair()
            handshake.start()
            val msg1 = ByteArray(256)
            val len1 = handshake.writeMessage(msg1, 0, ByteArray(0), 0, 0)
            sendRaw(msg1.copyOf(len1))
            val msg2 = recvRaw(HANDSHAKE_TIMEOUT_MS)
            // The gateway's msg2 carries a payload (attestation data in
            // attested mode). noise-java decrypts the whole remaining
            // payload into the buffer we give readMessage; the old 16-byte
            // buffer overflowed with ShortBufferException. Give it room
            // (muse-cli's Python library sizes its buffer dynamically,
            // which is why it never hit this).
            val payload2 = ByteArray(8192)
            handshake.readMessage(msg2, 0, msg2.size, payload2, 0)
            val msg3 = ByteArray(256)
            val len3 = handshake.writeMessage(msg3, 0, ByteArray(0), 0, 0)
            sendRaw(msg3.copyOf(len3))
            val pair = handshake.split()
            sender = pair.sender
            receiver = pair.receiver
        } catch (e: HandshakeException) {
            throw e
        } catch (e: TimeoutException) {
            throw e
        } catch (e: Exception) {
            throw HandshakeException(
                "handshake Noise gagal: ${e.message ?: e.javaClass.simpleName}"
            )
        } finally {
            try {
                handshake.destroy()
            } catch (_: Exception) {
            }
        }
    }
}
