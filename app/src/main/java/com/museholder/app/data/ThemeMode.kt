package com.museholder.app.data

import android.content.Context

/**
 * Pilihan mode tampilan aplikasi (terang / gelap / ikut sistem).
 * Disimpan di SharedPreferences biasa — bukan data sensitif.
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

object ThemeModeStore {
    private const val PREFS_FILE = "mymuse_prefs"
    private const val KEY_THEME_MODE = "theme_mode"

    fun getMode(context: Context): ThemeMode {
        val raw = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .getString(KEY_THEME_MODE, null)
        return try {
            if (raw == null) ThemeMode.SYSTEM else ThemeMode.valueOf(raw)
        } catch (_: IllegalArgumentException) {
            ThemeMode.SYSTEM
        }
    }

    fun setMode(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .apply()
    }
}
