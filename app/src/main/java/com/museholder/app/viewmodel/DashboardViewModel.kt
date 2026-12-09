package com.museholder.app.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.museholder.app.data.Account
import com.museholder.app.data.AccountStore
import com.museholder.app.data.ChatGroup
import com.museholder.app.data.GroupStore

class DashboardViewModel(
    private val store: AccountStore,
    private val groupStore: GroupStore
) : ViewModel() {

    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set

    var groups by mutableStateOf<List<ChatGroup>>(emptyList())
        private set

    var activeAccountId by mutableStateOf<String?>(null)
        private set

    init {
        refresh()
    }

    fun refresh() {
        accounts = store.getAccounts()
        groups = groupStore.getGroups()
        activeAccountId = store.getActiveAccountId()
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
    private val groupStore: GroupStore
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
            return DashboardViewModel(store, groupStore) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
