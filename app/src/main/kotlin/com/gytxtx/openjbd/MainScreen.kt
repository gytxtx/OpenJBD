package com.gytxtx.openjbd

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gytxtx.openjbd.data.BmsUiState
import kotlinx.coroutines.flow.StateFlow

internal enum class MainTab(
    val route: String,
    val label: Int,
    val selectedIcon: Int,
    val unselectedIcon: Int
) {
    Overview("overview", R.string.nav_overview,
        R.drawable.ic_dashboard_24, R.drawable.ic_dashboard_outline_24),
    Parameters("parameters", R.string.nav_parameters,
        R.drawable.ic_view_list_24, R.drawable.ic_view_list_outline_24),
    Settings("settings", R.string.nav_settings,
        R.drawable.ic_settings_24, R.drawable.ic_settings_outline_24)
}

@Composable
internal fun MainScreen(
    uiState: StateFlow<BmsUiState>,
    initialTab: MainTab,
    onSelectDevice: () -> Unit,
    onDashboard: () -> Unit,
    onDisconnect: () -> Unit,
    onCancelReconnect: () -> Unit,
    onSettingChanged: (SettingMenu, String) -> Unit,
    onAutoConnectChanged: (Boolean) -> Unit,
    onAbout: () -> Unit
) {
    val navController = rememberNavController()
    val startRoute = rememberSaveable { initialTab.route }
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route ?: startRoute
    val tab = MainTab.entries.first { it.route == currentRoute }
    val snapshot = uiState.collectAsStateWithLifecycle()
    val connected by remember(snapshot) { derivedStateOf { snapshot.value.connected } }

    val configuration = LocalConfiguration.current
    val useRail = configuration.screenWidthDp >= 600 && configuration.screenHeightDp >= 280
    val onTabSelected: (MainTab) -> Unit = { target ->
        val current = navController.currentDestination?.route
        if (current != null && current != target.route) {
            navController.navigate(target.route) {
                // Tabs replace each other so system Back still leaves the main activity.
                popUpTo(current) {
                    inclusive = true
                    saveState = true
                }
                restoreState = true
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            MainTopBar(tab, connected, onSelectDevice, onDashboard, onDisconnect)
        },
        bottomBar = {
            if (!useRail) MainBottomBar(tab, onTabSelected)
        }
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if (useRail) MainNavigationRail(tab, onTabSelected)
            NavHost(
                navController = navController,
                startDestination = startRoute,
                modifier = Modifier.weight(1f).fillMaxSize(),
                enterTransition = { fadeIn(OpenJbdMotion.fadeIn) },
                exitTransition = { fadeOut(OpenJbdMotion.fadeOut) }
            ) {
                composable(MainTab.Overview.route) {
                    OverviewScreen(snapshot.value, onSelectDevice, onCancelReconnect)
                }
                composable(MainTab.Parameters.route) {
                    ParametersScreen(snapshot.value)
                }
                composable(MainTab.Settings.route) {
                    val context = LocalContext.current
                    var settings by remember(context) { mutableStateOf(SettingsValues.read(context)) }
                    SettingsScreen(
                        settings,
                        onSelect = { menu, value ->
                            onSettingChanged(menu, value)
                            settings = SettingsValues.read(context)
                        },
                        onAutoConnect = { enabled ->
                            onAutoConnectChanged(enabled)
                            settings = SettingsValues.read(context)
                        },
                        onAbout = onAbout
                    )
                }
            }
        }
    }
}

@Composable
private fun MainTopBar(
    tab: MainTab,
    connected: Boolean,
    onSelectDevice: () -> Unit,
    onDashboard: () -> Unit,
    onDisconnect: () -> Unit
) {
    PageAppBar(
        title = tab.label,
        actions = {
            AppBarAction(
                if (connected) R.drawable.ic_settings_bluetooth_24 else R.drawable.ic_bluetooth_24,
                if (connected) R.string.action_switch_device else R.string.action_select_device,
                onSelectDevice
            )
            if (tab == MainTab.Overview && connected) {
                AppBarAction(R.drawable.ic_fullscreen_24, R.string.action_dashboard, onDashboard)
                AppBarAction(R.drawable.ic_link_off_24, R.string.action_disconnect, onDisconnect)
            }
        }
    )
}

@Composable
private fun MainBottomBar(tab: MainTab, onTabSelected: (MainTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(containerColor = colors.surfaceContainer) {
        MainTab.entries.forEach { item ->
            NavigationBarItem(
                selected = item == tab,
                onClick = { onTabSelected(item) },
                icon = { TabIcon(item, selected = item == tab) },
                label = { TabLabel(item) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onPrimaryContainer,
                    selectedTextColor = colors.primary,
                    indicatorColor = colors.primaryContainer
                )
            )
        }
    }
}

@Composable
private fun MainNavigationRail(tab: MainTab, onTabSelected: (MainTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    NavigationRail(containerColor = colors.surfaceContainer) {
        MainTab.entries.forEach { item ->
            NavigationRailItem(
                selected = item == tab,
                onClick = { onTabSelected(item) },
                icon = { TabIcon(item, selected = item == tab) },
                label = { TabLabel(item, Modifier.padding(horizontal = 8.dp)) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = colors.onPrimaryContainer,
                    selectedTextColor = colors.primary,
                    indicatorColor = colors.primaryContainer
                )
            )
        }
    }
}

@Composable
private fun TabIcon(tab: MainTab, selected: Boolean) {
    Icon(
        painterResource(if (selected) tab.selectedIcon else tab.unselectedIcon),
        contentDescription = null
    )
}

@Composable
private fun TabLabel(tab: MainTab, modifier: Modifier = Modifier) {
    Text(stringResource(tab.label), modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
