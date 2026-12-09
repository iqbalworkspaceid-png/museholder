package com.museholder.app.data

/**
 * All Muse endpoints and network settings in one place.
 *
 * IMPORTANT — best effort: Muse has no official public API for third-party
 * apps. The paths below follow the pattern used by cookie-based bridges
 * (MusangAPI / muse2api): the session cookie is sent as a `Cookie` header
 * to the same endpoints the Muse web app calls. Those endpoints are NOT
 * documented and can change at any time.
 *
 * The values here are PLACEHOLDERS to be verified against the live Muse
 * web client (open muse.ai in a browser, watch the network requests while
 * sending a chat message, and copy the real path + request shape here).
 * If a call fails, [MuseApiClient] returns a clear error and the app
 * offers the WebView fallback, which uses the real Muse web app and
 * always works as long as the cookie is valid.
 *
 * To adapt to an API change, edit only this file.
 */
object MuseApiConfig {

    /** Base host of the Muse web app. Cookies are sent ONLY to this host. */
    const val BASE_URL = "https://muse.ai"

    /** The Muse web chat, opened in the in-app WebView as a fallback. */
    const val WEB_CHAT_URL = "https://muse.ai"

    /** POST — send one chat message. PLACEHOLDER, verify before relying on it. */
    const val SEND_MESSAGE_PATH = "/api/chat/send"

    /** GET — list conversations of the account. PLACEHOLDER, verify before relying on it. */
    const val CONVERSATIONS_PATH = "/api/chat/conversations"

    const val CONNECT_TIMEOUT_SECONDS = 30L
    const val READ_TIMEOUT_SECONDS = 60L

    /** A plain browser-like user agent, so the request looks like a normal web client. */
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
}
