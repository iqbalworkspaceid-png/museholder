package com.museholder.app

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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var themeMode by remember { mutableStateOf(ThemeModeStore.getMode(this)) }
            var connectionMode by remember {
                mutableStateOf(ConnectionModeStore.getMode(this))
            }
            var disguiseDevice by remember {
                mutableStateOf(DeviceDisguiseStore.isEnabled(this))
            }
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
                    }
                )
            }
        }
    }
}
