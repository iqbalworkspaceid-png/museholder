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
import com.museholder.app.data.ChatMessage
import com.museholder.app.data.ChatRepository
import kotlinx.coroutines.launch

class ChatViewModel(
    private val store: AccountStore,
    private val repository: ChatRepository,
    private val accountId: String
) : ViewModel() {

    var account by mutableStateOf<Account?>(null)
        private set

    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set

    var sending by mutableStateOf(false)
        private set

    var reconnecting by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    init {
        account = store.getAccount(accountId)
        messages = repository.loadMessages(accountId)
    }

    fun send(text: String) {
        val acc = account ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty() || sending) return
        sending = true
        error = null
        viewModelScope.launch {
            val (updated, err) = repository.send(acc, trimmed) { progress ->
                // Runs on the main thread: partial replies stream in here.
                messages = progress
            }
            messages = updated
            error = err
            // Keep the dashboard preview fresh.
            store.updateAccount(
                acc.copy(
                    lastChatPreview = trimmed,
                    lastChatAtMillis = System.currentTimeMillis()
                )
            )
            sending = false
        }
    }

    /**
     * Sambungkan ulang akun ini sekarang (dipakai tombol "Sambungkan
     * ulang" setelah koneksi putus, misalnya proxy tiba-tiba lepas).
     * Berhasil: pesan error hilang. Gagal: error diganti pesan barunya.
     */
    fun reconnect() {
        val acc = account ?: return
        if (reconnecting) return
        reconnecting = true
        viewModelScope.launch {
            when (val result = repository.reconnect(acc)) {
                is ApiResult.Ok -> error = null
                is ApiResult.Err -> error = result.message
            }
            reconnecting = false
        }
    }

    fun clearError() {
        error = null
    }
}

class ChatViewModelFactory(
    private val store: AccountStore,
    private val repository: ChatRepository,
    private val accountId: String
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ChatViewModel::class.java)) {
            return ChatViewModel(store, repository, accountId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
