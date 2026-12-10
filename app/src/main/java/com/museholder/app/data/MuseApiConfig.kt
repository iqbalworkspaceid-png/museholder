package com.museholder.app.data

/**
 * All Muse endpoints and network settings in one place.
 *
 * Muse has no official public REST API for chat. The web app authenticates
 * over HTTPS and then talks to the personal VM gateway over an encrypted
 * Noise WebSocket (see [MuseGateway]). The endpoints below are the real
 * ones, derived from the public muse-cli project
 * (https://github.com/nikships/muse-cli, docs/PROTOCOL.md), which itself
 * derived them from the Muse web app's client bundle and verified them live.
 *
 * - HTTPS (browser headers required, otherwise 403):
 *   POST /api/auth/check  -> {access_token}
 *   GET  /api/session     -> {status, vm_id, vm_state}
 *   POST /api/hatch/token -> {token} (gateway auth token)
 *   POST /api/hatch/vm/wake -> wakes a sleeping VM (403 when already
 *   running is NORMAL, not an error)
 * - WebSocket: wss://hatch.metaaivm.com/v1/noise?vm_id=..&auth_token=..
 *   Noise_XX_25519_AESGCM_SHA256, then protobuf envelopes carrying the
 *   application requests (chat.stream, chat.history, sessions.list, ...).
 *
 * These are internal, unversioned APIs and can change without notice. If
 * calls start failing, re-derive them from a fresh muse.ai client bundle.
 * The WebView fallback (WebViewScreen) uses the real Muse web app and
 * always works as long as the cookie is valid.
 */
object MuseApiConfig {

    /** Base host of the Muse web app. Cookies are sent ONLY to this host. */
    const val BASE_URL = "https://muse.ai"

    /** The Muse web chat, opened in the in-app WebView as a fallback. */
    const val WEB_CHAT_URL = "https://muse.ai"

    /** POST — empty body, returns {access_token}. */
    const val AUTH_CHECK_PATH = "/api/auth/check"

    /** GET — returns {status, vm_id, vm_state}. */
    const val SESSION_PATH = "/api/session"

    /** POST — body {vmAddress, vmName}, returns {token}. */
    const val HATCH_TOKEN_PATH = "/api/hatch/token"

    /** POST — body {vm_id, retry_count, connect_attempt_id}. */
    const val VM_WAKE_PATH = "/api/hatch/vm/wake"

    /** Shared Noise gateway host (NOT the per-VM host). */
    const val GATEWAY_HOST = "hatch.metaaivm.com"

    /** Noise protocol the gateway speaks. */
    const val NOISE_PROTOCOL = "Noise_XX_25519_AESGCM_SHA256"

    /** App id the web client sends on the gateway WebSocket URL. */
    const val GATEWAY_APP_ID = "hatch-web"

    const val CONNECT_TIMEOUT_SECONDS = 30L
    const val READ_TIMEOUT_SECONDS = 60L

    /** Time allowed for the WebSocket upgrade + Noise handshake. */
    const val GATEWAY_CONNECT_TIMEOUT_SECONDS = 20L

    /** Per-request timeout inside the Noise tunnel (route default is 30 s). */
    const val GATEWAY_REQUEST_TIMEOUT_SECONDS = 30L

    /**
     * A desktop Chrome user agent. Muse's HTTPS endpoints reject requests
     * without browser Sec-Fetch-* headers with 403, so every HTTPS call
     * also sends those headers (see [MuseAuth]).
     */
    const val USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

    /**
     * User agent Chrome Android generik TANPA model perangkat, untuk
     * WebView saat "Samarkan perangkat" menyala. Tampilannya tetap
     * situs seluler (bukan desktop), tapi Meta tidak lagi melihat
     * model HP (misalnya "POCO F3") di daftar sesi login.
     */
    const val GENERIC_MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"
}
