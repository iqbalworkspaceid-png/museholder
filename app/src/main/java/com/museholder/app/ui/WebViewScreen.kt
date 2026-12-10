package com.museholder.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.museholder.app.data.AccountNetwork
import com.museholder.app.data.AccountStore
import com.museholder.app.data.MuseApiConfig

/**
 * Fallback screen: the real Muse web app inside a WebView, logged in with
 * the account's stored session cookie.
 *
 * This is the reliable path when the cookie-based API client cannot talk
 * to Muse (endpoints change, response shape changes, or the account needs
 * a fresh login). The cookie is set into the WebView's cookie jar for the
 * Muse host only, and is never displayed here.
 *
 * Per-account time zone: when the account has a custom zone, a JavaScript
 * snippet ([AccountNetwork.timezoneSpoofScript]) is injected on every
 * page load so the page's own JavaScript sees that zone instead of the
 * device zone. Note the honest limit: Android WebView has no public API
 * for a per-WebView proxy, so the account's proxy does NOT apply here —
 * the WebView uses the system network. The proxy applies to the app's
 * HTTP/API connections (see [AccountNetwork.clientForAccount]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(
    store: AccountStore,
    accountId: String,
    onBack: () -> Unit,
    disguiseDevice: Boolean = true
) {
    val account = remember(accountId) { store.getAccount(accountId) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    // Time-zone spoof script for this account, or null for the system zone.
    // Defensive: an invalid stored zone is ignored instead of crashing.
    val timezoneScript = remember(accountId) {
        account?.timezone
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { AccountNetwork.timezoneSpoofScript(it) }.getOrNull() }
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(account?.displayName ?: "Web Muse") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Kembali")
                    }
                }
            )
        }
    ) { padding ->
        if (account == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Akun tidak ditemukan.")
            }
            return@Scaffold
        }

        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    // Samarkan perangkat: user agent generik tanpa model
                    // HP, supaya sesi login dari WebView tidak tampil
                    // sebagai "POCO F3" di menu Aktivitas login Meta.
                    if (disguiseDevice) {
                        settings.userAgentString =
                            MuseApiConfig.GENERIC_MOBILE_USER_AGENT
                    }
                    webViewClient = object : WebViewClient() {
                        // Inject on every load (started AND finished — the
                        // page is an SPA, and early injection catches
                        // scripts that read the time zone at startup).
                        // JS spoofing only changes what the page's own
                        // scripts see; server-side signals are untouched.
                        override fun onPageStarted(
                            view: WebView?,
                            url: String?,
                            favicon: Bitmap?
                        ) {
                            super.onPageStarted(view, url, favicon)
                            timezoneScript?.let { view?.evaluateJavascript(it, null) }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            timezoneScript?.let { view?.evaluateJavascript(it, null) }
                        }
                    }
                    // Log this account into the WebView with its stored cookie.
                    CookieManager.getInstance().apply {
                        setAcceptCookie(true)
                        setCookie(MuseApiConfig.BASE_URL, account.sessionCookie)
                        flush()
                    }
                    loadUrl(MuseApiConfig.WEB_CHAT_URL)
                    webView = this
                }
            },
            update = { view ->
                // Terapkan sakelar samarkan perangkat ke WebView yang
                // sudah jalan (berlaku untuk pemuatan halaman berikutnya).
                view.settings.userAgentString = if (disguiseDevice) {
                    MuseApiConfig.GENERIC_MOBILE_USER_AGENT
                } else {
                    null
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        )
    }
}
