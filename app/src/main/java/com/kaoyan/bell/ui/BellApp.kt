package com.kaoyan.bell.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kaoyan.bell.feature.groups.GroupEditScreen
import com.kaoyan.bell.feature.groups.GroupListScreen
import com.kaoyan.bell.feature.home.HomeScreen
import com.kaoyan.bell.feature.settings.AboutScreen
import com.kaoyan.bell.feature.settings.SettingsScreen

private object Routes {
    const val HOME = "home"
    const val GROUPS = "groups"
    const val GROUP = "group"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
}

private val TOP_LEVEL_ROUTES = setOf(Routes.HOME, Routes.GROUPS, Routes.SETTINGS)

@Composable
fun BellApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in TOP_LEVEL_ROUTES

    Scaffold(
        bottomBar = {
            if (showBottomBar) BellBottomBar(navController, currentRoute ?: Routes.HOME)
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.fillMaxSize().padding(padding),
            // Snappy transitions — the default crossfade feels sluggish.
            enterTransition = { fadeIn(tween(120)) },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(120)) },
            popExitTransition = { fadeOut(tween(120)) },
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onEntryClick = { entry ->
                        if (entry.groupId > 0) navController.navigate("${Routes.GROUP}/${entry.groupId}")
                    },
                    onOpenSettings = {
                        navController.navigate(Routes.SETTINGS) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(Routes.GROUPS) {
                GroupListScreen(
                    onGroupClick = { id -> navController.navigate("${Routes.GROUP}/$id") },
                    onAddGroup = { navController.navigate("${Routes.GROUP}/new") },
                )
            }
            composable(
                route = "${Routes.GROUP}/{groupId}",
                arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
            ) { entry ->
                val groupId = entry.arguments?.getString("groupId") ?: "new"
                GroupEditScreen(
                    groupId = groupId,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onAboutClick = { navController.navigate(Routes.ABOUT) },
                )
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

private data class BottomBarItem(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

/** Hoisted out of the composable so it is not reallocated on every recomposition. */
private val BOTTOM_BAR_ITEMS = listOf(
    BottomBarItem(Routes.HOME, "首页", Icons.Filled.Home),
    BottomBarItem(Routes.GROUPS, "铃声组", Icons.AutoMirrored.Filled.List),
    BottomBarItem(Routes.SETTINGS, "设置", Icons.Filled.Settings),
)

@Composable
private fun BellBottomBar(navController: NavHostController, currentRoute: String) {
    NavigationBar {
        BOTTOM_BAR_ITEMS.forEach { item ->
            NavigationBarItem(
                selected = currentRoute == item.route,
                onClick = {
                    navController.navigate(item.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(imageVector = item.icon, contentDescription = item.label) },
                label = { Text(item.label) },
            )
        }
    }
}
