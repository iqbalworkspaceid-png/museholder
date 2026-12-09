package com.museholder.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.museholder.app.MuseHolderApp
import com.museholder.app.data.ChatRepository
import com.museholder.app.data.GroupStore
import com.museholder.app.data.MuseApiClient

object Routes {
    const val DASHBOARD = "dashboard"
    const val ADD_ACCOUNT = "add_account"
    const val CHAT = "chat/{accountId}"
    const val WEBVIEW = "webview/{accountId}"
    const val CREATE_GROUP = "create_group"
    const val GROUP_CHAT = "group_chat/{groupId}"

    fun chat(accountId: String) = "chat/$accountId"
    fun webview(accountId: String) = "webview/$accountId"
    fun groupChat(groupId: String) = "group_chat/$groupId"
}

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val context = LocalContext.current
    val app = context.applicationContext as MuseHolderApp
    val store = app.accountStore
    val chatRepository = remember { ChatRepository(context.applicationContext) }
    val groupStore = remember { GroupStore(context.applicationContext) }
    val apiClient = remember { MuseApiClient() }

    NavHost(navController = navController, startDestination = Routes.DASHBOARD) {
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                store = store,
                groupStore = groupStore,
                onAddAccount = { navController.navigate(Routes.ADD_ACCOUNT) },
                onOpenChat = { accountId -> navController.navigate(Routes.chat(accountId)) },
                onCreateGroup = { navController.navigate(Routes.CREATE_GROUP) },
                onOpenGroup = { groupId -> navController.navigate(Routes.groupChat(groupId)) }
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
                onOpenWeb = { navController.navigate(Routes.webview(accountId)) }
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
                onBack = { navController.popBackStack() }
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
    }
}
