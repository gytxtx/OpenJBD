package com.gytxtx.openjbd

import android.app.Activity
import android.content.SharedPreferences
import android.content.res.Configuration
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.then
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsActivityTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules = withoutBmsAutoConnect(compose)

    @After
    fun restoreConnectionSettings() {
        val activity = compose.activity
        compose.runOnUiThread {
            activity.connectionManager.disconnect()
            activity.connectionManager.setRefreshInterval(AppSettings.refreshIntervalMs(activity))
        }
    }

    @Test
    fun changesPreferencesAndOpensAbout() {
        val activity = compose.activity
        withSavedPreferences(
            AppSettings.PREF_TEMP_UNIT, AppSettings.PREF_CELL_VIEW, AppSettings.PREF_REFRESH_INTERVAL_MS,
            AppSettings.PREF_AUTO_CONNECT, AppSettings.PREF_LAST_DEVICE_ADDRESS
        ) { prefs ->
            prefs.edit()
                .putString(AppSettings.PREF_TEMP_UNIT, AppSettings.VALUE_C)
                .putString(AppSettings.PREF_CELL_VIEW, AppSettings.VALUE_CELL_LIST)
                .putString(AppSettings.PREF_REFRESH_INTERVAL_MS, AppSettings.VALUE_REFRESH_2S)
                .putString(AppSettings.PREF_AUTO_CONNECT, "false")
                .remove(AppSettings.PREF_LAST_DEVICE_ADDRESS)
                .apply()
            compose.runOnIdle { activity.connectionManager.setRefreshInterval(2_000L) }
            openSettings()

            menuOption(R.string.setting_cell_view_list).assertIsSelected()
            menuOption(R.string.setting_cell_view_grid).assertIsNotSelected().performClick().assertIsSelected()
            assertEquals(AppSettings.VALUE_CELL_GRID, prefs.getString(AppSettings.PREF_CELL_VIEW, null))

            val celsius = temperatureOption(R.string.setting_temp_celsius)
            val fahrenheit = temperatureOption(R.string.setting_temp_fahrenheit)
            celsius.performScrollTo().assertIsSelected().assertHeightIsAtLeast(48.dp)
            fahrenheit.assertIsNotSelected().performClick().assertIsSelected()
            celsius.assertIsNotSelected()
            assertEquals(AppSettings.VALUE_F, prefs.getString(AppSettings.PREF_TEMP_UNIT, null))

            settingRow(R.string.setting_refresh_interval).performScrollTo().performClick()
            menuOption(R.string.setting_refresh_2s).assertIsSelected()
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            menuOption(R.string.setting_refresh_2s).assertDoesNotExist()
            compose.onMainTab(activity.getString(R.string.nav_settings)).assertIsSelected()
            settingRow(R.string.setting_refresh_interval).performScrollTo().performClick()
            menuOption(R.string.setting_refresh_5s).performClick()
            assertEquals(5000L, prefs.getLong(AppSettings.PREF_REFRESH_INTERVAL_MS, 0L))
            compose.runOnIdle {
                assertEquals(false, activity.repository.getSnapshot().connected)
                assertEquals(5_000L, activity.connectionManager.refreshIntervalMs)
            }
            compose.onNodeWithText(activity.getString(R.string.setting_refresh_5s)).assertIsDisplayed()

            val autoConnect = settingRow(R.string.setting_auto_connect).performScrollTo()
            autoConnect.assertIsOff().assertHeightIsAtLeast(48.dp).performClick()
            autoConnect.assertIsOn()
            assertEquals(true, prefs.getBoolean(AppSettings.PREF_AUTO_CONNECT, false))
            autoConnect.performClick()
            autoConnect.assertIsOff()
            assertEquals(false, prefs.getBoolean(AppSettings.PREF_AUTO_CONNECT, true))

            settingRow(R.string.setting_about).performScrollTo().performClick()
            compose.waitUntil(5_000) { resumedActivity<AboutActivity>() != null }
            val about = checkNotNull(resumedActivity<AboutActivity>())
            InstrumentationRegistry.getInstrumentation().runOnMainSync { about.finish() }
            settingRow(R.string.setting_about).assertIsDisplayed()
        }
    }

    @Test
    fun themeAndLanguageApplyWithoutRestartingTheConnection() {
        val original = compose.activity
        val repository = original.repository
        val info = sampleBmsBasicInfo()
        try {
            withSavedPreferences(
                AppSettings.PREF_THEME, AppSettings.PREF_LANGUAGE,
                AppSettings.PREF_AUTO_CONNECT, AppSettings.PREF_LAST_DEVICE_ADDRESS
            ) { prefs ->
                prefs.edit().putString(AppSettings.PREF_THEME, AppSettings.VALUE_SYSTEM)
                    .putString(AppSettings.PREF_LANGUAGE, AppSettings.VALUE_SYSTEM)
                    .putBoolean(AppSettings.PREF_AUTO_CONNECT, true)
                    .remove(AppSettings.PREF_LAST_DEVICE_ADDRESS)
                    .apply()
                openSettings()

                compose.runOnIdle {
                    repository.update(BmsUiState.withConnectionState(
                        ConnectionState.READING, true, "JBD", null, null, info, null
                    ))
                }
                selectOption(R.string.setting_language, R.string.setting_language_en)
                val english = awaitRecreatedMain(original) { it.getString(R.string.settings_group_monitoring) == "Monitoring" }
                settingRow(R.string.setting_language).assertIsDisplayed()
                assertEquals(AppSettings.VALUE_EN, prefs.getString(AppSettings.PREF_LANGUAGE, null))
                assertEquals(ConnectionState.READING, repository.getSnapshot().connectionState)
                assertEquals(info, repository.getSnapshot().basicInfo)

                compose.runOnIdle {
                    repository.update(BmsUiState.withConnectionState(
                        ConnectionState.CONNECTING, false, "JBD", null, null, null, null
                    ))
                }
                selectOption(R.string.setting_language, R.string.setting_language_zh)
                val chinese = awaitRecreatedMain(english) { it.getString(R.string.settings_group_monitoring) == "监控" }
                settingRow(R.string.setting_language).assertIsDisplayed()
                assertEquals(AppSettings.VALUE_ZH, prefs.getString(AppSettings.PREF_LANGUAGE, null))
                assertEquals(ConnectionState.CONNECTING, repository.getSnapshot().connectionState)

                val waiting = original.getString(R.string.status_reconnecting, "JBD", 5)
                compose.runOnIdle {
                    repository.update(BmsUiState.withConnectionState(
                        ConnectionState.WAITING_RECONNECT, false, "JBD", null, waiting, null, null
                    ))
                }
                selectOption(R.string.setting_theme, R.string.setting_theme_light)
                val light = awaitRecreatedMain(chinese) {
                    it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_NO
                }
                selectOption(R.string.setting_theme, R.string.setting_theme_dark)
                awaitRecreatedMain(light) {
                    it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                }
                settingRow(R.string.setting_theme).assertIsDisplayed()
                assertEquals(AppSettings.VALUE_DARK, prefs.getString(AppSettings.PREF_THEME, null))
                assertEquals(ConnectionState.WAITING_RECONNECT, repository.getSnapshot().connectionState)
                assertEquals(waiting, repository.getSnapshot().status)
            }
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                val main = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<MainActivity>().firstOrNull()
                if (main != null) {
                    AppSettings.applyThemePreference(main)
                    main.recreate()
                }
            }
        }
    }

    @Test
    fun compactSettingsShowMonitoringOptionsAndSupportLargeText() {
        val activity = compose.activity
        val useLargeChinese = mutableStateOf(false)
        compose.runOnUiThread {
            activity.setContent {
                val large = useLargeChinese.value
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 640.dp)) then
                        DeviceConfigurationOverride.FontScale(if (large) 2f else 1f) then
                        DeviceConfigurationOverride.DarkMode(large) then
                        DeviceConfigurationOverride.Locales(LocaleList(if (large) "zh-CN" else "en"))
                ) {
                    OpenJbdTheme {
                        MainScreen(
                            activity.repository.uiState, MainTab.Settings,
                            onSelectDevice = {}, onDashboard = {}, onDisconnect = {}, onCancelReconnect = {},
                            onSettingChanged = { _, _ -> }, onAutoConnectChanged = {}, onAbout = {}
                        )
                    }
                }
            }
        }

        val monitoringOptions = listOf(
            hasText("Cell voltage layout"), hasText("List"), hasText("Grid"), hasText("Temperature unit"),
            hasContentDescription("Celsius"), hasContentDescription("Fahrenheit"), hasText("Refresh interval")
        )
        monitoringOptions.forEach { option ->
            val node = compose.onNode(option).assertIsDisplayed()
            assertEquals(node.getUnclippedBoundsInRoot(), node.getBoundsInRoot())
        }

        compose.runOnIdle { useLargeChinese.value = true }
        val largeOptions = listOf(hasText("列表"), hasText("网格"), hasContentDescription("华氏度"), hasText("刷新间隔"))
        largeOptions.forEach { option ->
            val node = compose.onNode(option).performScrollTo().assertIsDisplayed()
            assertEquals(node.getUnclippedBoundsInRoot(), node.getBoundsInRoot())
        }
    }

    @Test
    fun expandedSettingsShowEveryGroupWithoutScrolling() {
        val activity = compose.activity
        compose.runOnUiThread {
            activity.repository.update(BmsUiState.disconnected(null, null, null))
            activity.setContent {
                DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 800.dp))) {
                    OpenJbdTheme {
                        MainScreen(
                            activity.repository.uiState, MainTab.Settings,
                            onSelectDevice = {}, onDashboard = {}, onDisconnect = {}, onCancelReconnect = {},
                            onSettingChanged = { _, _ -> }, onAutoConnectChanged = {}, onAbout = {}
                        )
                    }
                }
            }
        }
        val monitoring = compose.onNodeWithText(activity.getString(R.string.settings_group_monitoring))
            .assertIsDisplayed().getBoundsInRoot()
        val appearance = compose.onNodeWithText(activity.getString(R.string.settings_group_appearance))
            .assertIsDisplayed().getBoundsInRoot()
        compose.onNodeWithText(activity.getString(R.string.setting_about)).assertIsDisplayed()
        assertTrue("Appearance sits beside monitoring", appearance.left > monitoring.right)
    }

    @Test
    fun mediumSettingsStackGroupsInOneColumn() {
        val activity = compose.activity
        compose.runOnUiThread {
            activity.repository.update(BmsUiState.disconnected(null, null, null))
            activity.setContent {
                DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(700.dp, 900.dp))) {
                    OpenJbdTheme {
                        MainScreen(
                            activity.repository.uiState, MainTab.Settings,
                            onSelectDevice = {}, onDashboard = {}, onDisconnect = {}, onCancelReconnect = {},
                            onSettingChanged = { _, _ -> }, onAutoConnectChanged = {}, onAbout = {}
                        )
                    }
                }
            }
        }
        val monitoring = compose.onNodeWithText(activity.getString(R.string.settings_group_monitoring))
            .assertIsDisplayed().getBoundsInRoot()
        val appearanceTitle = hasText(activity.getString(R.string.settings_group_appearance))
        compose.onNode(hasScrollAction()).performScrollToNode(appearanceTitle)
        val bounds = compose.onNode(appearanceTitle).assertIsDisplayed().getBoundsInRoot()
        assertFalse("Appearance stays below monitoring", bounds.left > monitoring.right)
        assertTrue("Appearance is under the first group", bounds.top > monitoring.bottom)
    }

    private fun openSettings() {
        val activity = compose.activity
        compose.onMainTab(activity.getString(R.string.nav_settings)).performClick().assertIsSelected()
        compose.onNodeWithText(activity.getString(R.string.settings_group_monitoring)).assertIsDisplayed()
    }

    private fun settingRow(title: Int) = compose.onNodeWithText(compose.activity.getString(title))

    private fun menuOption(label: Int) = compose.onNode(
        hasText(compose.activity.getString(label)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
    )

    private fun temperatureOption(label: Int) = compose.onNode(
        hasContentDescription(compose.activity.getString(label)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
    )

    private fun selectOption(title: Int, option: Int) {
        settingRow(title).performScrollTo().performClick()
        menuOption(option).performClick()
    }

    private fun awaitRecreatedMain(previous: MainActivity, matches: (MainActivity) -> Boolean): MainActivity {
        var result: MainActivity? = null
        compose.waitUntil(8_000) {
            result = resumedActivity<MainActivity>()?.takeIf { it !== previous && matches(it) }
            result != null
        }
        return checkNotNull(result)
    }

    private inline fun <reified T : Activity> resumedActivity(): T? {
        var result: T? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            result = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<T>().firstOrNull()
        }
        return result
    }

    private fun withSavedPreferences(vararg keys: String, test: (SharedPreferences) -> Unit) {
        val prefs = AppSettings.prefs(compose.activity)
        val saved = prefs.all
        try {
            test(prefs)
        } finally {
            prefs.edit().apply {
                for (key in keys) {
                    when (val value = saved[key]) {
                        is String -> putString(key, value)
                        is Boolean -> putBoolean(key, value)
                        is Long -> putLong(key, value)
                        is Int -> putInt(key, value)
                        null -> remove(key)
                        else -> error("Unexpected preference type for $key")
                    }
                }
            }.apply()
        }
    }
}
