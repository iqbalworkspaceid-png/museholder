package com.museholder.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores accounts in EncryptedSharedPreferences (AES-256, key kept in the
 * Android Keystore). The file lives in the app's private storage, so no
 * other app can read it, and android:allowBackup="false" keeps it out of
 * cloud backups.
 *
 * The session cookie is stored here and nowhere else. This class never
 * logs a cookie and never returns one for display — callers only pass it
 * on to [MuseApiClient] or to the WebView cookie jar.
 */
class AccountStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getAccounts(): List<Account> {
        val raw = prefs.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> accountFromJson(arr.getJSONObject(i)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getAccount(id: String): Account? = getAccounts().firstOrNull { it.id == id }

    fun addAccount(account: Account) {
        val updated = getAccounts() + account
        saveAccounts(updated)
        if (getActiveAccountId() == null) setActiveAccountId(account.id)
    }

    fun updateAccount(account: Account) {
        val updated = getAccounts().map { if (it.id == account.id) account else it }
        saveAccounts(updated)
    }

    fun removeAccount(id: String) {
        val updated = getAccounts().filterNot { it.id == id }
        saveAccounts(updated)
        if (getActiveAccountId() == id) {
            setActiveAccountId(updated.firstOrNull()?.id)
        }
    }

    fun getActiveAccountId(): String? = prefs.getString(KEY_ACTIVE_ACCOUNT, null)

    fun setActiveAccountId(id: String?) {
        prefs.edit().apply {
            if (id == null) remove(KEY_ACTIVE_ACCOUNT) else putString(KEY_ACTIVE_ACCOUNT, id)
        }.apply()
    }

    private fun saveAccounts(accounts: List<Account>) {
        val arr = JSONArray()
        accounts.forEach { arr.put(accountToJson(it)) }
        prefs.edit().putString(KEY_ACCOUNTS, arr.toString()).apply()
    }

    private fun accountToJson(a: Account): JSONObject = JSONObject().apply {
        put("id", a.id)
        put("displayName", a.displayName)
        put("sessionCookie", a.sessionCookie)
        put("createdAtMillis", a.createdAtMillis)
        put("lastChatPreview", a.lastChatPreview)
        put("lastChatAtMillis", a.lastChatAtMillis)
        put("taskCount", a.taskCount)
        put("tasksDone", a.tasksDone)
        // Only written when set; accounts saved before these fields
        // existed simply have no keys, and read back as null below.
        a.timezone?.let { put("timezone", it) }
        a.proxy?.let { put("proxy", it) }
    }

    private fun accountFromJson(o: JSONObject): Account = Account(
        id = o.optString("id"),
        displayName = o.optString("displayName"),
        sessionCookie = o.optString("sessionCookie"),
        createdAtMillis = o.optLong("createdAtMillis"),
        lastChatPreview = o.optString("lastChatPreview"),
        lastChatAtMillis = o.optLong("lastChatAtMillis"),
        taskCount = o.optInt("taskCount"),
        tasksDone = o.optInt("tasksDone"),
        timezone = o.optString("timezone").takeIf { it.isNotBlank() },
        proxy = o.optString("proxy").takeIf { it.isNotBlank() }
    )

    companion object {
        private const val PREFS_FILE = "museholder_accounts"
        private const val KEY_ACCOUNTS = "accounts_json"
        private const val KEY_ACTIVE_ACCOUNT = "active_account_id"
    }
}
