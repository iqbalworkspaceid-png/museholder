package com.museholder.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.museholder.app.data.Account
import com.museholder.app.data.AccountStore
import com.museholder.app.data.ChatGroup
import com.museholder.app.data.GroupStore
import com.museholder.app.viewmodel.DashboardViewModel
import com.museholder.app.viewmodel.DashboardViewModelFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    store: AccountStore,
    groupStore: GroupStore,
    onAddAccount: () -> Unit,
    onOpenChat: (String) -> Unit,
    onCreateGroup: () -> Unit,
    onOpenGroup: (String) -> Unit
) {
    val vm: DashboardViewModel = viewModel(factory = DashboardViewModelFactory(store, groupStore))
    var accountToDelete by remember { mutableStateOf<Account?>(null) }

    // Muat ulang daftar akun dan grup setiap kali kembali ke dashboard,
    // supaya grup yang baru dibuat atau dihapus langsung terlihat.
    LaunchedEffect(Unit) { vm.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("MuseHolder", fontWeight = FontWeight.Bold) })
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
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Tambah akun Muse pertama kamu. Cookie sesi dimasukkan " +
                        "sendiri di dalam aplikasi dan hanya tersimpan di HP ini.",
                    style = MaterialTheme.typography.bodyMedium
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
                items(vm.accounts, key = { it.id }) { account ->
                    AccountCard(
                        account = account,
                        isActive = account.id == vm.activeAccountId,
                        onOpenChat = { onOpenChat(account.id) },
                        onSetActive = { vm.setActive(account.id) },
                        onDelete = { accountToDelete = account }
                    )
                }

                item {
                    Text(
                        "Grup",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
                if (vm.groups.isEmpty()) {
                    item {
                        Text(
                            "Belum ada grup. Buat grup untuk mengobrol dengan " +
                                "beberapa akun sekaligus.",
                            style = MaterialTheme.typography.bodyMedium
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
private fun AccountCard(
    account: Account,
    isActive: Boolean,
    onOpenChat: () -> Unit,
    onSetActive: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    account.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus akun")
                }
            }
            Text(
                if (isActive) "● Aktif" else "○ Tersimpan",
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(Modifier.height(6.dp))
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
            Text(
                "Tugas: ${account.tasksDone}/${account.taskCount} selesai",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenChat) { Text("Chat") }
                if (!isActive) {
                    OutlinedButton(onClick = onSetActive) { Text("Jadikan Aktif") }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(
    group: ChatGroup,
    accounts: List<Account>,
    onOpen: () -> Unit
) {
    val memberNames = group.memberAccountIds.mapNotNull { id ->
        accounts.firstOrNull { it.id == id }?.displayName
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Group,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    group.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (memberNames.isEmpty()) {
                    "Anggota sudah dihapus"
                } else {
                    "Anggota: ${memberNames.joinToString(", ")}"
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpen) { Text("Buka Grup") }
        }
    }
}

private fun formatTime(millis: Long): String {
    if (millis == 0L) return ""
    val sdf = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))
    return sdf.format(Date(millis))
}
