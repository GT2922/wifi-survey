package com.pepperwood.sitesurvey.ui.nav

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pepperwood.sitesurvey.AppContainer
import kotlinx.coroutines.launch
import com.pepperwood.sitesurvey.ui.ap.ApScreen
import com.pepperwood.sitesurvey.ui.map.MapScreen
import com.pepperwood.sitesurvey.ui.permissions.PermissionsScreen
import com.pepperwood.sitesurvey.ui.rtt.RttScreen
import com.pepperwood.sitesurvey.ui.runs.RunDetailScreen
import com.pepperwood.sitesurvey.ui.runs.RunsScreen
import com.pepperwood.sitesurvey.ui.settings.SettingsScreen
import com.pepperwood.sitesurvey.ui.survey.SurveyScreen
import com.pepperwood.sitesurvey.ui.theme.ThemeMode

private object Routes {
    const val SURVEY = "survey"
    const val MAP = "map"
    const val RTT = "rtt"
    const val RUNS = "runs"
    const val RUN = "runs/{runId}"
    const val APS = "aps"
    const val PERMISSIONS = "permissions"
    const val SETTINGS = "settings"
    fun run(id: Long) = "runs/$id"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

@Composable
fun SurveyApp(container: AppContainer) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val tabs = listOf(
        Tab(Routes.SURVEY, "Survey", Icons.Filled.Home),
        Tab(Routes.MAP, "Map", Icons.Filled.Place),
        Tab(Routes.RTT, "RTT", Icons.Filled.Settings),
        Tab(Routes.RUNS, "Runs", Icons.Filled.Info),
        Tab(Routes.APS, "APs", Icons.Filled.Edit),
    )
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    var menu by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Pepperwood Survey") },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.Settings, "Settings") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            onClick = {
                                menu = false
                                nav.navigate(Routes.SETTINGS)
                            },
                        )
                        ThemeMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                onClick = {
                                    container.themeStore.set(mode)
                                    menu = false
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.SURVEY, modifier = Modifier.padding()) {
            composable(Routes.MAP) { MapScreen(padding) }
            composable(Routes.SURVEY) {
                SurveyScreen(
                    contentPadding = padding,
                    onOpenPermissions = { nav.navigate(Routes.PERMISSIONS) },
                    onOpenRun = { id -> nav.navigate(Routes.run(id)) },
                )
            }
            composable(Routes.RTT) { RttScreen(padding) }
            composable(Routes.RUNS) { RunsScreen(padding) { id -> nav.navigate(Routes.run(id)) } }
            composable(
                Routes.RUN,
                arguments = listOf(navArgument("runId") { type = NavType.LongType }),
            ) { entry ->
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                RunDetailScreen(
                    runId = entry.arguments?.getLong("runId") ?: return@composable,
                    contentPadding = padding,
                    onMessage = { message -> scope.launch { snackbar.showSnackbar(message) } },
                    onDeleted = { nav.popBackStack() },
                )
            }
            composable(Routes.APS) { ApScreen(padding) }
            composable(Routes.PERMISSIONS) { PermissionsScreen(padding) }
            composable(Routes.SETTINGS) { SettingsScreen(padding) }
        }
    }
}
