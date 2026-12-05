package com.gytxtx.openjbd

import android.app.Activity
import android.content.SharedPreferences
import android.content.res.Configuration
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun changesPreferencesAndOpensAbout() {
        val activity = compose.activity
        withSavedPreferences(
            AppSettings.PREF_TEMP_UNIT, AppSettings.PREF_REFRESH_INTERVAL_MS,
            AppSettings.PREF_AUTO_CONNECT, AppSettings.PREF_LAST_DEVICE_ADDRESS
        ) { prefs ->
            prefs.edit()
                .putString(AppSettings.PREF_TEMP_UNIT, AppSettings.VALUE_C)
                .putString(AppSettings.PREF_REFRESH_INTERVAL_MS, AppSettings.VALUE_REFRESH_2S)
                .putString(AppSettings.PREF_AUTO_CONNECT, "false")
                .remove(AppSettings.PREF_LAST_DEVICE_ADDRESS)
                .apply()
            openSettings()

            val celsius = menuOption(R.string.setting_temp_celsius)
            val fahrenheit = menuOption(R.string.setting_temp_fahrenheit)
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
    fun themeAndLanguageApplyAfterActivityRecreation() {
        val original = compose.activity
        try {
            withSavedPreferences(AppSettings.PREF_THEME, AppSettings.PREF_LANGUAGE) { prefs ->
                prefs.edit().putString(AppSettings.PREF_THEME, AppSettings.VALUE_SYSTEM)
                    .putString(AppSettings.PREF_LANGUAGE, AppSettings.VALUE_SYSTEM).apply()
                openSettings()

                selectOption(R.string.setting_language, R.string.setting_language_en)
                val english = awaitRecreatedMain(original) { it.getString(R.string.settings_group_interface) == "Interface" }
                compose.onNodeWithText("Interface").assertIsDisplayed()
                assertEquals(AppSettings.VALUE_EN, prefs.getString(AppSettings.PREF_LANGUAGE, null))

                selectOption(R.string.setting_language, R.string.setting_language_zh)
                val chinese = awaitRecreatedMain(english) { it.getString(R.string.settings_group_interface) == "界面" }
                compose.onNodeWithText("界面").assertIsDisplayed()
                assertEquals(AppSettings.VALUE_ZH, prefs.getString(AppSettings.PREF_LANGUAGE, null))

                selectOption(R.string.setting_dark_theme, R.string.setting_dark_theme_always_off)
                val light = awaitRecreatedMain(chinese) {
                    it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_NO
                }
                selectOption(R.string.setting_dark_theme, R.string.setting_dark_theme_always_on)
                awaitRecreatedMain(light) {
                    it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                }
                compose.onNodeWithText("界面").assertIsDisplayed()
                assertEquals(AppSettings.VALUE_DARK, prefs.getString(AppSettings.PREF_THEME, null))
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

    private fun openSettings() {
        val activity = compose.activity
        compose.onMainTab(activity.getString(R.string.nav_settings)).performClick().assertIsSelected()
        compose.onNodeWithText(activity.getString(R.string.settings_group_interface)).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.settings_group_device)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.settings_group_other)).performScrollTo().assertIsDisplayed()
    }

    private fun settingRow(title: Int) = compose.onNodeWithText(compose.activity.getString(title))

    private fun menuOption(label: Int) = compose.onNode(
        hasText(compose.activity.getString(label)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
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
