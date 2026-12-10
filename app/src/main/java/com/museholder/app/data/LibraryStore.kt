package com.museholder.app.data

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Jenis media di library, sesuai filter mockup Pengaturan. */
enum class LibraryType(val label: String) {
    GAMBAR("Gambar"),
    VIDEO("Video"),
    AUDIO("Audio"),
    FILE("File"),
    DOKUMEN("Dokumen");

    companion object {
        fun fromLabel(label: String): LibraryType? =
            entries.firstOrNull { it.label == label }
    }
}

/** Satu item media yang tersimpan di penyimpanan internal aplikasi. */
data class LibraryItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: LibraryType,
    val sizeBytes: Long,
    val savedAtMillis: Long = System.currentTimeMillis(),
    val accountName: String,
    val sourceUrl: String,
    val fileName: String
)

/**
 * Library media: file-file dari balasan chat (gambar, video, audio,
 * dokumen) yang diunduh ke penyimpanan internal aplikasi (direktori
 * "library") dan dicatat di index.json. File hanya ada di HP ini.
 *
 * Pengumpulan media bersifat best-effort: balasan asisten saat ini
 * disimpan sebagai teks, jadi URL media dicari dari teks balasan
 * (tautan langsung dan markdown `![](url)` / `[nama](url)`). URL yang
 * sudah pernah diunduh dilewati. Kalau tidak ada media di chat, library
 * tetap kosong — tidak ada data contoh.
 *
 * Penghapusan bersifat permanen: file dihapus dari disk dan entrinya
 * dihapus dari indeks, sehingga bar pemakaian ikut berkurang.
 */
class LibraryStore(private val context: Context) {

    private val dir: File
        get() = File(context.filesDir, "library").apply { if (!exists()) mkdirs() }

    private val indexFile: File
        get() = File(dir, "index.json")

    private val plainClient = OkHttpClient()

    // -- indeks -------------------------------------------------------------

    fun listItems(): List<LibraryItem> {
        val file = indexFile
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                LibraryItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    type = LibraryType.fromLabel(o.optString("type"))
                        ?: LibraryType.FILE,
                    sizeBytes = o.optLong("sizeBytes"),
                    savedAtMillis = o.optLong("savedAtMillis"),
                    accountName = o.optString("accountName"),
                    sourceUrl = o.optString("sourceUrl"),
                    fileName = o.optString("fileName")
                )
            }.sortedByDescending { it.savedAtMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveIndex(items: List<LibraryItem>) {
        try {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("type", item.type.label)
                    put("sizeBytes", item.sizeBytes)
                    put("savedAtMillis", item.savedAtMillis)
                    put("accountName", item.accountName)
                    put("sourceUrl", item.sourceUrl)
                    put("fileName", item.fileName)
                })
            }
            indexFile.writeText(arr.toString())
        } catch (_: Exception) {
            // Indeks gagal ditulis; file yang sudah terunduh tetap ada.
        }
    }

    /** File lokal untuk satu item (null kalau file-nya sudah tidak ada). */
    fun fileFor(item: LibraryItem): File? {
        val file = File(dir, item.fileName)
        return if (file.exists()) file else null
    }

    /** Total byte yang dipakai library (hanya file yang masih ada). */
    fun usedBytes(): Long {
        return listItems().sumOf { item ->
            fileFor(item)?.length() ?: 0L
        }
    }

    /** Byte per jenis media (hanya file yang masih ada). */
    fun bytesByType(): Map<LibraryType, Long> {
        val out = mutableMapOf<LibraryType, Long>()
        listItems().forEach { item ->
            val size = fileFor(item)?.length() ?: 0L
            if (size > 0) out[item.type] = (out[item.type] ?: 0L) + size
        }
        return out
    }

    /**
     * Hapus satu item: file dihapus dari disk dan entrinya dihapus dari
     * indeks. Mengembalikan true kalau file berhasil dihapus (atau sudah
     * tidak ada) dan indeks ikut diperbarui.
     */
    fun deleteItem(item: LibraryItem): Boolean {
        return try {
            fileFor(item)?.delete()
            val remaining = listItems().filter { it.id != item.id }
            saveIndex(remaining)
            true
        } catch (_: Exception) {
            false
        }
    }

    // -- pengumpulan dari riwayat chat --------------------------------------

    /**
     * Pindai riwayat chat semua akun (dan grup) untuk URL media, unduh
     * yang belum ada, dan kembalikan jumlah item baru yang tersimpan.
     * Berjalan di thread IO pemanggil; jangan dipanggil dari UI thread.
     */
    fun collectFromChats(
        accountStore: AccountStore,
        chatRepository: ChatRepository,
        groupStore: GroupStore
    ): Int {
        val knownUrls = listItems().map { it.sourceUrl }.toSet()
        val items = listItems().toMutableList()
        var added = 0

        val accounts = accountStore.getAccounts()
        for (account in accounts) {
            val messages = chatRepository.loadMessages(account.id)
            for (message in messages) {
                if (message.role != "assistant") continue
                for (url in extractMediaUrls(message.text)) {
                    if (url in knownUrls || items.any { it.sourceUrl == url }) continue
                    val client = try {
                        AccountNetwork.clientForAccount(account)
                    } catch (_: Exception) {
                        plainClient
                    }
                    downloadUrl(url, account.displayName, client)?.let { item ->
                        items += item
                        added++
                    }
                }
            }
        }

        // Riwayat grup: unduh dengan client anggota pertama yang masih ada.
        val groups = groupStore.getGroups()
        for (group in groups) {
            val members = group.memberAccountIds.mapNotNull { accountStore.getAccount(it) }
            val client = members.firstOrNull()?.let {
                try {
                    AccountNetwork.clientForAccount(it)
                } catch (_: Exception) {
                    plainClient
                }
            } ?: plainClient
            val messages = groupStore.loadMessages(group.id)
            for (message in messages) {
                if (message.isUser) continue
                for (url in extractMediaUrls(message.text)) {
                    if (url in knownUrls || items.any { it.sourceUrl == url }) continue
                    downloadUrl(url, group.name, client)?.let { item ->
                        items += item
                        added++
                    }
                }
            }
        }

        if (added > 0) saveIndex(items)
        return added
    }

    /** Cari URL media di teks: markdown image/link dan URL telanjang. */
    fun extractMediaUrls(text: String): List<String> {
        val found = linkedSetOf<String>()
        val urlRegex = Regex("""https?://[^\s)\"'<>]+""")
        for (match in urlRegex.findAll(text)) {
            val cleaned = match.value.trimEnd('.', ',', ';', ':', '!', '?')
            if (classifyUrl(cleaned) != null) found += cleaned
        }
        return found.toList()
    }

    /**
     * Klasifikasi dari ekstensi file; null kalau bukan media/file yang
     * dikenal (mis. tautan web biasa — tidak diunduh).
     */
    private fun classifyExtension(ext: String): LibraryType? {
        return when (ext.lowercase()) {
            "png", "jpg", "jpeg", "webp", "gif", "bmp" -> LibraryType.GAMBAR
            "mp4", "webm", "mov", "mkv", "avi" -> LibraryType.VIDEO
            "mp3", "wav", "ogg", "m4a", "flac" -> LibraryType.AUDIO
            "pdf", "doc", "docx", "txt", "md" -> LibraryType.DOKUMEN
            "zip", "rar", "7z", "apk", "epub", "csv", "xls", "xlsx", "ppt", "pptx" ->
                LibraryType.FILE
            else -> null
        }
    }

    /** Klasifikasi URL dari ekstensi path-nya; null kalau bukan media/file. */
    private fun classifyUrl(url: String): Pair<LibraryType, String>? {
        val path = url.substringBefore('?').substringBefore('#')
        val ext = path.substringAfterLast('.', "").lowercase()
        if (ext.isBlank()) return null
        val type = classifyExtension(ext) ?: return null
        return type to ext
    }

    /** Batas unduh per file: 100 MB, supaya satu tautan tidak menghabiskan storage. */
    private val maxDownloadBytes = 100L * 1024L * 1024L

    private fun downloadUrl(
        url: String,
        accountName: String,
        client: OkHttpClient
    ): LibraryItem? {
        val (type, ext) = classifyUrl(url) ?: return null
        val name = fileNameFromUrl(url, ext)
        return try {
            val request = Request.Builder().url(url).get().build()
            val callClient = client.newBuilder()
                .callTimeout(60, TimeUnit.SECONDS)
                .build()
            callClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val fileName = "${UUID.randomUUID()}.$ext"
                val outFile = File(dir, fileName)
                var total = 0L
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > maxDownloadBytes) {
                                outFile.delete()
                                return null
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (total == 0L) {
                    outFile.delete()
                    return null
                }
                LibraryItem(
                    name = name,
                    type = type,
                    sizeBytes = total,
                    accountName = accountName,
                    sourceUrl = url,
                    fileName = fileName
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fileNameFromUrl(url: String, ext: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val raw = path.substringAfterLast('/').ifBlank { "media" }
        val decoded = try {
            URLDecoder.decode(raw, "UTF-8")
        } catch (_: Exception) {
            raw
        }
        val cleaned = decoded.replace(Regex("[^A-Za-z0-9._\\- ]"), "_").take(80)
        return if (cleaned.substringAfterLast('.', "").equals(ext, ignoreCase = true)) {
            cleaned
        } else {
            "$cleaned.$ext"
        }
    }

    // -- impor dari HP (Bagikan / Tambah media) ------------------------------

    /**
     * Simpan satu file yang dibagikan dari aplikasi lain (Galeri,
     * Telegram, browser) atau dipilih lewat "Tambah media" ke library.
     * Mengembalikan 1 kalau tersimpan, 0 kalau gagal atau jenisnya
     * tidak dikenal. File disalin ke penyimpanan internal aplikasi,
     * jadi tetap ada walau file aslinya dihapus dari HP.
     * Berjalan di thread IO pemanggil; jangan dipanggil dari UI thread.
     */
    fun importUri(uri: Uri, resolver: ContentResolver): Int {
        val displayName = queryDisplayName(resolver, uri) ?: "media"
        val mime = try {
            resolver.getType(uri)
        } catch (_: Exception) {
            null
        }
        val ext = extensionFrom(displayName, mime) ?: return 0
        val type = classifyExtension(ext) ?: return 0
        return try {
            val input: InputStream = resolver.openInputStream(uri) ?: return 0
            val fileName = "${UUID.randomUUID()}.$ext"
            val outFile = File(dir, fileName)
            var total = 0L
            input.use { stream ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxDownloadBytes) {
                            outFile.delete()
                            return 0
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            if (total == 0L) {
                outFile.delete()
                return 0
            }
            val cleanName = displayName
                .replace(Regex("[^A-Za-z0-9._\\- ]"), "_").take(80)
            val item = LibraryItem(
                name = if (cleanName.substringAfterLast('.', "")
                        .equals(ext, ignoreCase = true)
                ) cleanName else "$cleanName.$ext",
                type = type,
                sizeBytes = total,
                accountName = "Dari HP",
                sourceUrl = "dibagikan://$fileName",
                fileName = fileName
            )
            val items = listItems().toMutableList().apply { add(item) }
            saveIndex(items)
            1
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Teks yang dibagikan dari aplikasi lain: kalau di dalamnya ada
     * tautan media (gambar/video/file), unduh tautan itu ke library.
     * Mengembalikan jumlah media baru yang tersimpan.
     */
    fun importSharedText(text: String): Int {
        val urls = extractMediaUrls(text)
        if (urls.isEmpty()) return 0
        val knownUrls = listItems().map { it.sourceUrl }.toSet()
        val items = listItems().toMutableList()
        var added = 0
        for (url in urls) {
            if (url in knownUrls || items.any { it.sourceUrl == url }) continue
            downloadUrl(url, "Dibagikan", plainClient)?.let { item ->
                items += item
                added++
            }
        }
        if (added > 0) saveIndex(items)
        return added
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        return try {
            var cursor: Cursor? = null
            try {
                cursor = resolver.query(
                    uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    cursor.getString(0)
                } else {
                    uri.lastPathSegment?.substringAfterLast('/')
                }
            } finally {
                cursor?.close()
            }
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/')
        }
    }

    /** Ekstensi dari nama file, atau ditebak dari MIME type. */
    private fun extensionFrom(displayName: String, mime: String?): String? {
        val fromName = displayName.substringAfterLast('.', "").lowercase()
        if (fromName.isNotBlank() && fromName != displayName.lowercase()) return fromName
        return mimeToExt(mime)
    }

    private fun mimeToExt(mime: String?): String? {
        return when (mime?.lowercase()) {
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/bmp" -> "bmp"
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            "video/x-matroska" -> "mkv"
            "video/x-msvideo" -> "avi"
            "audio/mpeg" -> "mp3"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/ogg" -> "ogg"
            "audio/mp4" -> "m4a"
            "audio/flac" -> "flac"
            "application/pdf" -> "pdf"
            "text/plain" -> "txt"
            "text/markdown" -> "md"
            "application/zip" -> "zip"
            "application/epub+zip" -> "epub"
            else -> null
        }
    }
}

/** Format ukuran byte ala Indonesia: "860 KB", "2,4 MB". */
fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    if (bytes < 1024 * 1024) return "${bytes / 1024} KB"
    return String.format(Locale("id", "ID"), "%.1f MB", bytes / (1024.0 * 1024.0))
}

/** Format tanggal ala Indonesia: "09 Des 2026". */
fun formatLibraryDate(millis: Long): String {
    val sdf = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))
    return sdf.format(Date(millis))
}
