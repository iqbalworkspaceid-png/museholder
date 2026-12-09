package com.museholder.app.data

import java.util.UUID

/**
 * One group chat: several Muse accounts answering together in one room.
 *
 * A group only stores its name and the members' account ids. Session
 * cookies stay exclusively in [AccountStore]; nothing secret is stored
 * here, so plain storage is enough.
 */
data class ChatGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val memberAccountIds: List<String>,
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * One message inside a group chat.
 *
 * [senderId] is [GroupMessage.USER] for the user's own message, or the
 * account id of the member who replied. [pending] marks a
 * "Menunggu jawaban..." placeholder: it is only kept in memory and is
 * never saved to disk.
 */
data class GroupMessage(
    val id: String = UUID.randomUUID().toString(),
    val senderId: String,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val pending: Boolean = false
) {
    val isUser: Boolean get() = senderId == USER

    companion object {
        const val USER = "user"
    }
}
