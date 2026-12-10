package com.museholder.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.museholder.app.data.AccountStore
import com.museholder.app.data.ChatRepository
import com.museholder.app.data.GroupStore
import com.museholder.app.data.LibraryItem
import com.museholder.app.data.LibraryStore
import com.museholder.app.data.LibraryType
import com.museholder.app.data.ConnectionMode
import com.museholder.app.data.ThemeMode
import com.museholder.app.data.formatLibraryDate
import com.museholder.app.data.formatSize
import com.museholder.app.viewmodel.LibraryViewModel
import com.museholder.app.viewmodel.LibraryViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pengaturan + Library + Penyimpanan ala mockup UI baru.
 *
 * - Tampilan: mode malam beneran (ikut sistem / terang / gelap).
 * - Library: media dari balasan chat yang sudah diunduh ke penyimpanan
 *   internal; filter per jenis; pratinjau; tiap item BISA DIHAPUS
 *   (konfirmasi dulu) dan file-nya benar-benar terhapus dari disk.
 * - Penyimpanan: pemakaian asli dari disk, rincian per jenis.
 * Kalau belum ada media, tampilkan empty state jujur — tanpa data contoh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    store: AccountStore,
    chatRepository: ChatRepository,
    groupStore: GroupStore,
    libraryStore: LibraryStore,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    connectionMode: ConnectionMode,
    onConnectionModeChange: (ConnectionMode) -> Unit,
    disguiseDevice: Boolean,
    onDisguiseDeviceChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    /** File yang baru dibagikan dari aplikasi lain (Bagikan ke My.Muse). */
    sharedUris: List<Uri> = emptyList(),
    /** Teks yang baru dibagikan dari aplikasi lain. */
    sharedText: String? = null,
    /** Dipanggil setelah file/teks yang dibagikan selesai diproses. */
    onSharedConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val vm: LibraryViewModel = viewModel(
        factory = LibraryViewModelFactory(
            context.applicationContext, store, chatRepository, groupStore, libraryStore
        )
    )
    var itemToDelete by remember { mutableStateOf<LibraryItem?>(null) }
    var previewItem by remember { mutableStateOf<LibraryItem?>(null) }

    // File/teks yang dibagikan dari aplikasi lain: simpan ke library
    // begitu layar ini dibuka, lalu bersihkan supaya tidak dobel.
    LaunchedEffect(sharedUris, sharedText) {
        if (sharedUris.isNotEmpty()) {
            vm.importUris(sharedUris, context.contentResolver)
            onSharedConsumed()
        } else if (sharedText != null) {
            vm.importSharedText(sharedText)
            onSharedConsumed()
        }
    }

    // Pilih file dari HP untuk disimpan ke library.
    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) vm.importUris(uris, context.contentResolver)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Pengaturan",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Serif
                        )
                        Text(
                            "Tampilan dan library semua akun.",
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---- Tampilan ----
            item {
                SettingCard(title = "Tampilan") {
                    Text(
                        "Mode malam mengikuti gaya My.Muse: slate gelap hangat " +
                            "dengan aksen clay yang sama.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeModeChip(
                            label = "Ikut sistem",
                            selected = themeMode == ThemeMode.SYSTEM,
                            onClick = { onThemeModeChange(ThemeMode.SYSTEM) }
                        )
                        ThemeModeChip(
                            label = "Terang",
                            selected = themeMode == ThemeMode.LIGHT,
                            onClick = { onThemeModeChange(ThemeMode.LIGHT) }
                        )
                        ThemeModeChip(
                            label = "Gelap",
                            selected = themeMode == ThemeMode.DARK,
                            onClick = { onThemeModeChange(ThemeMode.DARK) }
                        )
                    }
                }
            }

            // ---- Perangkat ----
            item {
                SettingCard(title = "Perangkat") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Samarkan perangkat",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = disguiseDevice,
                            onCheckedChange = onDisguiseDeviceChange
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Saat menyala, WebView memakai identitas Android generik " +
                            "tanpa model HP, jadi sesi login dari aplikasi tidak " +
                            "tampil sebagai \"POCO F3\" di menu Aktivitas login Meta. " +
                            "Hanya berlaku untuk login baru; sesi lama tetap tampil " +
                            "sampai logout atau kedaluwarsa.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---- Sambungan ----
            item {
                SettingCard(title = "Sambungan") {
                    Text(
                        "Kalau proxy tiba-tiba lepas, koneksi ke Muse ikut putus. " +
                            "Otomatis: aplikasi nyambung ulang sendiri. Manual: aplikasi " +
                            "diam sampai kamu pencet \"Sambungkan ulang\" di layar chat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeModeChip(
                            label = "Otomatis",
                            selected = connectionMode == ConnectionMode.OTOMATIS,
                            onClick = { onConnectionModeChange(ConnectionMode.OTOMATIS) }
                        )
                        ThemeModeChip(
                            label = "Manual",
                            selected = connectionMode == ConnectionMode.MANUAL,
                            onClick = { onConnectionModeChange(ConnectionMode.MANUAL) }
                        )
                    }
                }
            }

            // ---- Library ----
            item {
                SettingCard(title = "Library") {
                    Text(
                        "Semua file dari semua akun, kayak library di Muse. " +
                            "Bisa juga dari Galeri atau Telegram lewat " +
                            "\"Bagikan → My.Muse\", atau pilih langsung dari HP.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.collect() },
                            enabled = !vm.collecting
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (vm.collecting) "Mengumpulkan…" else "Kumpulkan dari chat")
                        }
                        OutlinedButton(
                            onClick = { pickMedia.launch("*/*") }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Tambah media")
                        }
                    }
                    vm.collectMessage?.let { message ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    vm.importMessage?.let { message ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LibraryFilterChip(
                            label = "Semua",
                            count = vm.countFor(null),
                            selected = vm.filter == null,
                            onClick = { vm.applyFilter(null) }
                        )
                        LibraryType.entries.forEach { type ->
                            LibraryFilterChip(
                                label = type.label,
                                count = vm.countFor(type),
                                selected = vm.filter == type,
                                onClick = { vm.applyFilter(type) }
                            )
                        }
                    }
                }
            }

            if (vm.filteredItems.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.FolderOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Library masih kosong",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Serif
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Belum ada media dari balasan chat. Tekan " +
                                "\"Kumpulkan dari chat\" untuk mencari gambar, " +
                                "video, dan file di riwayat obrolanmu — atau " +
                                "\"Tambah media\" untuk memilih file dari HP, " +
                                "atau \"Bagikan → My.Muse\" dari Galeri dan Telegram.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(vm.filteredItems.chunked(2)) { rowItems ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowItems.forEach { item ->
                            LibraryItemCard(
                                item = item,
                                libraryStore = libraryStore,
                                onOpen = { previewItem = item },
                                onDelete = { itemToDelete = item },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // ---- Penyimpanan ----
            item {
                val total = vm.usedBytes + vm.freeBytes
                SettingCard(title = "Penyimpanan") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Terpakai",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            if (total > 0) {
                                "${formatSize(vm.usedBytes)} dari ${formatSize(total)}"
                            } else {
                                formatSize(vm.usedBytes)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    StorageBar(
                        bytesByType = vm.bytesByType,
                        total = total,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        vm.bytesByType.entries.sortedByDescending { it.value }
                            .forEach { (type, bytes) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(typeColor(type))
                                    )
                                    Text(
                                        type.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        formatSize(bytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Hapus media yang sudah tidak terpakai dari library di " +
                            "atas untuk mengosongkan ruang — file-nya benar-benar " +
                            "dihapus dari HP ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(72.dp))
            }
        }
    }

    // ---- Dialog hapus (konfirmasi) ----
    itemToDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Hapus media ini?") },
            text = {
                Text(
                    "\"${item.name}\" (${formatSize(item.sizeBytes)}) akan " +
                        "dihapus dari penyimpanan HP ini dan tidak bisa " +
                        "dikembalikan."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(item)
                    itemToDelete = null
                    if (previewItem?.id == item.id) previewItem = null
                }) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text("Batal") }
            }
        )
    }

    // ---- Dialog pratinjau ----
    previewItem?.let { item ->
        Dialog(onDismissRequest = { previewItem = null }) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    PreviewContent(item = item, libraryStore = libraryStore)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${item.type.label} · ${formatSize(item.sizeBytes)} · " +
                            "${formatLibraryDate(item.savedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Dari ${item.accountName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { previewItem = null },
                            modifier = Modifier.weight(1f)
                        ) { Text("Tutup") }
                        Button(
                            onClick = {
                                openWithExternalApp(context, libraryStore, item)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Buka") }
                        IconButton(onClick = { itemToDelete = item }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Hapus media",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = FontFamily.Serif
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ThemeModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(99.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.inverseSurface,
            selectedLabelColor = MaterialTheme.colorScheme.inverseOnSurface
        )
    )
}

@Composable
private fun LibraryFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text("$label · $count") },
        shape = RoundedCornerShape(99.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.inverseSurface,
            selectedLabelColor = MaterialTheme.colorScheme.inverseOnSurface
        )
    )
}

@Composable
private fun LibraryItemCard(
    item: LibraryItem,
    libraryStore: LibraryStore,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.clickable(onClick = onOpen)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(typeSoftColor(item.type)),
                contentAlignment = Alignment.Center
            ) {
                LibraryThumb(
                    item = item,
                    libraryStore = libraryStore,
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(32.dp)
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            RoundedCornerShape(99.dp)
                        )
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Hapus ${item.name}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2
                )
                Text(
                    "${formatSize(item.sizeBytes)} · ${formatLibraryDate(item.savedAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Thumbnail: gambar/video dari file lokal, ikon untuk jenis lain. */
@Composable
private fun LibraryThumb(
    item: LibraryItem,
    libraryStore: LibraryStore,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, item.id) {
        value = withContext(Dispatchers.IO) { loadThumb(libraryStore, item, 512) }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Icon(
            imageVector = when (item.type) {
                LibraryType.GAMBAR -> Icons.Default.Image
                LibraryType.VIDEO -> Icons.Default.Movie
                LibraryType.AUDIO -> Icons.Default.Audiotrack
                LibraryType.DOKUMEN -> Icons.Default.Description
                LibraryType.FILE -> Icons.Default.InsertDriveFile
            },
            contentDescription = null,
            tint = typeColor(item.type),
            modifier = Modifier.size(34.dp)
        )
    }
}

/** Isi pratinjau: gambar besar, atau ikon + info untuk jenis lain. */
@Composable
private fun PreviewContent(item: LibraryItem, libraryStore: LibraryStore) {
    val bitmap by produceState<Bitmap?>(initialValue = null, item.id) {
        value = withContext(Dispatchers.IO) {
            if (item.type == LibraryType.GAMBAR) {
                loadThumb(libraryStore, item, 1080)
            } else {
                null
            }
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = item.name,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(typeSoftColor(item.type)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when (item.type) {
                    LibraryType.GAMBAR -> Icons.Default.Image
                    LibraryType.VIDEO -> Icons.Default.Movie
                    LibraryType.AUDIO -> Icons.Default.Audiotrack
                    LibraryType.DOKUMEN -> Icons.Default.Description
                    LibraryType.FILE -> Icons.Default.InsertDriveFile
                },
                contentDescription = null,
                tint = typeColor(item.type),
                modifier = Modifier.size(48.dp)
            )
        }
    }
}

/** Muat thumbnail dari file lokal (gambar di-sampling, video frame pertama). */
private fun loadThumb(store: LibraryStore, item: LibraryItem, maxSize: Int): Bitmap? {
    val file = store.fileFor(item) ?: return null
    return try {
        when (item.type) {
            LibraryType.GAMBAR -> decodeSampledBitmap(file, maxSize)
            LibraryType.VIDEO -> {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.path)
                    retriever.getFrameAtTime(0)
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }
            }
            else -> null
        }
    } catch (_: Exception) {
        null
    }
}

private fun decodeSampledBitmap(file: File, maxSize: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val largest = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (largest / sample > maxSize) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.path, opts)
}

/** Bar pemakaian tersegmentasi per jenis (data asli). */
@Composable
private fun StorageBar(
    bytesByType: Map<LibraryType, Long>,
    total: Long,
    modifier: Modifier = Modifier
) {
    if (total <= 0) {
        LinearProgressIndicator(
            progress = 0f,
            modifier = modifier.height(10.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
        return
    }
    Row(
        modifier = modifier
            .height(10.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        bytesByType.entries.sortedByDescending { it.value }.forEach { (type, bytes) ->
            if (bytes > 0) {
                Box(
                    modifier = Modifier
                        .weight(bytes.toFloat() / total.toFloat())
                        .height(10.dp)
                        .background(typeColor(type))
                )
            }
        }
    }
}

private fun typeColor(type: LibraryType): Color = when (type) {
    LibraryType.GAMBAR -> Color(0xFF527A4E)
    LibraryType.VIDEO -> Color(0xFFD97757)
    LibraryType.AUDIO -> Color(0xFF8E6FB8)
    LibraryType.FILE -> Color(0xFF5B7FA6)
    LibraryType.DOKUMEN -> Color(0xFF9A6B1E)
}

private fun typeSoftColor(type: LibraryType): Color = when (type) {
    LibraryType.GAMBAR -> Color(0xFFE4EDDD)
    LibraryType.VIDEO -> Color(0xFFF6E9E1)
    LibraryType.AUDIO -> Color(0xFFECE4F4)
    LibraryType.FILE -> Color(0xFFE3EAF2)
    LibraryType.DOKUMEN -> Color(0xFFF6ECD4)
}

/** Buka file dengan aplikasi lain lewat FileProvider. */
private fun openWithExternalApp(context: Context, store: LibraryStore, item: LibraryItem) {
    val file = store.fileFor(item) ?: return
    val uri: Uri = try {
        FileProvider.getUriForFile(context, "com.museholder.app.fileprovider", file)
    } catch (_: Exception) {
        return
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeFor(item))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Buka ${item.name}"))
    } catch (_: Exception) {
        // Tidak ada aplikasi yang bisa membuka jenis file ini.
    }
}

private fun mimeFor(item: LibraryItem): String {
    val ext = item.fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        "avi" -> "video/x-msvideo"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "m4a" -> "audio/mp4"
        "flac" -> "audio/flac"
        "pdf" -> "application/pdf"
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        else -> "*/*"
    }
}
