package com.lgblack.translate.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lgblack.translate.ui.rememberMicPermissionState
import com.lgblack.translate.ui.screens.DevicesScreen
import com.lgblack.translate.ui.screens.DubbingScreen
import com.lgblack.translate.ui.screens.FullscreenSubtitleScreen
import com.lgblack.translate.ui.screens.HistoryScreen
import com.lgblack.translate.ui.screens.HomeScreen
import com.lgblack.translate.ui.screens.LiveTranslateScreen
import com.lgblack.translate.ui.screens.OcrScreen
import com.lgblack.translate.ui.screens.SettingsScreen

@Composable
fun AppScaffold() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val permission = rememberMicPermissionState()
    var fullscreen by rememberSaveable { mutableStateOf(false) }

    if (fullscreen) {
        FullscreenSubtitleScreen(permission) { fullscreen = false }
        return
    }

    fun go(d: Destination) = nav.navigate(d.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Row(Modifier.fillMaxSize().safeDrawingPadding()) {
            NavigationRail(
                modifier = Modifier.fillMaxHeight(),
                containerColor = MaterialTheme.colorScheme.surface,
                header = {
                    Column(Modifier.padding(vertical = 16.dp)) {
                        Text("LG", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary)
                    }
                },
            ) {
                Destination.entries.forEach { d ->
                    NavigationRailItem(
                        selected = current == d.route,
                        onClick = { go(d) },
                        icon = { Icon(d.icon, contentDescription = d.label) },
                        label = { Text(d.label) },
                        colors = NavigationRailItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
            NavHost(
                navController = nav,
                startDestination = Destination.Home.route,
                modifier = Modifier.weight(1f),
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() },
            ) {
                composable(Destination.Home.route) { HomeScreen(permission) { go(Destination.Live) } }
                composable(Destination.Live.route) { LiveTranslateScreen(permission) { fullscreen = true } }
                composable(Destination.Ocr.route) { OcrScreen() }
                composable(Destination.Dubbing.route) { DubbingScreen() }
                composable(Destination.History.route) { HistoryScreen() }
                composable(Destination.Devices.route) { DevicesScreen() }
                composable(Destination.Settings.route) { SettingsScreen() }
            }
        }
    }
}
