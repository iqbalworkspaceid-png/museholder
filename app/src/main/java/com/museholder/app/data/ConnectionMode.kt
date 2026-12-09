package com.museholder.app.data

import android.content.Context

/**
 * Cara aplikasi menyambung ulang saat koneksi ke Muse putus
 * (misalnya proxy tiba-tiba lepas).
 *
 * - OTOMATIS: aplikasi langsung nyambung ulang sendiri begitu
 *   koneksi putus sebelum pesan terkirim, tanpa perlu dipencet.
 * - MANUAL: aplikasi diam saja saat koneksi putus; pengguna yang
 *   memencet tombol "Sambungkan ulang" di layar chat begitu proxy
 *   sudah kembali normal.
 *
 * Disimpan di SharedPreferences biasa — bukan data sensitif.
 * Default: OTOMATIS.
 */
enum class ConnectionMode {
    OTOMATIS,
    MANUAL
}

object ConnectionModeStore {
    private const val PREFS_FILE = "mymuse_prefs"
    private const val KEY_CONNECTION_MODE = "connection_mode"

    fun getMode(context: Context): ConnectionMode {
        val raw = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .getString(KEY_CONNECTION_MODE, null)
        return try {
            if (raw == null) ConnectionMode.OTOMATIS else ConnectionMode.valueOf(raw)
        } catch (_: IllegalArgumentException) {
            ConnectionMode.OTOMATIS
        }
    }

    fun setMode(context: Context, mode: ConnectionMode) {
        context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONNECTION_MODE, mode.name)
            .apply()
    }
}
