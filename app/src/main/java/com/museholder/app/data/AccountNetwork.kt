package com.museholder.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Authenticator as JavaAuthenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Per-account network helpers: a custom proxy (to hide the user's real
 * IP) and a custom time zone (per account, like Musenatix).
 *
 * # Proxy
 * The account's [Account.proxy] is "http://host:port" or
 * "socks5://[user:pass@]host:port" (null = the system network). It is
 * stored encrypted together with the account (see [AccountStore]) and
 * never logged — the proxy URL can contain a password.
 *
 * # Wiring into MuseApiClient (NOT done here — that file is owned by the
 * Noise-transport work)
 * Replace the shared `http` client in [MuseApiClient] with a per-account
 * one, i.e. change `http.newCall(request)` to
 * `AccountNetwork.clientForAccount(account).newCall(request)` in
 * `sendMessage` and `fetchConversations`. One line per call site; the
 * client is cached per account, so there is no per-request cost.
 *
 * # Honest limits
 * - HTTP proxy auth is applied per client (Proxy-Authorization). SOCKS5
 *   auth goes through the JDK's global `java.net.Authenticator`
 *   ([ProxyAuthRegistry] below) because OkHttp has no per-client SOCKS
 *   auth: the registry answers only for registered proxy host:ports, so
 *   other connections are unaffected.
 * - Android WebView has NO public API for a per-WebView proxy, so the
 *   account proxy does NOT apply to [com.museholder.app.ui.WebViewScreen].
 *   What DOES apply to the WebView is the per-account time zone, via the
 *   JavaScript snippet from [timezoneSpoofScript] (injected on every
 *   page load). Time-zone spoofing only changes what the page's own
 *   JavaScript sees (Date / Intl); it cannot change server-side signals
 *   such as IP-based geolocation.
 */

/** One parsed proxy URL. [toString] never includes the password. */
data class ProxySpec(
    val type: Proxy.Type,
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null
) {
    val hasAuth: Boolean get() = username != null

    override fun toString(): String =
        "ProxySpec(type=$type, host=$host, port=$port, hasAuth=$hasAuth)"
}

/**
 * Registry that answers JDK SOCKS5 username/password challenges.
 * OkHttp delegates SOCKS auth to the JVM-global `java.net.Authenticator`,
 * so credentials are looked up by the proxy's host:port — that is the
 * only thing this authenticator ever answers for. Installs itself lazily
 * the first time a SOCKS proxy with credentials is used.
 */
object ProxyAuthRegistry {
    private val credentials = mutableMapOf<String, PasswordAuthentication>()

    @Volatile
    private var installed = false

    @Synchronized
    fun register(spec: ProxySpec) {
        val user = spec.username ?: return
        credentials["${spec.host}:${spec.port}"] =
            PasswordAuthentication(user, (spec.password ?: "").toCharArray())
        installLocked()
    }

    @Synchronized
    private fun installLocked() {
        if (installed) return
        JavaAuthenticator.setDefault(object : JavaAuthenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication? {
                val key = "$requestingHost:$requestingPort"
                return synchronized(this@ProxyAuthRegistry) { credentials[key] }
            }
        })
        installed = true
    }
}

/** Result of a "Tes & cek IP" proxy check. */
sealed class ProxyTestOutcome {
    data class Ok(
        val viaProxy: Boolean,
        val exitIp: String,
        val countryCode: String?,
        val country: String?,
        val city: String?,
        val latencyMs: Long,
        val museStatus: Int?
    ) : ProxyTestOutcome()

    data class Err(val message: String) : ProxyTestOutcome()
}

object AccountNetwork {

    /**
     * Parse a proxy URL. Returns null for a blank input (system network).
     * Accepts "http://host:port", "https://host:port",
     * "socks5://[user:pass@]host:port", "socks://..." and a bare
     * "host:port" (treated as HTTP). Throws [IllegalArgumentException]
     * with an Indonesian message when the value is malformed.
     */
    fun parseProxy(raw: String?): ProxySpec? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val withScheme = if ("://" in text) text else "http://$text"
        val uri = try {
            java.net.URI(withScheme)
        } catch (_: Exception) {
            throw IllegalArgumentException(
                "Format proxy tidak valid. Contoh: http://127.0.0.1:7890 " +
                    "atau socks5://user:pass@host:port"
            )
        }
        val type = when (uri.scheme?.lowercase()) {
            "http", "https" -> Proxy.Type.HTTP
            "socks", "socks5" -> Proxy.Type.SOCKS
            else -> throw IllegalArgumentException(
                "Skema proxy tidak dikenal: ${uri.scheme}. Pakai http:// atau socks5://"
            )
        }
        val host = uri.host?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException(
                "Alamat proxy tidak lengkap. Contoh: http://127.0.0.1:7890"
            )
        val port = uri.port
        if (port !in 1..65535) {
            throw IllegalArgumentException(
                "Port proxy belum diisi atau di luar 1-65535. Contoh: http://127.0.0.1:7890"
            )
        }
        val userInfo = uri.rawUserInfo
        val username: String?
        val password: String?
        if (userInfo.isNullOrBlank()) {
            username = null
            password = null
        } else {
            val parts = userInfo.split(":", limit = 2)
            username = decodeUserInfo(parts[0]).takeIf { it.isNotBlank() }
            password = if (parts.size > 1) decodeUserInfo(parts[1]) else null
        }
        return ProxySpec(type, host, port, username, password)
    }

    private fun decodeUserInfo(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

    private fun applyProxyToBuilder(builder: OkHttpClient.Builder, spec: ProxySpec) {
        builder.proxy(Proxy(spec.type, InetSocketAddress(spec.host, spec.port)))
        if (spec.username != null) {
            if (spec.type == Proxy.Type.HTTP) {
                // Per-client HTTP proxy auth (Proxy-Authorization header).
                builder.proxyAuthenticator { _, response ->
                    if (response.request.header("Proxy-Authorization") != null) {
                        null
                    } else {
                        response.request.newBuilder()
                            .header(
                                "Proxy-Authorization",
                                Credentials.basic(spec.username, spec.password ?: "")
                            )
                            .build()
                    }
                }
            } else {
                // SOCKS: OkHttp has no per-client SOCKS auth; the JDK
                // consults the global Authenticator (see ProxyAuthRegistry).
                ProxyAuthRegistry.register(spec)
            }
        }
    }

    // One client per account+proxy, so connections and TLS sessions are
    // reused. Accounts are few, so the map stays tiny.
    private val clientCache = mutableMapOf<String, OkHttpClient>()

    /**
     * The OkHttpClient an account's API calls should use. Returns a plain
     * client (system network) when the account has no proxy, otherwise a
     * client routed through the account's proxy (with auth when the proxy
     * URL carries user:pass). Throws [IllegalArgumentException] when the
     * stored proxy string is malformed.
     */
    @Synchronized
    fun clientForAccount(account: Account): OkHttpClient {
        val key = "${account.id}|${account.proxy.orEmpty()}"
        clientCache[key]?.let { return it }
        val builder = OkHttpClient.Builder()
            .connectTimeout(MuseApiConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(MuseApiConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        parseProxy(account.proxy)?.let { applyProxyToBuilder(builder, it) }
        val client = builder.build()
        clientCache[key] = client
        return client
    }

    /** Forget cached clients of one account (call after its proxy changes). */
    @Synchronized
    fun evictClients(accountId: String) {
        clientCache.keys.filter { it.startsWith("$accountId|") }.forEach { clientCache.remove(it) }
    }

    // ---- Time zone -------------------------------------------------------

    /** True when [id] is a real IANA id (or "UTC"). */
    fun isValidTimeZoneId(id: String): Boolean =
        id.isNotBlank() && TimeZone.getAvailableIDs().contains(id)

    /** The account's zone, or the system zone when none is set/invalid. */
    fun effectiveTimeZone(account: Account): TimeZone {
        val id = account.timezone?.takeIf { it.isNotBlank() } ?: return TimeZone.getDefault()
        return if (isValidTimeZoneId(id)) TimeZone.getTimeZone(id) else TimeZone.getDefault()
    }

    /**
     * JavaScript that makes a WebView page believe it runs in [timeZoneId]:
     * it overrides `Date.prototype.getTimezoneOffset` (DST-aware, computed
     * per date via Intl) and forces `Intl.DateTimeFormat` to resolve to
     * the zone. Inject it with `evaluateJavascript` on every page load
     * (onPageStarted AND onPageFinished — pages are SPAs). Only affects
     * the page's own JavaScript; server-side signals are untouched.
     */
    fun timezoneSpoofScript(timeZoneId: String): String {
        require(isValidTimeZoneId(timeZoneId)) { "Zona waktu tidak dikenal: $timeZoneId" }
        val safeId = timeZoneId.replace("\\", "\\\\").replace("'", "\\'")
        return """
            (function(tz){
              function offsetMinutes(date){
                try{
                  var fmt=new Intl.DateTimeFormat('en-US',{timeZone:tz,hourCycle:'h23',year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',second:'2-digit'});
                  var p=fmt.formatToParts(date);
                  function v(t){var f=null;for(var i=0;i<p.length;i++){if(p[i].type===t){f=p[i];break;}}return f?Number(f.value):0;}
                  var asUTC=Date.UTC(v('year'),v('month')-1,v('day'),v('hour'),v('minute'),v('second'));
                  return Math.round((asUTC-date.getTime())/60000);
                }catch(e){return 0;}
              }
              Date.prototype.getTimezoneOffset=function(){return -offsetMinutes(this);};
              var OrigDTF=Intl.DateTimeFormat;
              function PatchedDTF(locales,options){
                options=Object.assign({},options,{timeZone:tz});
                return new OrigDTF(locales,options);
              }
              PatchedDTF.prototype=OrigDTF.prototype;
              if(OrigDTF.supportedLocalesOf){PatchedDTF.supportedLocalesOf=OrigDTF.supportedLocalesOf.bind(OrigDTF);}
              Intl.DateTimeFormat=PatchedDTF;
              var origResolved=OrigDTF.prototype.resolvedOptions;
              OrigDTF.prototype.resolvedOptions=function(){
                var r=origResolved.call(this);
                r.timeZone=tz;
                return r;
              };
            })('$safeId');
        """.trimIndent()
    }

    // ---- Proxy test ("Tes & cek IP") ------------------------------------

    private const val IP_ECHO_URL = "https://api.ipify.org?format=json"

    /**
     * Test a proxy string (blank = the system network): fetch the exit IP
     * through it, look up the exit IP's country/city (best-effort), and
     * check that muse.ai answers through it (best-effort). Never throws;
     * failures come back as [ProxyTestOutcome.Err] in Indonesian.
     */
    suspend fun testProxyConnection(proxyText: String?): ProxyTestOutcome =
        withContext(Dispatchers.IO) {
            val spec = try {
                parseProxy(proxyText)
            } catch (e: IllegalArgumentException) {
                return@withContext ProxyTestOutcome.Err(
                    e.message ?: "Proxy tidak valid."
                )
            }
            val client = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .apply { spec?.let { applyProxyToBuilder(this, it) } }
                .build()

            // 1) Exit IP through the proxy (or directly, when no proxy).
            val startedAt = System.currentTimeMillis()
            val exitIp: String
            val latencyMs: Long
            try {
                val request = Request.Builder().url(IP_ECHO_URL).get().build()
                client.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        if (response.code == 407) {
                            return@withContext ProxyTestOutcome.Err(
                                "Proxy menolak kredensial (auth gagal). " +
                                    "Periksa user/pass proxy."
                            )
                        }
                        return@withContext ProxyTestOutcome.Err(
                            "Server IP menjawab ${response.code}. " +
                                "Coba lagi atau periksa proxy."
                        )
                    }
                    exitIp = JSONObject(raw).optString("ip").takeIf { it.isNotBlank() }
                        ?: return@withContext ProxyTestOutcome.Err(
                            "Tidak bisa membaca IP keluar dari proxy."
                        )
                }
                latencyMs = System.currentTimeMillis() - startedAt
            } catch (e: Exception) {
                return@withContext ProxyTestOutcome.Err(proxyErrorMessage(e))
            }

            // 2) Country/city of the exit IP (best-effort, free lookup).
            var countryCode: String? = null
            var country: String? = null
            var city: String? = null
            try {
                val geoRequest = Request.Builder()
                    .url("http://ip-api.com/json/$exitIp?fields=status,country,countryCode,city")
                    .get()
                    .build()
                client.newCall(geoRequest).execute().use { response ->
                    if (response.isSuccessful) {
                        val geo = JSONObject(response.body?.string().orEmpty())
                        if (geo.optString("status") == "success") {
                            countryCode = geo.optString("countryCode").takeIf { it.isNotBlank() }
                            country = geo.optString("country").takeIf { it.isNotBlank() }
                            city = geo.optString("city").takeIf { it.isNotBlank() }
                        }
                    }
                }
            } catch (_: Exception) {
                // Location is a bonus; the IP + latency result stands.
            }

            // 3) Does muse.ai answer through this route? (best-effort.)
            var museStatus: Int? = null
            try {
                val museRequest = Request.Builder().url(MuseApiConfig.BASE_URL).get().build()
                client.newCall(museRequest).execute().use { response ->
                    museStatus = response.code
                }
            } catch (_: Exception) {
                // Leave null; shown as "muse.ai: tidak terjangkau".
            }

            ProxyTestOutcome.Ok(
                viaProxy = spec != null,
                exitIp = exitIp,
                countryCode = countryCode,
                country = country,
                city = city,
                latencyMs = latencyMs,
                museStatus = museStatus
            )
        }

    private fun proxyErrorMessage(e: Exception): String = when (e) {
        is SocketTimeoutException ->
            "Proxy tidak merespons (timeout). Periksa alamat/port proxy."
        is UnknownHostException ->
            "Host proxy tidak ditemukan. Periksa alamat proxy."
        is java.net.ConnectException ->
            "Tidak bisa terhubung ke proxy. Periksa alamat/port proxy."
        else ->
            "Tes proxy gagal: ${e.message ?: "kesalahan jaringan"}"
    }
}
