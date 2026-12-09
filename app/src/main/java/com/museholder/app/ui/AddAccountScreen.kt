package com.museholder.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.museholder.app.data.Account
import com.museholder.app.data.AccountStore

/**
 * Add-account screen. The user types the display name and pastes the
 * Muse session cookie here, by hand, inside the app.
 *
 * Security rules enforced by this screen:
 * - The cookie field is masked (password transformation) and has a
 *   show/hide toggle. The value is never shown anywhere else in the app.
 * - The cookie is saved only to EncryptedSharedPreferences via
 *   [AccountStore]. It is never logged, never sent to any server except
 *   Muse's own hosts, and never leaves the device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountScreen(
    store: AccountStore,
    onSaved: () -> Unit,
    onBack: () -> Unit
) {
    var displayName by remember { mutableStateOf("") }
    var cookie by remember { mutableStateOf("") }
    var cookieVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tambah Akun") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Kembali")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Nama tampilan") },
                placeholder = { Text("contoh: Akun Utama") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = cookie,
                onValueChange = { cookie = it },
                label = { Text("Cookie sesi Muse") },
                placeholder = { Text("Tempel cookie sesi dari browser") },
                singleLine = false,
                minLines = 3,
                visualTransformation = if (cookieVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { cookieVisible = !cookieVisible }) {
                        Icon(
                            if (cookieVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (cookieVisible) {
                                "Sembunyikan cookie"
                            } else {
                                "Tampilkan cookie"
                            }
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        "Cara ambil cookie sesi:",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        "1. Buka muse.ai di browser HP (mode desktop).\n" +
                            "2. Login ke akun Muse yang mau ditambah.\n" +
                            "3. Buka alat developer browser → Application/Storage → Cookies → muse.ai.\n" +
                            "4. Salin nilai cookie sesi, lalu tempel di kolom di atas.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Cookie = kata sandi akun. Aplikasi ini menyimpannya " +
                            "terenkripsi hanya di HP ini, tidak pernah menampilkannya " +
                            "lagi setelah disimpan, dan tidak pernah mengirimnya ke " +
                            "mana pun kecuali ke server Muse sendiri. Jangan bagikan " +
                            "cookie kamu ke siapa pun.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    when {
                        displayName.isBlank() -> error = "Isi nama tampilan dulu."
                        cookie.isBlank() -> error = "Tempel cookie sesi dulu."
                        else -> {
                            store.addAccount(
                                Account(
                                    displayName = displayName.trim(),
                                    sessionCookie = cookie.trim()
                                )
                            )
                            onSaved()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Simpan Akun")
            }
        }
    }
}
