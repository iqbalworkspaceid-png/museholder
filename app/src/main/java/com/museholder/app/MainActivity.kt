package com.museholder.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.museholder.app.data.ConnectionModeStore
import com.museholder.app.data.DeviceDisguiseStore
import com.museholder.app.data.ThemeModeStore
import com.museholder.app.ui.AppNav
import com.museholder.app.ui.theme.MuseHolderTheme

class MainActivity : ComponentActivity() {
    /** File yang dibagikan dari aplikasi lain (Bagikan ke My.Muse). */
    private val sharedUrisState = mutableStateOf<List<Uri>>(emptyList())
    /** Teks yang dibagikan dari aplikasi lain. */
    private val sharedTextState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readShareIntent(intent)
        setContent {
            var themeMode by remember { mutableStateOf(ThemeModeStore.getMode(this)) }
            var connectionMode by remember {
                mutableStateOf(ConnectionModeStore.getMode(this))
            }
            var disguiseDevice by remember {
                mutableStateOf(DeviceDisguiseStore.isEnabled(this))
            }
            val sharedUris by sharedUrisState
            val sharedText by sharedTextState
            MuseHolderTheme(mode = themeMode) {
                AppNav(
                    themeMode = themeMode,
                    onThemeModeChange = { mode ->
                        ThemeModeStore.setMode(this, mode)
                        themeMode = mode
                    },
                    connectionMode = connectionMode,
                    onConnectionModeChange = { mode ->
                        ConnectionModeStore.setMode(this, mode)
                        connectionMode = mode
                    },
                    disguiseDevice = disguiseDevice,
                    onDisguiseDeviceChange = { enabled ->
                        DeviceDisguiseStore.setEnabled(this, enabled)
                        disguiseDevice = enabled
                    },
                    sharedUris = sharedUris,
                    sharedText = sharedText,
                    onSharedConsumed = {
                        sharedUrisState.value = emptyList()
                        sharedTextState.value = null
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Aplikasi sudah jalan (singleTop): intent baru langsung masuk
        // ke state di atas, lalu navigasi ke Library ikut ke-trigger.
        readShareIntent(intent)
    }

    /**
     * Baca intent "Bagikan" dari aplikasi lain. ACTION_SEND bawa satu
     * file (EXTRA_STREAM) atau satu teks (EXTRA_TEXT); ACTION_SEND_MULTIPLE
     * bawa beberapa file sekaligus. Intent biasa (launcher) diabaikan.
     */
    private fun readShareIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (uri != null) {
                    sharedUrisState.value = listOf(uri)
                    sharedTextState.value = null
                } else {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!text.isNullOrBlank()) {
                        sharedTextState.value = text
                        sharedUrisState.value = emptyList()
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                if (!uris.isNullOrEmpty()) {
                    sharedUrisState.value = uris.toList()
                    sharedTextState.value = null
                }
            }
        }
    }
}
