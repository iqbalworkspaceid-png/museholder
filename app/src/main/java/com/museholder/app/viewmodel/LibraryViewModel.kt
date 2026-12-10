package com.museholder.app.viewmodel

import android.content.Context
import android.os.StatFs
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.museholder.app.data.AccountStore
import com.museholder.app.data.ChatRepository
import com.museholder.app.data.GroupStore
import com.museholder.app.data.LibraryItem
import com.museholder.app.data.LibraryStore
import com.museholder.app.data.LibraryType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel Library & Penyimpanan: daftar media, filter, pemakaian
 * storage (data asli dari disk), pengumpulan dari chat, dan hapus.
 */
class LibraryViewModel(
    private val context: Context,
    private val accountStore: AccountStore,
    private val chatRepository: ChatRepository,
    private val groupStore: GroupStore,
    private val libraryStore: LibraryStore
) : ViewModel() {

    var items by mutableStateOf<List<LibraryItem>>(emptyList())
        private set

    /** Filter aktif; null = Semua. */
    var filter by mutableStateOf<LibraryType?>(null)
        private set

    var collecting by mutableStateOf(false)
        private set

    /** Pesan hasil pengumpulan terakhir (atau null kalau belum ada). */
    var collectMessage by mutableStateOf<String?>(null)
        private set

    /** Pesan hasil impor terakhir (atau null kalau belum ada). */
    var importMessage by mutableStateOf<String?>(null)
        private set

    /** Byte yang dipakai library (file yang masih ada di disk). */
    var usedBytes by mutableStateOf(0L)
        private set

    /** Byte kosong di partisi penyimpanan internal aplikasi. */
    var freeBytes by mutableStateOf(0L)
        private set

    var bytesByType by mutableStateOf<Map<LibraryType, Long>>(emptyMap())
        private set

    val filteredItems: List<LibraryItem>
        get() {
            val f = filter
            return if (f == null) items else items.filter { it.type == f }
        }

    fun countFor(type: LibraryType?): Int {
        return if (type == null) items.size else items.count { it.type == type }
    }

    init {
        refresh()
    }

    fun refresh() {
        items = libraryStore.listItems()
        usedBytes = libraryStore.usedBytes()
        bytesByType = libraryStore.bytesByType()
        freeBytes = try {
            StatFs(context.filesDir.path).availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun applyFilter(type: LibraryType?) {
        filter = type
    }

    /** Pindai riwayat chat dan unduh media baru ke library. */
    fun collect() {
        if (collecting) return
        collecting = true
        collectMessage = null
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                libraryStore.collectFromChats(accountStore, chatRepository, groupStore)
            }
            refresh()
            collectMessage = if (added > 0) {
                "$added media baru disimpan ke library."
            } else {
                "Tidak ada media baru di chat."
            }
            collecting = false
        }
    }

    /** Hapus permanen: file dihapus dari disk, bar pemakaian ikut turun. */
    fun delete(item: LibraryItem) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { libraryStore.deleteItem(item) }
            refresh()
        }
    }

    /** Simpan file yang dibagikan/dipilih dari HP ke library. */
    fun importUris(uris: List<android.net.Uri>, resolver: android.content.ContentResolver) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                uris.sumOf { libraryStore.importUri(it, resolver) }
            }
            refresh()
            importMessage = if (added > 0) {
                "$added media disimpan ke library."
            } else {
                "File tidak bisa disimpan ke library — jenisnya mungkin tidak dikenal."
            }
        }
    }

    /** Simpan tautan media dari teks yang dibagikan ke library. */
    fun importSharedText(text: String) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                libraryStore.importSharedText(text)
            }
            refresh()
            importMessage = if (added > 0) {
                "$added media disimpan ke library."
            } else {
                "Tidak ada tautan media di teks yang dibagikan."
            }
        }
    }

    fun clearMessage() {
        collectMessage = null
        importMessage = null
    }
}

class LibraryViewModelFactory(
    private val context: Context,
    private val accountStore: AccountStore,
    private val chatRepository: ChatRepository,
    private val groupStore: GroupStore,
    private val libraryStore: LibraryStore
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LibraryViewModel::class.java)) {
            return LibraryViewModel(
                context, accountStore, chatRepository, groupStore, libraryStore
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
