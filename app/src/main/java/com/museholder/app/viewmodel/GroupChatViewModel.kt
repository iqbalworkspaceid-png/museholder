package com.museholder.app.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.museholder.app.data.Account
import com.museholder.app.data.AccountStore
import com.museholder.app.data.ApiResult
import com.museholder.app.data.ChatGroup
import com.museholder.app.data.GroupMessage
import com.museholder.app.data.GroupStore
import com.museholder.app.data.MuseApiClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

class GroupChatViewModel(
    private val groupStore: GroupStore,
    private val accountStore: AccountStore,
    private val api: MuseApiClient,
    private val groupId: String
) : ViewModel() {

    var group by mutableStateOf<ChatGroup?>(null)
        private set

    /** Members that still exist in the AccountStore. */
    var members by mutableStateOf<List<Account>>(emptyList())
        private set

    var messages by mutableStateOf<List<GroupMessage>>(emptyList())
        private set

    var sending by mutableStateOf(false)
        private set

    init {
        group = groupStore.getGroup(groupId)
        members = group?.memberAccountIds
            ?.mapNotNull { accountStore.getAccount(it) }
            .orEmpty()
        messages = groupStore.loadMessages(groupId)
    }

    fun memberName(accountId: String): String =
        members.firstOrNull { it.id == accountId }?.displayName ?: "Akun terhapus"

    /**
     * Send [text] to every member in parallel. A "Menunggu jawaban..."
     * placeholder is shown per member and replaced by that member's reply
     * (or error note) as soon as it arrives.
     */
    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || sending) return
        val currentMembers = members
        if (currentMembers.isEmpty()) return
        sending = true

        val userMessage = GroupMessage(senderId = GroupMessage.USER, text = trimmed)
        val placeholders = currentMembers.map { member ->
            GroupMessage(
                senderId = member.id,
                text = "Menunggu jawaban...",
                pending = true
            )
        }
        messages = messages + userMessage + placeholders
        groupStore.saveMessages(groupId, messages)

        viewModelScope.launch {
            val deferreds = currentMembers.map { member ->
                async {
                    val result = api.sendMessage(
                        member,
                        trimmed,
                        onPartial = { partial ->
                            // Stream this member's reply into its
                            // placeholder while it is still typing.
                            updatePlaceholder(member.id, partial)
                        }
                    )
                    val replyText = when (result) {
                        is ApiResult.Ok -> result.value
                        is ApiResult.Err -> "Gagal: ${result.message}"
                    }
                    replacePlaceholder(member.id, replyText)
                    result
                }
            }
            deferreds.awaitAll()
            sending = false
        }
    }

    private fun updatePlaceholder(memberId: String, text: String) {
        messages = messages.map { message ->
            if (message.senderId == memberId && message.pending) {
                message.copy(text = text)
            } else {
                message
            }
        }
    }

    private fun replacePlaceholder(memberId: String, replyText: String) {
        messages = messages.map { message ->
            if (message.senderId == memberId && message.pending) {
                message.copy(text = replyText, pending = false)
            } else {
                message
            }
        }
        groupStore.saveMessages(groupId, messages)
    }

    fun deleteGroup() {
        groupStore.removeGroup(groupId)
    }
}

class GroupChatViewModelFactory(
    private val groupStore: GroupStore,
    private val accountStore: AccountStore,
    private val api: MuseApiClient,
    private val groupId: String
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(GroupChatViewModel::class.java)) {
            return GroupChatViewModel(groupStore, accountStore, api, groupId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
