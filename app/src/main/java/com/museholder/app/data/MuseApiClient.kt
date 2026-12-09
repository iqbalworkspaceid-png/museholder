package com.museholder.app.data

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.jvm.Volatile

/** Result of an API call. Errors carry a user-facing message in Indonesian. */
sealed class ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>()
    data class Err(val message: String) : ApiResult<Nothing>()
}

/**
 * Cookie-based client for the Muse chat API.
 *
 * Muse has no plain HTTP REST endpoint for chat: messages travel through
 * the personal VM gateway over an encrypted Noise WebSocket (see
 * [MuseGateway]). Every call sends the account's session cookie as a
 * `Cookie` header to Muse's own hosts only, over HTTPS. The cookie value
 * is never logged and never stored anywhere by this class.
 *
 * One gateway per account is KEPT OPEN and reused across sends: the user
 * logs in once and the same connection carries every later message, so
 * only the first message pays the login + handshake cost. Sends for the
 * same account are serialised with a per-account Mutex, because a
 * gateway's Noise decrypt is stateful and concurrent readers corrupt
 * it. Group chat is safe by construction: each member is a different
 * account with its own gateway.
 *
 * If a connection dies (proxy drop, network change, idle socket closed
 * by the server), the next send reconnects by itself when [autoReconnect]
 * is on (the default): a failure that happened before the message was
 * sent is retried once on a fresh gateway; a failure after the message
 * was sent is reported honestly instead of risking a double send. When
 * [autoReconnect] is off (mode MANUAL in Pengaturan), the app does not
 * retry on its own — the user taps "Sambungkan ulang" in the chat
 * screen, which calls [reconnect]. A dead gateway is always dropped,
 * so the following message starts clean.
 *
 * If a call fails, the app offers the WebView fallback, which uses the
 * real Muse web app and always works as long as the cookie is valid.
 */
class MuseApiClient {

    /**
     * Whether sends retry once on a fresh gateway after a connection
     * failure. Set from Pengaturan (mode Otomatis/Manual). Read on IO
     * threads, so it is volatile.
     */
    @Volatile
    var autoReconnect: Boolean = true

    // One open gateway per account id, plus one lock per account id.
    private val gateways = ConcurrentHashMap<String, MuseGateway>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun lockFor(accountId: String): Mutex =
        locks.getOrPut(accountId) { Mutex() }

    /** Returns the account's live gateway, opening one when needed. */
    private fun gatewayFor(account: Account): MuseGateway {
        gateways[account.id]?.let { return it }
        val fresh = MuseGateway.connect(AccountNetwork.clientForAccount(account), account)
        val existing = gateways.putIfAbsent(account.id, fresh)
        if (existing != null) {
            // Another thread connected first; close the spare.
            try {
                fresh.close()
            } catch (_: Exception) {
            }
            return existing
        }
        return fresh
    }

    /** Drops the account's gateway (closing the socket) so the next call reconnects. */
    private fun dropGateway(accountId: String) {
        gateways.remove(accountId)?.let { gateway ->
            try {
                gateway.close()
            } catch (_: Exception) {
            }
        }
    }

    /** A failure of the connection itself (as opposed to a server answer). */
    private fun isConnectionFailure(e: Exception): Boolean =
        e is MuseGateway.HandshakeException ||
            e is MuseGateway.TimeoutException ||
            e is IOException

    /** The account's proxy (if any) is the likely cause of a dead connection. */
    private fun proxyHint(account: Account): String =
        if (account.proxy.isNullOrBlank()) {
            ""
        } else {
            " Proxy akun ini mungkin mati — cek proxy-nya, atau kosongkan kolom proxy biar pakai jaringan biasa."
        }

    /**
     * Send one message and return the assistant's reply text.
     *
     * When [onPartial] is given, it is called on the main thread every
     * time a new piece of the reply arrives, so the UI can stream the
     * answer like the web does.
     */
    suspend fun sendMessage(
        account: Account,
        text: String,
        conversationId: String? = null,
        onPartial: ((String) -> Unit)? = null
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        lockFor(account.id).withLock {
            // Partial callbacks arrive on this IO thread; hand them to the
            // main thread so the caller can touch UI state safely.
            val mainPartial: ((String) -> Unit)? = onPartial?.let { cb ->
                { partial: String -> mainHandler.post { cb(partial) } }
            }
            try {
                sendOnce(account, text, conversationId, mainPartial)
            } catch (e: Exception) {
                // In MANUAL mode there is no automatic retry: the user
                // reconnects by tapping "Sambungkan ulang" instead.
                val retryBlock: (() -> ApiResult<String>)? = if (autoReconnect) {
                    {
                        // One retry on a fresh gateway, but ONLY when the
                        // message was never sent. If chat.stream already
                        // fired, a retry would send the message twice. A
                        // missing gateway means connect itself failed, so a
                        // retry is safe there too.
                        val gateway = gateways[account.id]
                        val neverSent = gateway == null || !gateway.streamOpened
                        if (neverSent && isConnectionFailure(e)) {
                            dropGateway(account.id)
                            sendOnce(account, text, conversationId, mainPartial)
                        } else {
                            throw e
                        }
                    }
                } else {
                    null
                }
                handleSendError(account, e, retried = false, retry = retryBlock)
            }
        }
    }

    /** One send attempt on the account's (possibly freshly opened) gateway. */
    private fun sendOnce(
        account: Account,
        text: String,
        conversationId: String?,
        onPartial: ((String) -> Unit)?
    ): ApiResult<String> {
        val gateway = gatewayFor(account)
        val reply = gateway.sendChatMessage(
            text = text,
            sessionId = conversationId,
            nodeId = MuseGateway.nodeIdFor(account),
            onPartial = onPartial
        )
        return ApiResult.Ok(reply)
    }

    /**
     * Maps a send failure to an [ApiResult.Err]. When [retry] is given it
     * runs once for retryable failures; a second failure is mapped too.
     */
    private fun handleSendError(
        account: Account,
        e: Exception,
        retried: Boolean,
        retry: (() -> ApiResult<String>)?
    ): ApiResult<String> {
        when (e) {
            is MuseAuth.AuthException -> {
                return ApiResult.Err(
                    "Sesi akun ini sudah tidak berlaku. Hapus akun lalu tambah lagi " +
                        "dengan cookie baru."
                )
            }
            is MuseAuth.VmUnavailableException -> {
                return ApiResult.Err("Server Muse belum siap (VM lagi restart). Coba lagi sebentar lagi.")
            }
            is MuseGateway.GatewayException -> {
                if (e.status == 401 || e.status == 403) {
                    return ApiResult.Err(
                        "Sesi akun ini sudah tidak berlaku (server menolak). Hapus akun lalu " +
                            "tambah lagi dengan cookie baru."
                    )
                }
                if (e.status == 404) {
                    return ApiResult.Err("Obrolan ini sudah tidak ada. Coba buka lewat Web.")
                }
                return ApiResult.Err("Server Muse menjawab ${e.status}. Coba buka lewat Web.")
            }
            else -> {
                // The 5-minute "no reply yet" timeout: the message WAS
                // sent and the connection may still be fine. Never
                // auto-retry; the user checks the web instead.
                if (e is MuseGateway.TimeoutException &&
                    e.message?.contains("belum membalas") == true
                ) {
                    return ApiResult.Err("${e.message}. Coba cek lewat Web.")
                }
                if (isConnectionFailure(e)) {
                    // Remember whether the message went out BEFORE
                    // dropping the gateway: a dead gateway is dropped
                    // either way so the next message starts clean.
                    val sentAlready = gateways[account.id]?.streamOpened == true
                    dropGateway(account.id)
                    if (!retried && retry != null) {
                        return try {
                            retry()
                        } catch (retryError: Exception) {
                            handleSendError(account, retryError, retried = true, retry = null)
                        }
                    }
                    return if (sentAlready) {
                        ApiResult.Err(
                            "Koneksi putus saat menunggu balasan. Pesan mungkin sudah " +
                                "terkirim — cek lewat Web dulu sebelum kirim ulang." +
                                proxyHint(account)
                        )
                    } else if (!autoReconnect) {
                        ApiResult.Err(
                            "Koneksi putus. Pencet tombol \"Sambungkan ulang\" di bawah " +
                                "begitu proxy sudah normal lagi.${proxyHint(account)}"
                        )
                    } else {
                        ApiResult.Err(
                            "Koneksi putus dan tidak bisa nyambung ulang. " +
                                "Coba kirim lagi sebentar lagi.${proxyHint(account)}"
                        )
                    }
                }
                return ApiResult.Err("Tidak bisa terhubung: ${e.message ?: "kesalahan jaringan"}")
            }
        }
    }

    /**
     * Reconnect on demand: drop the account's current gateway (if any)
     * and open a fresh one (login + Noise handshake) with the stored
     * cookie. This is what the "Sambungkan ulang" button calls after a
     * proxy drop. Returns Ok on a live connection, Err with a
     * user-facing message otherwise.
     */
    suspend fun reconnect(account: Account): ApiResult<Unit> =
        withContext(Dispatchers.IO) {
            lockFor(account.id).withLock {
                dropGateway(account.id)
                try {
                    gatewayFor(account)
                    ApiResult.Ok(Unit)
                } catch (e: Exception) {
                    dropGateway(account.id)
                    when (e) {
                        is MuseAuth.AuthException -> ApiResult.Err(
                            "Sesi akun ini sudah tidak berlaku. Hapus akun lalu tambah lagi " +
                                "dengan cookie baru."
                        )
                        is MuseAuth.VmUnavailableException -> ApiResult.Err(
                            "Server Muse belum siap (VM lagi restart). Coba lagi sebentar lagi."
                        )
                        is MuseGateway.GatewayException -> {
                            if (e.status == 401 || e.status == 403) {
                                ApiResult.Err(
                                    "Sesi akun ini sudah tidak berlaku (server menolak). Hapus " +
                                        "akun lalu tambah lagi dengan cookie baru."
                                )
                            } else {
                                ApiResult.Err("Server Muse menjawab ${e.status}. Coba buka lewat Web.")
                            }
                        }
                        else -> ApiResult.Err(
                            "Tidak bisa nyambung ulang: ${e.message ?: "kesalahan jaringan"}." +
                                proxyHint(account)
                        )
                    }
                }
            }
        }

    /**
     * List the account's conversations (best-effort; empty list on any failure).
     * Reuses the account's persistent gateway like sends do.
     */
    suspend fun fetchConversations(account: Account): ApiResult<List<ConversationSummary>> =
        withContext(Dispatchers.IO) {
            lockFor(account.id).withLock {
                try {
                    val gateway = gatewayFor(account)
                    ApiResult.Ok(gateway.listSessions())
                } catch (e: Exception) {
                    if (isConnectionFailure(e)) dropGateway(account.id)
                    ApiResult.Ok(emptyList())
                }
            }
        }
}
