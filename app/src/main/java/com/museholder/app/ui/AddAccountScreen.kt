package com.museholder.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.museholder.app.data.Account
import com.museholder.app.data.AccountNetwork
import com.museholder.app.data.AccountStore
import com.museholder.app.data.ProxyTestOutcome
import kotlinx.coroutines.launch

/**
 * Add-account screen, gaya mockup UI baru. The user types the display
 * name and pastes the Muse session cookie here, by hand, inside the app.
 * Per-account network settings are optional: a custom proxy (HTTP /
 * SOCKS5) to hide the user's real IP, and a custom time zone.
 *
 * Security rules enforced by this screen:
 * - The cookie field is masked (password transformation) and has a
 *   show/hide toggle. The value is never shown anywhere else in the app.
 * - The cookie AND the proxy (which can contain a password) are saved
 *   only to EncryptedSharedPreferences via [AccountStore]. They are never
 *   logged, the cookie is never sent anywhere except to Muse's own hosts,
 *   and neither value is ever shown again after saving. Never share them.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddAccountScreen(
    store: AccountStore,
    onSaved: () -> Unit,
    onBack: () -> Unit
) {
    var displayName by remember { mutableStateOf("") }
    var cookie by remember { mutableStateOf("") }
    var cookieVisible by remember { mutableStateOf(false) }
    var guideExpanded by remember { mutableStateOf(false) }
    var proxyEnabled by remember { mutableStateOf(false) }
    var proxy by remember { mutableStateOf("") }
    var proxyTesting by remember { mutableStateOf(false) }
    var proxyTestText by remember { mutableStateOf<String?>(null) }
    var proxyTestIsError by remember { mutableStateOf(false) }
    // Null = "Bawaan sistem" (the device time zone).
    var selectedTimezone by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    // The custom-zone text field only shows a zone that is not one of
    // the quick chips; typing there overrides the chip selection.
    val customTimezone = if (selectedTimezone != null &&
        TIMEZONE_CHIPS.none { it.second == selectedTimezone }
    ) {
        selectedTimezone
    } else {
        ""
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Tambah Akun",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Serif
                        )
                        Text(
                            "Hubungkan akun Muse lain ke My.Muse.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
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
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Nama tampilan") },
                        placeholder = { Text("Mis. Akun Utama") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = cookie,
                        onValueChange = { cookie = it },
                        label = { Text("Cookie sesi Muse") },
                        placeholder = { Text("Tempel cookie sesi di sini") },
                        singleLine = false,
                        minLines = 3,
                        visualTransformation = if (cookieVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(12.dp),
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
                    Spacer(Modifier.height(16.dp))

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                "Cookie sama seperti kata sandi akunmu. Di aplikasi " +
                                    "ini, cookie tersimpan terenkripsi hanya di HP dan " +
                                    "tidak pernah ditampilkan lagi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { guideExpanded = !guideExpanded }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "Cara ambil cookie sesi",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    if (guideExpanded) {
                                        Icons.Default.KeyboardArrowUp
                                    } else {
                                        Icons.Default.KeyboardArrowDown
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (guideExpanded) {
                                Column(
                                    modifier = Modifier.padding(
                                        start = 16.dp, end = 16.dp, bottom = 16.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        "1. Buka muse.ai di browser HP (mode desktop).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "2. Login ke akun Muse yang mau ditambah.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "3. Buka alat developer browser → Application/Storage → Cookies → muse.ai.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "4. Salin nilai cookie sesi, lalu tempel di kolom di atas.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ---- Proxy khusus (HTTP / SOCKS5) ----
            Spacer(Modifier.height(20.dp))
            Text(
                "Proxy khusus (HTTP / SOCKS5)",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Serif
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Menyembunyikan IP asli kamu dari server.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Kosongkan untuk jaringan sistem. Proxy dipakai untuk " +
                            "koneksi API aplikasi; WebView tetap memakai jaringan sistem.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = proxyEnabled,
                    onCheckedChange = { proxyEnabled = it }
                )
            }
            if (proxyEnabled) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = proxy,
                    onValueChange = { proxy = it },
                    label = { Text("Alamat proxy") },
                    placeholder = { Text("socks5://host:port") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Proxy (termasuk password, bila ada) tersimpan terenkripsi " +
                        "di HP ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        if (proxyTesting) return@OutlinedButton
                        proxyTesting = true
                        proxyTestText = null
                        scope.launch {
                            val outcome = AccountNetwork.testProxyConnection(
                                proxy.trim().ifBlank { null }
                            )
                            proxyTesting = false
                            when (outcome) {
                                is ProxyTestOutcome.Ok -> {
                                    val location = listOfNotNull(
                                        outcome.countryCode,
                                        outcome.city
                                    ).joinToString(" · ")
                                    val muse = outcome.museStatus?.let {
                                        " · muse.ai: HTTP $it"
                                    } ?: " · muse.ai: tidak terjangkau"
                                    proxyTestIsError = false
                                    proxyTestText =
                                        (if (outcome.viaProxy) "Proxy terhubung" else "Jaringan sistem terhubung") +
                                            " · IP keluar ${outcome.exitIp}" +
                                            (if (location.isNotBlank()) " ($location)" else "") +
                                            " · ${outcome.latencyMs}ms" + muse
                                }
                                is ProxyTestOutcome.Err -> {
                                    proxyTestIsError = true
                                    proxyTestText = outcome.message
                                }
                            }
                        }
                    },
                    enabled = !proxyTesting
                ) {
                    Text(if (proxyTesting) "Menguji..." else "Tes & cek IP")
                }
                proxyTestText?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (proxyTestIsError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }

            // ---- Zona waktu khusus ----
            Spacer(Modifier.height(20.dp))
            Text(
                "Zona waktu khusus",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Serif
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TIMEZONE_CHIPS.forEach { (label, zoneId) ->
                    FilterChip(
                        selected = selectedTimezone == zoneId,
                        onClick = { selectedTimezone = zoneId },
                        label = { Text(label) },
                        shape = RoundedCornerShape(99.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.inverseSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.inverseOnSurface
                        )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = customTimezone.orEmpty(),
                onValueChange = { typed ->
                    selectedTimezone = typed.trim().ifEmpty { null }
                },
                label = { Text("Atau zona waktu IANA custom") },
                placeholder = { Text("Mis. Asia/Makassar") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Mengatur zona waktu akun sebelum halaman dimuat. Kosongkan " +
                    "untuk zona waktu sistem.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.weight(1f)
                ) { Text("Batal") }
                Button(
                    onClick = {
                        val proxyText = if (proxyEnabled) proxy.trim() else ""
                        val timezoneText = selectedTimezone?.trim()
                        when {
                            displayName.isBlank() -> error = "Isi nama tampilan dulu."
                            cookie.isBlank() -> error = "Tempel cookie sesi dulu."
                            timezoneText != null &&
                                !AccountNetwork.isValidTimeZoneId(timezoneText) ->
                                error = "Zona waktu \"$timezoneText\" tidak dikenal. " +
                                    "Pakai ID IANA, mis. Asia/Jakarta."
                            else -> {
                                try {
                                    AccountNetwork.parseProxy(
                                        proxyText.ifBlank { null }
                                    )
                                } catch (e: IllegalArgumentException) {
                                    error = e.message
                                    return@Button
                                }
                                store.addAccount(
                                    Account(
                                        displayName = displayName.trim(),
                                        sessionCookie = cookie.trim(),
                                        timezone = timezoneText?.ifEmpty { null },
                                        proxy = proxyText.ifEmpty { null }
                                    )
                                )
                                onSaved()
                            }
                        }
                    },
                    modifier = Modifier.weight(2f)
                ) {
                    Text("Simpan Akun")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Quick-pick time zones: label to IANA id (null = system default). */
private val TIMEZONE_CHIPS: List<Pair<String, String?>> = listOf(
    "Bawaan sistem" to null,
    "Jakarta" to "Asia/Jakarta",
    "New York" to "America/New_York",
    "Los Angeles" to "America/Los_Angeles",
    "London" to "Europe/London",
    "Tokyo" to "Asia/Tokyo",
    "Singapura" to "Asia/Singapore",
    "Shanghai" to "Asia/Shanghai",
    "UTC" to "UTC"
)
