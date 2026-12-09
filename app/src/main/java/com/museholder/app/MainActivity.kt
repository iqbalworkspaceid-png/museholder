package com.museholder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.museholder.app.ui.AppNav
import com.museholder.app.ui.theme.MuseHolderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MuseHolderTheme {
                AppNav()
            }
        }
    }
}
