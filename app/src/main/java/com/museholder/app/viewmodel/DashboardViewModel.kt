package com.museholder.app.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.museholder.app.data.Account
import com.museholder.app.data.AccountStore
import com.museholder.app.data.ChatGroup
import com.museholder.app.data.ChatRepository
import com.museholder.app.data.GroupStore

class DashboardViewModel(
    private val store: AccountStore,
    private val groupStore: GroupStore,
    private val chatRepository: ChatRepository? = null
) : ViewModel() {

    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set

    var groups by mutableStateOf<List<ChatGroup>>(emptyList())
        private set

    var activeAccountId by mutableStateOf<String?>(null)
        private set

    /** Jumlah total pesan tersimpan di semua akun (data asli, buat statistik). */
    var totalMessages by mutableStateOf(0)
        private set

    init {
        refresh()
    }

    fun refresh() {
        accounts = store.getAccounts()
        groups = groupStore.getGroups()
        activeAccountId = store.getActiveAccountId()
        totalMessages = chatRepository?.let { repo ->
            accounts.sumOf { repo.loadMessages(it.id).size }
        } ?: 0
    }

    fun setActive(id: String) {
        store.setActiveAccountId(id)
        refresh()
    }

    fun deleteAccount(id: String) {
        store.removeAccount(id)
        refresh()
    }
}

class DashboardViewModelFactory(
    private val store: AccountStore,
    private val groupStore: GroupStore,
    private val chatRepository: ChatRepository? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
            return DashboardViewModel(store, groupStore, chatRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
