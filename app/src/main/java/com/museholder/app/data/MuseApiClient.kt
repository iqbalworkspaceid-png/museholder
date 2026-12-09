package com.museholder.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
 * Each call opens a fresh gateway for the account and closes it when
 * done: a gateway is bound to one VM and its Noise decrypt is stateful,
 * so sharing one connection across concurrent sends (e.g. group chat)
 * would corrupt it.
 *
 * If a call fails, the app offers the WebView fallback, which uses the
 * real Muse web app and always works as long as the cookie is valid.
 */
class MuseApiClient {

    /** Send one message and return the assistant's reply text. */
    suspend fun sendMessage(
        account: Account,
        text: String,
        conversationId: String? = null
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        try {
            // Per-account client: honours the account's proxy (if any),
            // otherwise plain system network. See AccountNetwork.
            val gateway = MuseGateway.connect(AccountNetwork.clientForAccount(account), account)
            gateway.use {
                val reply = it.sendChatMessage(
                    text = text,
                    sessionId = conversationId,
                    nodeId = MuseGateway.nodeIdFor(account)
                )
                ApiResult.Ok(reply)
            }
        } catch (e: MuseAuth.AuthException) {
            ApiResult.Err(
                "Sesi akun ini sudah tidak berlaku. Hapus akun lalu tambah lagi " +
                    "dengan cookie baru."
            )
        } catch (e: MuseAuth.VmUnavailableException) {
            ApiResult.Err("Server Muse belum siap (VM lagi restart). Coba lagi sebentar lagi.")
        } catch (e: MuseGateway.GatewayException) {
            if (e.status == 404) {
                ApiResult.Err("Obrolan ini sudah tidak ada. Coba buka lewat Web.")
            } else {
                ApiResult.Err("Server Muse menjawab ${e.status}. Coba buka lewat Web.")
            }
        } catch (e: MuseGateway.TimeoutException) {
            ApiResult.Err("${e.message}. Coba cek lewat Web.")
        } catch (e: MuseGateway.HandshakeException) {
            ApiResult.Err("${e.message}. Coba buka lewat Web.")
        } catch (e: Exception) {
            ApiResult.Err("Tidak bisa terhubung: ${e.message ?: "kesalahan jaringan"}")
        }
    }

    /**
     * List the account's conversations (best-effort; empty list on any failure).
     */
    suspend fun fetchConversations(account: Account): ApiResult<List<ConversationSummary>> =
        withContext(Dispatchers.IO) {
            try {
                val gateway = MuseGateway.connect(AccountNetwork.clientForAccount(account), account)
                gateway.use { ApiResult.Ok(it.listSessions()) }
            } catch (_: Exception) {
                ApiResult.Ok(emptyList())
            }
        }
}
