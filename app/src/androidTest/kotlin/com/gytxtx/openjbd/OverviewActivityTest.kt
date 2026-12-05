package com.gytxtx.openjbd

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdCellVoltages
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OverviewActivityTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules = withoutBmsAutoConnect(compose)

    @Test
    fun launcherShowsDisconnectedOverview() {
        val activity = compose.activity
        compose.runOnIdle { activity.connectionManager.disconnect() }
        compose.onNodeWithText(activity.getString(R.string.connect_placeholder_title)).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.connect_placeholder_subtitle)).assertIsDisplayed()

        compose.onMainTab(activity.getString(R.string.nav_parameters)).performClick().assertIsSelected()
        compose.onNodeWithText(activity.getString(R.string.parameters_placeholder_title)).assertIsDisplayed()
        compose.onMainTab(activity.getString(R.string.nav_overview)).performClick().assertIsSelected()
        compose.onNodeWithText(activity.getString(R.string.connect_placeholder_title)).assertIsDisplayed()
    }

    @Test
    fun overviewShowsLiveReadingsAndCancelsReconnect() {
        val activity = compose.activity
        val repository = activity.repository
        val prefs = AppSettings.prefs(activity)
        val savedUnit = prefs.getString(AppSettings.PREF_TEMP_UNIT, null)
        val reading = activity.getString(R.string.status_ready_reading)
        val reconnecting = activity.getString(R.string.status_reconnecting, reading, 5)
        val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        val list = compose.onNode(hasScrollAction())
        val info = sampleBmsBasicInfo()
        val live = BmsUiState.withConnectionState(
            ConnectionState.READING, true, "JBD", null, reading, info,
            JbdCellVoltages(listOf(3.3f, 3.32f, 3.33f, 3.31f))
        )

        try {
            compose.runOnIdle {
                activity.connectionManager.disconnect()
                prefs.edit().putString(AppSettings.PREF_TEMP_UNIT, AppSettings.VALUE_C).apply()
                repository.update(live)
            }
            compose.onNodeWithText(reading).assert(polite)
            assertReading(activity.getString(R.string.format_value_percent, 88))
            assertReading(activity.getString(R.string.format_value_voltage_2, 52.34))
            assertReading(activity.getString(R.string.format_value_current_2, -12.34))
            assertReading(activity.getString(R.string.format_value_power_1, -645.9))
            val cells = hasText(activity.getString(R.string.pack_cells)) and
                hasText(activity.getString(R.string.format_value_integer, info.cellCount))
            list.performScrollToNode(cells)
            compose.onNode(cells).assertIsDisplayed()
            val mos = hasText(activity.getString(R.string.temperature_mos_probe_label, 1))
            val celsius = hasText(activity.getString(
                R.string.temperature_value, 25.0, activity.getString(R.string.unit_celsius)
            ))
            list.performScrollToNode(mos and celsius)
            compose.onNode(mos and celsius).assertIsDisplayed()
            compose.runOnIdle {
                prefs.edit().putString(AppSettings.PREF_TEMP_UNIT, AppSettings.VALUE_F).apply()
            }
            val fahrenheit = hasText(activity.getString(
                R.string.temperature_value, 77.0, activity.getString(R.string.unit_fahrenheit)
            ))
            list.performScrollToNode(mos and fahrenheit)
            compose.onNode(mos and fahrenheit).assertIsDisplayed()
            assertReading(activity.getString(R.string.cell_delta_voltage))
            val balancingCell = hasText(activity.getString(R.string.cell_label, 1)) and
                hasText(activity.getString(R.string.cell_badge_balance)) and
                hasText(activity.getString(R.string.cell_badge_min))
            list.performScrollToNode(balancingCell)
            val balancingHeight = compose.onNode(balancingCell).assertIsDisplayed().fetchSemanticsNode().size.height
            val regularCell = hasText(activity.getString(R.string.cell_label, 2))
            list.performScrollToNode(regularCell)
            assertEquals(balancingHeight, compose.onNode(regularCell).assertIsDisplayed().fetchSemanticsNode().size.height)

            list.performScrollToIndex(0)
            compose.runOnIdle {
                repository.update(BmsUiState.withConnectionState(
                    ConnectionState.WAITING_RECONNECT, false, "JBD", null, reconnecting, null, null
                ))
            }
            compose.onNodeWithText(reconnecting).assert(polite)
            compose.onNodeWithText(activity.getString(R.string.reconnect_banner_title)).assertIsDisplayed()
            compose.onNodeWithContentDescription(activity.getString(R.string.action_cancel_reconnect)).performClick()
            compose.onNodeWithText(activity.getString(R.string.connect_placeholder_title)).assertIsDisplayed()
            compose.onNodeWithText(activity.getString(R.string.reconnect_banner_title)).assertDoesNotExist()
            compose.runOnIdle {
                assertEquals(ConnectionState.DISCONNECTED, repository.getSnapshot().connectionState)
            }

            compose.runOnIdle { repository.update(live) }
            compose.onNodeWithContentDescription(activity.getString(R.string.action_dashboard)).performClick()
            compose.onNodeWithText(activity.getString(R.string.dashboard_live)).assertIsDisplayed()
            compose.onNodeWithContentDescription(activity.getString(R.string.action_back)).performClick()
            assertReading(activity.getString(R.string.state_of_charge))
        } finally {
            compose.runOnIdle {
                prefs.edit().putString(AppSettings.PREF_TEMP_UNIT, savedUnit).apply()
                repository.update(BmsUiState.disconnected(null, null, null))
            }
        }
    }

    private fun assertReading(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).assertIsDisplayed()
    }
}
