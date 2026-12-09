package com.museholder.app.data

import java.util.UUID

/**
 * One Muse account managed by this app.
 *
 * The [sessionCookie] is the raw session cookie the user pastes in the
 * "Tambah Akun" screen. It is stored ONLY in EncryptedSharedPreferences
 * (see [AccountStore]) and is NEVER logged, NEVER shown in the UI, and
 * NEVER sent anywhere except to Muse's own hosts over HTTPS.
 *
 * Treat a session cookie like a password: anyone who has it can act as
 * the account. Do not share it and do not paste it into any chat.
 *
 * Per-account network settings (both nullable = use the system default):
 * - [timezone]: an IANA time-zone id (e.g. "Asia/Jakarta") that the
 *   account's WebView pretends to be in. Null means the system time zone.
 * - [proxy]: "http://host:port" or "socks5://[user:pass@]host:port".
 *   Used by the app's HTTP/API connections to hide the user's real IP.
 *   Null means the system network. The proxy string can contain a
 *   password, so it is never shown in [toString] and never logged.
 */
data class Account(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val sessionCookie: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastChatPreview: String = "",
    val lastChatAtMillis: Long = 0L,
    val taskCount: Int = 0,
    val tasksDone: Int = 0,
    val timezone: String? = null,
    val proxy: String? = null
) {
    /** Deliberately leaves the cookie and proxy out so an Account can never leak them via logs. */
    override fun toString(): String =
        "Account(id=$id, displayName=$displayName, createdAtMillis=$createdAtMillis, " +
            "lastChatPreview=$lastChatPreview, lastChatAtMillis=$lastChatAtMillis, " +
            "taskCount=$taskCount, tasksDone=$tasksDone, timezone=$timezone)"
}

/** One chat message stored locally on the device. */
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" | "assistant" | "system"
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

/** One conversation/thread of an account (best-effort, from the API). */
data class ConversationSummary(
    val id: String,
    val title: String,
    val preview: String = "",
    val updatedAtMillis: Long = 0L
)

/** One task of an agent, shown on the dashboard. */
data class TaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val done: Boolean = false
)
