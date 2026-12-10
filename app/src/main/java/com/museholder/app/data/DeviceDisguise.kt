package com.museholder.app.data

import android.content.Context

/**
 * Samarkan perangkat di WebView: saat menyala, WebView memakai user
 * agent Chrome Android generik TANPA model HP (misalnya "POCO F3"),
 * jadi sesi login yang dibuat dari WebView tidak menampilkan model
 * perangkat di menu "Aktivitas login" Meta.
 *
 * Kenapa perlu: user agent bawaan WebView Android selalu menyertakan
 * model perangkat, dan Meta menampilkannya di daftar sesi login.
 * VPN hanya menyamarkan IP/alamat, bukan nama perangkat.
 *
 * Batasannya: hanya berlaku untuk login/sesi BARU yang dibuat
 * setelah sakelar dinyalakan. Entri sesi lama (misalnya "POCO F3")
 * tetap tampil di daftar sampai sesi itu logout atau kedaluwarsa.
 * Jalur API aplikasi sudah memakai user agent desktop tanpa model
 * dari sananya (lihat [MuseApiConfig.USER_AGENT]), jadi yang
 * disamarkan di sini hanya WebView.
 *
 * Disimpan di SharedPreferences biasa — bukan data sensitif.
 * Default: menyala.
 */
object DeviceDisguiseStore {
    private const val PREFS_FILE = "mymuse_prefs"
    private const val KEY_DEVICE_DISGUISE = "device_disguise"

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_DEVICE_DISGUISE, true)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DEVICE_DISGUISE, enabled)
            .apply()
    }
}
