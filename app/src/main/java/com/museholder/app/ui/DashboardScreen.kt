package com.museholder.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.museholder.app.R
import com.museholder.app.data.Account
import com.museholder.app.data.AccountStore
import com.museholder.app.data.ChatGroup
import com.museholder.app.data.ChatRepository
import com.museholder.app.data.GroupStore
import com.museholder.app.viewmodel.DashboardViewModel
import com.museholder.app.viewmodel.DashboardViewModelFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Beranda My.Muse ala mockup UI baru: judul serif, 3 kartu statistik,
 * pencarian akun, kartu akun (avatar huruf, pill status, pesan terakhir,
 * bar tugas, chip zona waktu/proxy), lalu daftar grup.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    store: AccountStore,
    groupStore: GroupStore,
    chatRepository: ChatRepository,
    onAddAccount: () -> Unit,
    onOpenChat: (String) -> Unit,
    onCreateGroup: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onOpenLibrary: () -> Unit
) {
    val vm: DashboardViewModel = viewModel(
        factory = DashboardViewModelFactory(store, groupStore, chatRepository)
    )
    var accountToDelete by remember { mutableStateOf<Account?>(null) }
    var query by remember { mutableStateOf("") }

    // Muat ulang daftar akun dan grup setiap kali kembali ke dashboard,
    // supaya grup yang baru dibuat atau dihapus langsung terlihat.
    LaunchedEffect(Unit) { vm.refresh() }

    val shownAccounts = remember(vm.accounts, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) vm.accounts else vm.accounts.filter {
            it.displayName.lowercase().contains(q)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Ikon aplikasi (pixel-art) seperti di pratinjau.
                        // PENTING: pakai PNG foreground langsung, BUKAN
                        // R.mipmap.ic_launcher — ikon launcher di API 26+
                        // adalah AdaptiveIconDrawable (XML) dan
                        // painterResource tidak bisa memuatnya, aplikasi
                        // langsung crash saat Beranda dibuka (build #11).
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = "Ikon My.Muse",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                "My.Muse",
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = FontFamily.Serif
                            )
                            Text(
                                "Semua akun, satu tempat",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenLibrary) {
                        Icon(Icons.Default.Folder, contentDescription = "Library & Pengaturan")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddAccount) {
                Icon(Icons.Default.Add, contentDescription = "Tambah akun")
            }
        }
    ) { padding ->
        if (vm.accounts.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Belum ada akun",
                    style = MaterialTheme.typography.headlineMedium,
                    fontFamily = FontFamily.Serif
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Tambah akun Muse pertama kamu. Cookie sesi dimasukkan " +
                        "sendiri di dalam aplikasi dan hanya tersimpan di HP ini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onAddAccount) { Text("Tambah Akun") }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        "Akun kamu",
                        style = MaterialTheme.typography.displaySmall,
                        fontFamily = FontFamily.Serif,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        "Pilih akun untuk lanjut ngobrol, atau tambah akun baru.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard(
                            number = vm.accounts.size.toString(),
                            label = "Akun tersimpan",
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            number = vm.groups.size.toString(),
                            label = "Grup",
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            number = vm.totalMessages.toString(),
                            label = "Total pesan",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Cari akun…") },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (shownAccounts.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "Akun tidak ditemukan",
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = FontFamily.Serif
                            )
                            Text(
                                "Tidak ada akun yang cocok dengan pencarianmu.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(shownAccounts, key = { it.id }) { account ->
                        AccountCard(
                            account = account,
                            isActive = account.id == vm.activeAccountId,
                            onOpenChat = { onOpenChat(account.id) },
                            onSetActive = { vm.setActive(account.id) },
                            onDelete = { accountToDelete = account }
                        )
                    }
                }

                item {
                    Text(
                        "Grup",
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = FontFamily.Serif,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    Text(
                        "Ngobrol dengan beberapa akun sekaligus dalam satu ruang.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (vm.groups.isEmpty()) {
                    item {
                        Text(
                            "Belum ada grup. Buat grup untuk mengobrol dengan " +
                                "beberapa akun sekaligus.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(vm.groups, key = { it.id }) { group ->
                        GroupCard(
                            group = group,
                            accounts = vm.accounts,
                            onOpen = { onOpenGroup(group.id) }
                        )
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onCreateGroup,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Buat Grup") }
                    Spacer(Modifier.height(72.dp))
                }
            }
        }
    }

    accountToDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { accountToDelete = null },
            title = { Text("Hapus akun?") },
            text = {
                Text(
                    "Akun \"${account.displayName}\" dan riwayat obrolannya di HP ini " +
                        "akan dihapus. Cookie yang tersimpan ikut terhapus."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteAccount(account.id)
                    accountToDelete = null
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { accountToDelete = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun StatCard(number: String, label: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                number,
                style = MaterialTheme.typography.displaySmall,
                fontFamily = FontFamily.Serif
            )
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AccountCard(
    account: Account,
    isActive: Boolean,
    onOpenChat: () -> Unit,
    onSetActive: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AccountAvatar(
                    accountId = account.id,
                    displayName = account.displayName
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        account.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Tugas: ${account.tasksDone}/${account.taskCount} selesai",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    StatusPill(active = isActive)
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Hapus akun",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        if (account.lastChatPreview.isBlank()) {
                            "Belum ada obrolan"
                        } else {
                            "Terakhir: ${account.lastChatPreview}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2
                    )
                    if (account.lastChatAtMillis > 0) {
                        Text(
                            formatTime(account.lastChatAtMillis),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Bar tugas (data asli akun, bukan kuota): selesai / total.
            if (account.taskCount > 0) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Tugas selesai",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "${account.tasksDone}/${account.taskCount}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = account.tasksDone.toFloat() / account.taskCount.toFloat(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(text = account.timezone ?: "Bawaan sistem")
                Chip(text = if (account.proxy.isNullOrBlank()) "Tanpa proxy" else "Proxy aktif")
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenChat,
                    modifier = Modifier.weight(1f)
                ) { Text("Buka Chat") }
                if (!isActive) {
                    OutlinedButton(onClick = onSetActive) { Text("Jadikan Aktif") }
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(99.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun GroupCard(
    group: ChatGroup,
    accounts: List<Account>,
    onOpen: () -> Unit
) {
    val members = group.memberAccountIds.mapNotNull { id ->
        accounts.firstOrNull { it.id == id }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StackedAvatars(
                accounts = members.map { it.id to it.displayName },
                size = 44.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    group.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (members.isEmpty()) {
                        "Anggota sudah dihapus"
                    } else {
                        "${members.size} akun · ${members.joinToString(", ") { it.displayName }}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            Button(onClick = onOpen) { Text("Buka") }
        }
    }
}

private fun formatTime(millis: Long): String {
    if (millis == 0L) return ""
    val sdf = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))
    return sdf.format(Date(millis))
}
