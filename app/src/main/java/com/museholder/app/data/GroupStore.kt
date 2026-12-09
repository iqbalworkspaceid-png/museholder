package com.museholder.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores groups and their message history in plain SharedPreferences,
 * following the same JSON pattern as [AccountStore].
 *
 * Groups are not secrets (group names and member account ids only), so
 * plain storage is enough. Session cookies are never stored here — they
 * live only in [AccountStore].
 */
class GroupStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    fun getGroups(): List<ChatGroup> {
        val raw = prefs.getString(KEY_GROUPS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> groupFromJson(arr.getJSONObject(i)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getGroup(id: String): ChatGroup? = getGroups().firstOrNull { it.id == id }

    fun addGroup(group: ChatGroup) {
        saveGroups(getGroups() + group)
    }

    fun updateGroup(group: ChatGroup) {
        saveGroups(getGroups().map { if (it.id == group.id) group else it })
    }

    /** Deletes the group and its message history. Member accounts are untouched. */
    fun removeGroup(id: String) {
        saveGroups(getGroups().filterNot { it.id == id })
        clearMessages(id)
    }

    fun loadMessages(groupId: String): List<GroupMessage> {
        val raw = prefs.getString(messagesKey(groupId), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                GroupMessage(
                    id = o.optString("id"),
                    senderId = o.optString("senderId"),
                    text = o.optString("text"),
                    timestampMillis = o.optLong("timestampMillis"),
                    pending = false
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Saves the history. "Menunggu jawaban..." placeholders are never saved. */
    fun saveMessages(groupId: String, messages: List<GroupMessage>) {
        try {
            val arr = JSONArray()
            messages.filterNot { it.pending }.forEach { m ->
                arr.put(JSONObject().apply {
                    put("id", m.id)
                    put("senderId", m.senderId)
                    put("text", m.text)
                    put("timestampMillis", m.timestampMillis)
                })
            }
            prefs.edit().putString(messagesKey(groupId), arr.toString()).apply()
        } catch (_: Exception) {
            // Local history is a convenience; a write failure must not break chatting.
        }
    }

    fun clearMessages(groupId: String) {
        prefs.edit().remove(messagesKey(groupId)).apply()
    }

    private fun saveGroups(groups: List<ChatGroup>) {
        val arr = JSONArray()
        groups.forEach { arr.put(groupToJson(it)) }
        prefs.edit().putString(KEY_GROUPS, arr.toString()).apply()
    }

    private fun groupToJson(g: ChatGroup): JSONObject = JSONObject().apply {
        put("id", g.id)
        put("name", g.name)
        put("memberAccountIds", JSONArray(g.memberAccountIds))
        put("createdAtMillis", g.createdAtMillis)
    }

    private fun groupFromJson(o: JSONObject): ChatGroup {
        val ids = o.optJSONArray("memberAccountIds")
        val memberIds = if (ids == null) {
            emptyList()
        } else {
            List(ids.length()) { i -> ids.optString(i) }
        }
        return ChatGroup(
            id = o.optString("id"),
            name = o.optString("name"),
            memberAccountIds = memberIds,
            createdAtMillis = o.optLong("createdAtMillis")
        )
    }

    companion object {
        private const val PREFS_FILE = "museholder_groups"
        private const val KEY_GROUPS = "groups_json"
        private fun messagesKey(groupId: String) = "messages_$groupId"
    }
}
