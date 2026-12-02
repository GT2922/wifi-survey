package com.pepperwood.sitesurvey.ui.nav

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pepperwood.sitesurvey.AppContainer
import com.pepperwood.sitesurvey.ui.ap.ApScreen
import com.pepperwood.sitesurvey.ui.map.MapScreen
import com.pepperwood.sitesurvey.ui.permissions.PermissionsScreen
import com.pepperwood.sitesurvey.ui.rtt.RttScreen
import com.pepperwood.sitesurvey.ui.runs.RunDetailScreen
import com.pepperwood.sitesurvey.ui.runs.RunsScreen
import com.pepperwood.sitesurvey.ui.settings.SettingsScreen
import com.pepperwood.sitesurvey.ui.survey.SurveyScreen
import kotlinx.coroutines.launch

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

private val tabs = listOf(
    Tab(Routes.SURVEY, "Live", Icons.Filled.Wifi),
    Tab(Routes.MAP, "Map", Icons.Filled.Map),
    Tab(Routes.RTT, "RTT", Icons.Filled.Straighten),
    Tab(Routes.RUNS, "Runs", Icons.Filled.Folder),
    Tab(Routes.SETTINGS, "Settings", Icons.Filled.Settings),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurveyApp(container: AppContainer) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val onTab = tabs.any { it.route == route }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                NavigationRail {
                    tabs.forEach { tab ->
                        NavigationRailItem(
                            selected = route == tab.route,
                            onClick = { nav.openTab(tab.route) },
                            icon = { Icon(tab.icon, tab.label) },
                            label = { Text(tab.label) },
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(snackbar) },
                topBar = {
                    if (!onTab) {
                        TopAppBar(
                            title = { Text(titleFor(route)) },
                            navigationIcon = {
                                IconButton(onClick = { nav.popBackStack() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                                }
                            },
                        )
                    }
                },
                bottomBar = {
                    if (!wide) {
                        NavigationBar {
                            tabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = route == tab.route,
                                    onClick = { nav.openTab(tab.route) },
                                    icon = { Icon(tab.icon, tab.label) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }
                },
            ) { padding ->
                NavHost(
                    nav,
                    startDestination = Routes.SURVEY,
                    modifier = Modifier.padding(),
                    enterTransition = { fadeIn(tween(220)) },
                    exitTransition = { fadeOut(tween(160)) },
                ) {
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
                        RunDetailScreen(
                            runId = entry.arguments?.getLong("runId") ?: return@composable,
                            contentPadding = padding,
                            onMessage = { message -> scope.launch { snackbar.showSnackbar(message) } },
                            onDeleted = { nav.popBackStack() },
                        )
                    }
                    composable(Routes.APS) { ApScreen(padding) }
                    composable(Routes.PERMISSIONS) { PermissionsScreen(padding) }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(padding, onOpenAccessPoints = { nav.navigate(Routes.APS) }, onOpenPermissions = { nav.navigate(Routes.PERMISSIONS) })
                    }
                }
            }
        }
    }
}

private fun androidx.navigation.NavHostController.openTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun titleFor(route: String?): String = when {
    route == Routes.APS -> "Access points"
    route == Routes.PERMISSIONS -> "Permissions"
    route?.startsWith("runs/") == true -> "Run"
    else -> "Pepperwood"
}
