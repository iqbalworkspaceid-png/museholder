package com.museholder.app.ui

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.museholder.app.MuseHolderApp
import com.museholder.app.data.ChatRepository
import com.museholder.app.data.ConnectionMode
import com.museholder.app.data.GroupStore
import com.museholder.app.data.LibraryStore
import com.museholder.app.data.MuseApiClient
import com.museholder.app.data.ThemeMode

object Routes {
    const val DASHBOARD = "dashboard"
    const val ADD_ACCOUNT = "add_account"
    const val CHAT = "chat/{accountId}"
    const val WEBVIEW = "webview/{accountId}"
    const val CREATE_GROUP = "create_group"
    const val GROUP_CHAT = "group_chat/{groupId}"
    const val LIBRARY = "library"

    fun chat(accountId: String) = "chat/$accountId"
    fun webview(accountId: String) = "webview/$accountId"
    fun groupChat(groupId: String) = "group_chat/$groupId"
}

@Composable
fun AppNav(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    connectionMode: ConnectionMode = ConnectionMode.OTOMATIS,
    onConnectionModeChange: (ConnectionMode) -> Unit = {},
    disguiseDevice: Boolean = true,
    onDisguiseDeviceChange: (Boolean) -> Unit = {},
    /** File yang dibagikan dari aplikasi lain (Bagikan ke My.Muse). */
    sharedUris: List<Uri> = emptyList(),
    /** Teks yang dibagikan dari aplikasi lain. */
    sharedText: String? = null,
    /** Dipanggil setelah file/teks yang dibagikan selesai diproses. */
    onSharedConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var backPressedOnce by remember { mutableStateOf(false) }

    // Ada file/teks yang dibagikan dari aplikasi lain: buka Library supaya
    // langsung tersimpan di sana. Jangan dobel kalau sudah di Library.
    LaunchedEffect(sharedUris, sharedText) {
        if (sharedUris.isNotEmpty() || sharedText != null) {
            if (navController.currentDestination?.route != Routes.LIBRARY) {
                navController.navigate(Routes.LIBRARY)
            }
        }
    }

    // Tombol kembali HP: mundur mengikuti urutan layar sampai halaman utama.
    // Di halaman utama, sekali tekan tidak langsung keluar — tekan 2x baru keluar.
    BackHandler(enabled = true) {
        val current = navController.currentDestination?.route
        if (current == Routes.DASHBOARD) {
            if (backPressedOnce) {
                (context as? Activity)?.finish()
            } else {
                backPressedOnce = true
                Toast.makeText(context, "Tekan sekali lagi untuk keluar", Toast.LENGTH_SHORT).show()
                scope.launch {
                    delay(2000)
                    backPressedOnce = false
                }
            }
        } else {
            backPressedOnce = false
            navController.popBackStack()
        }
    }

    val app = context.applicationContext as MuseHolderApp
    val store = app.accountStore
    // Satu MuseApiClient dipakai bareng chat biasa, grup, dan library:
    // satu gateway per akun di seluruh aplikasi.
    val apiClient = remember { MuseApiClient() }
    apiClient.autoReconnect = connectionMode == ConnectionMode.OTOMATIS
    val chatRepository = remember { ChatRepository(context.applicationContext, apiClient) }
    val groupStore = remember { GroupStore(context.applicationContext) }
    val libraryStore = remember { LibraryStore(context.applicationContext) }

    NavHost(navController = navController, startDestination = Routes.DASHBOARD) {
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                store = store,
                groupStore = groupStore,
                chatRepository = chatRepository,
                onAddAccount = { navController.navigate(Routes.ADD_ACCOUNT) },
                onOpenChat = { accountId -> navController.navigate(Routes.chat(accountId)) },
                onCreateGroup = { navController.navigate(Routes.CREATE_GROUP) },
                onOpenGroup = { groupId -> navController.navigate(Routes.groupChat(groupId)) },
                onOpenLibrary = { navController.navigate(Routes.LIBRARY) }
            )
        }
        composable(Routes.ADD_ACCOUNT) {
            AddAccountScreen(
                store = store,
                onSaved = { navController.popBackStack() },
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.CHAT,
            arguments = listOf(navArgument("accountId") { type = NavType.StringType })
        ) { backStackEntry ->
            val accountId = backStackEntry.arguments?.getString("accountId").orEmpty()
            ChatScreen(
                store = store,
                chatRepository = chatRepository,
                accountId = accountId,
                onBack = { navController.popBackStack() },
                onOpenWeb = { navController.navigate(Routes.webview(accountId)) },
                onFixCookie = { navController.navigate(Routes.ADD_ACCOUNT) }
            )
        }
        composable(
            route = Routes.WEBVIEW,
            arguments = listOf(navArgument("accountId") { type = NavType.StringType })
        ) { backStackEntry ->
            val accountId = backStackEntry.arguments?.getString("accountId").orEmpty()
            WebViewScreen(
                store = store,
                accountId = accountId,
                onBack = { navController.popBackStack() },
                disguiseDevice = disguiseDevice
            )
        }
        composable(Routes.CREATE_GROUP) {
            CreateGroupScreen(
                accountStore = store,
                groupStore = groupStore,
                onSaved = { navController.popBackStack() },
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.GROUP_CHAT,
            arguments = listOf(navArgument("groupId") { type = NavType.StringType })
        ) { backStackEntry ->
            val groupId = backStackEntry.arguments?.getString("groupId").orEmpty()
            GroupChatScreen(
                groupStore = groupStore,
                accountStore = store,
                api = apiClient,
                groupId = groupId,
                onBack = { navController.popBackStack() },
                onGroupDeleted = { navController.popBackStack() }
            )
        }
        composable(Routes.LIBRARY) {
            LibraryScreen(
                store = store,
                chatRepository = chatRepository,
                groupStore = groupStore,
                libraryStore = libraryStore,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                connectionMode = connectionMode,
                onConnectionModeChange = onConnectionModeChange,
                disguiseDevice = disguiseDevice,
                onDisguiseDeviceChange = onDisguiseDeviceChange,
                onBack = { navController.popBackStack() },
                sharedUris = sharedUris,
                sharedText = sharedText,
                onSharedConsumed = onSharedConsumed
            )
        }
    }
}
