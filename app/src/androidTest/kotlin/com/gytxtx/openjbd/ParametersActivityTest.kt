package com.gytxtx.openjbd

import android.content.res.Configuration
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdDeviceInfo
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ParametersActivityTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules = withoutBmsAutoConnect(compose)

    @Test
    fun parametersFollowBasicAndExtendedReadings() {
        val activity = compose.activity
        val repository = activity.repository
        val empty = BmsUiState.disconnected(null, null, null)
        val unread = activity.getString(R.string.param_unread)
        val live = BmsUiState.withConnectionState(
            ConnectionState.READING, true, "Test BMS", "12:34:56:78:9A:BC", null, sampleBmsBasicInfo(), null
        )
        val reading = activity.getString(R.string.status_ready_reading)
        val connecting = activity.getString(R.string.status_connecting, "Test BMS")
        val error = activity.getString(R.string.status_parse_error, "Invalid frame")
        val reconnecting = activity.getString(R.string.status_reconnecting, error, 5)
        val lastReadings = activity.getString(R.string.showing_last_readings)
        val waiting = live.copy(basicInfo = null).withConnectionState(ConnectionState.READY, true, reading)

        try {
            compose.runOnIdle {
                activity.connectionManager.disconnect()
                repository.update(empty)
            }
            compose.onMainTab(activity.getString(R.string.nav_parameters)).performClick()
            compose.onNodeWithText(activity.getString(R.string.parameters_placeholder_title)).assertIsDisplayed()

            compose.runOnIdle {
                repository.update(waiting.withConnectionState(ConnectionState.CONNECTING, false, connecting))
            }
            compose.onNodeWithText(connecting).assertIsDisplayed()
            assertParameter(R.string.param_bluetooth_name, "Test BMS")
            assertParameter(R.string.param_device_address, "12:34:56:78:9A:BC")
            compose.onNodeWithText(activity.getString(R.string.param_soc)).assertDoesNotExist()

            compose.runOnIdle { repository.update(waiting) }
            compose.onNodeWithText(reading).assertIsDisplayed()
            compose.runOnIdle { repository.update(waiting.withConnectionState(ConnectionState.PARSE_ERROR, true, error)) }
            compose.onNodeWithText(error).assertIsDisplayed()
            compose.onNodeWithText(lastReadings, substring = true).assertDoesNotExist()

            compose.runOnIdle { repository.update(live) }
            assertParameter(R.string.param_serial_number, unread)
            assertParameter(R.string.param_rated_charge_current, unread)
            assertParameter(R.string.param_soc, activity.getString(R.string.format_value_percent, 88))
            assertParameter(R.string.param_pack_voltage, activity.getString(R.string.format_value_voltage_2, 52.34))
            assertParameter(R.string.param_extension_marker, unread)
            assertParameter(R.string.param_protection_state, activity.getString(R.string.protection_none))

            compose.runOnIdle {
                val device = JbdDeviceInfo.EMPTY.withSerialNumber("JBD-123")
                    .withRatings(0f, 60f, 1887f)
                    .withBmsAddress("12 34 56 78 9A BC")
                repository.update(live.withDeviceInfo(device, null))
            }
            assertParameter(R.string.param_serial_number, "JBD-123")
            assertParameter(R.string.param_barcode, unread)
            assertParameter(R.string.param_bms_address, "12 34 56 78 9A BC")
            assertParameter(R.string.param_rated_charge_current, activity.getString(R.string.format_value_current_2, 0f))
            assertParameter(R.string.param_rated_discharge_current, activity.getString(R.string.format_value_current_2, 60f))
            assertParameter(R.string.param_rated_discharge_power, activity.getString(R.string.format_value_power_1, 1887f))

            compose.runOnIdle { repository.update(live.withConnectionState(ConnectionState.PARSE_ERROR, true, error)) }
            compose.onNodeWithText(lastReadings, substring = true).performScrollTo().assertIsDisplayed()
            assertParameter(R.string.param_soc, activity.getString(R.string.format_value_percent, 88))

            compose.runOnIdle {
                repository.update(waiting.withConnectionState(ConnectionState.WAITING_RECONNECT, false, reconnecting))
            }
            compose.onNodeWithText(reconnecting).assertIsDisplayed()
            assertParameter(R.string.param_device_address, "12:34:56:78:9A:BC")
            compose.onNodeWithText(activity.getString(R.string.param_serial_number)).assertDoesNotExist()

            compose.runOnIdle { repository.update(empty) }
            compose.onNodeWithText(activity.getString(R.string.parameters_placeholder_title)).assertIsDisplayed()
        } finally {
            compose.runOnIdle { repository.update(empty) }
        }
    }

    @Test
    fun compactParametersLinksAndLongValuesWorkAcrossConfigurations() {
        val activity = compose.activity
        val repository = activity.repository
        val empty = BmsUiState.disconnected(null, null, null)
        val address = "12:34:56:78:9A:BC"
        val serial = "JBD2026LONGSERIAL000000000000000000000000000000000000000000000000000000127"
        val model = "Test Pack 16S"
        val device = JbdDeviceInfo.EMPTY.withBatteryModel(model).withSerialNumber(serial)
        val info = sampleBmsBasicInfo((1 shl 1) or (1 shl 9) or (1 shl 15))
        val live = BmsUiState.withConnectionState(ConnectionState.READING, true, "Test BMS", address, null, info, null)
            .withDeviceInfo(device, null)
        val useLargeChinese = mutableStateOf(false)
        val english = activity.createConfigurationContext(Configuration(activity.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        })
        val chinese = activity.createConfigurationContext(Configuration(activity.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        })
        val list = compose.onNodeWithTag("parameters_list")
        val sections = listOf(
            R.string.parameters_group_connection, R.string.parameters_group_identity, R.string.parameters_group_capacity,
            R.string.parameters_group_electrical, R.string.parameters_group_status
        )

        try {
            compose.runOnUiThread {
                repository.update(live)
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
                                repository.uiState, MainTab.Parameters,
                                onSelectDevice = {}, onDashboard = {}, onDisconnect = {}, onCancelReconnect = {},
                                onSettingChanged = { _, _ -> }, onAutoConnectChanged = {}, onAbout = {}
                            )
                        }
                    }
                }
            }

            compose.onNodeWithText("Test BMS").assertIsDisplayed()
            compose.onNodeWithText(address).assertIsDisplayed()
            compose.onNodeWithText(model).assertIsDisplayed()
            sections.forEach { section ->
                val link = compose.onNode(hasClickAction() and hasText(english.getString(section))).assertIsDisplayed()
                assertEquals(link.getUnclippedBoundsInRoot(), link.getBoundsInRoot())
            }
            val status = hasText(english.getString(R.string.parameters_group_status))
            compose.onNode(status and hasClickAction()).performClick()
            val headingTop = compose.onNode(status and !hasClickAction()).assertIsDisplayed().getBoundsInRoot().top
            assertEquals(list.getBoundsInRoot().top.value, headingTop.value, 1f)
            val protection = listOf(
                R.string.protection_cell_under_voltage, R.string.protection_discharge_over_current,
                R.string.protection_additional_unknown
            ).joinToString("\n") { english.getString(it) }
            compose.onNodeWithText(protection).assertIsDisplayed()

            compose.runOnIdle { useLargeChinese.value = true }
            compose.onNode(hasClickAction() and hasText(chinese.getString(R.string.parameters_group_identity)))
                .performScrollTo().performClick()
            val serialNode = compose.onNodeWithText(serial, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            serialNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertTrue(layouts.single().lineCount > 1)
            assertFalse(layouts.single().hasVisualOverflow)
        } finally {
            compose.runOnUiThread { repository.update(empty) }
        }
    }

    @Test
    fun expandedParametersKeepAnchorsBesideTheValues() {
        val activity = compose.activity
        val repository = activity.repository
        val serial = "JBD2026LONGSERIAL000000000000000000000000000000000000000000000000000000127"
        val info = sampleBmsBasicInfo()
        val live = BmsUiState.withConnectionState(
            ConnectionState.READING, true, "Test BMS", "12:34:56:78:9A:BC", null, info, null
        ).withDeviceInfo(JbdDeviceInfo.EMPTY.withSerialNumber(serial), null)
        val english = activity.createConfigurationContext(Configuration(activity.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        })

        try {
            compose.runOnUiThread {
                repository.update(live)
                activity.setContent {
                    DeviceConfigurationOverride(
                        DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 800.dp)) then
                            DeviceConfigurationOverride.Locales(LocaleList("en"))
                    ) {
                        OpenJbdTheme {
                            MainScreen(
                                repository.uiState, MainTab.Parameters,
                                onSelectDevice = {}, onDashboard = {}, onDisconnect = {}, onCancelReconnect = {},
                                onSettingChanged = { _, _ -> }, onAutoConnectChanged = {}, onAbout = {}
                            )
                        }
                    }
                }
            }

            val list = compose.onNodeWithTag("parameters_list")
            val railTop = compose.onNode(hasClickAction() and hasText(english.getString(R.string.parameters_group_connection)))
                .assertIsDisplayed().getBoundsInRoot()
            val listLeft = list.getBoundsInRoot().left
            assertTrue("Anchor rail stays left of the values", railTop.right <= listLeft)
            assertTrue("Values start after the rail", listLeft > railTop.right)

            val capacity = compose.onNode(hasClickAction() and hasText(english.getString(R.string.parameters_group_capacity)))
                .assertIsDisplayed()
            assertEquals(capacity.getUnclippedBoundsInRoot(), capacity.getBoundsInRoot())
            val status = compose.onNode(hasClickAction() and hasText(english.getString(R.string.parameters_group_status)))
                .assertIsDisplayed()
            assertEquals(status.getUnclippedBoundsInRoot(), status.getBoundsInRoot())
            compose.onNodeWithText("Test BMS").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(serial, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            list.performScrollToNode(hasText(english.getString(R.string.param_protection_state)))
            compose.onNodeWithText(english.getString(R.string.param_protection_state)).assertIsDisplayed()
        } finally {
            compose.runOnUiThread { repository.update(BmsUiState.disconnected(null, null, null)) }
        }
    }

    private fun assertParameter(label: Int, value: String) {
        val title = hasText(compose.activity.getString(label))
        compose.onNodeWithTag("parameters_list").performScrollToNode(title)
        compose.onNode(title and hasText(value)).assertIsDisplayed()
    }
}
