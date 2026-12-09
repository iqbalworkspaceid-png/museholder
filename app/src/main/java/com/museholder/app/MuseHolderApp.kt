package com.museholder.app

import android.app.Application
import com.museholder.app.data.AccountStore

/**
 * Application entry point. Holds the [AccountStore] so every screen uses
 * the same encrypted account storage.
 */
class MuseHolderApp : Application() {

    lateinit var accountStore: AccountStore
        private set

    override fun onCreate() {
        super.onCreate()
        accountStore = AccountStore(this)
    }
}
