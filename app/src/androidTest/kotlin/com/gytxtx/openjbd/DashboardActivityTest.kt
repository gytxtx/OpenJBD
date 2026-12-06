package com.gytxtx.openjbd

import android.content.res.Configuration
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdCellVoltages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DashboardActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<DashboardActivity>()

    @Test
    fun rendersLiveMetricsAndAnnouncesConnectionStatus() {
        val activity = compose.activity
        val waiting = activity.getString(R.string.dashboard_waiting_data)
        val disconnected = activity.getString(R.string.status_connection_lost)
        val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

        compose.runOnIdle {
            activity.repository.update(BmsUiState.disconnected(null, null, null))
        }
        compose.onNodeWithText(waiting).assert(polite)
        compose.onNodeWithText(activity.getString(R.string.placeholder_percent)).assertExists()

        val info = sampleBmsBasicInfo()
        val cellVoltages = JbdCellVoltages(listOf(3.265f, 3.271f, 3.285f, 3.269f))
        compose.runOnIdle {
            activity.repository.update(
                BmsUiState.withConnectionState(
                    ConnectionState.READING,
                    true,
                    "JBD-PACK",
                    "A4:C1:38:00:11:22",
                    null,
                    info,
                    cellVoltages
                )
            )
        }

        compose.onNodeWithText(activity.getString(R.string.dashboard_live)).assert(polite)
        compose.onNodeWithText("JBD-PACK").assertIsDisplayed()
        compose.onNodeWithText("A4:C1:38:00:11:22").assertIsDisplayed()
        assertMetricFits(activity.getString(R.string.format_value_percent, 88))
        assertMetricFits(activity.getString(R.string.format_value_voltage_2, 52.34))
        assertMetricFits(activity.getString(R.string.format_value_current_2, -12.34))
        assertMetricFits(activity.getString(R.string.format_value_power_1, -645.9))
        compose.onNodeWithText(activity.getString(R.string.format_value_capacity_2, 10.0f)).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.format_value_capacity_2, 20.0f)).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.format_value_voltage_3, cellVoltages.delta)).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.protection_none)).assertIsDisplayed()

        compose.runOnIdle {
            val live = activity.repository.getSnapshot()
            activity.repository.update(live.withStaleCellVoltages())
        }
        compose.onNodeWithText(activity.getString(R.string.status_cell_readings_stale)).assert(polite)
        compose.onNodeWithText(activity.getString(R.string.dashboard_live)).assertDoesNotExist()
        assertMetricFits(activity.getString(R.string.format_value_voltage_2, 52.34))

        compose.runOnIdle {
            val stale = activity.repository.getSnapshot()
            activity.repository.update(stale.withCellVoltages(cellVoltages, stale.status))
        }
        compose.onNodeWithText(activity.getString(R.string.dashboard_live)).assert(polite)

        compose.runOnIdle {
            activity.repository.update(BmsUiState.disconnected(null, null, disconnected))
        }

        compose.onNodeWithText(disconnected).assert(polite)
        compose.onNodeWithText(activity.getString(R.string.placeholder_percent)).assertExists()
        compose.onNodeWithContentDescription(activity.getString(R.string.action_back)).assertHasClickAction()
        compose.runOnIdle {
            assertEquals(Configuration.ORIENTATION_LANDSCAPE, activity.resources.configuration.orientation)
            assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
        }
    }

    @Test
    fun narrowPortraitWindowKeepsMetricsAndProtectionReachable() {
        val activity = compose.activity
        val snapshot = BmsUiState.withConnectionState(
            ConnectionState.READING, true, "JBD-PACK", "A4:C1:38:00:11:22", null,
            sampleBmsBasicInfo(), JbdCellVoltages(listOf(3.264f, 3.278f))
        )
        compose.runOnUiThread {
            activity.setContent {
                DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 640.dp))) {
                    DashboardScreen(snapshot, onBack = {})
                }
            }
        }

        compose.onNodeWithContentDescription(activity.getString(R.string.action_back)).assertIsDisplayed()
        compose.onNodeWithText("A4:C1:38:00:11:22").assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.dashboard_live)).assertIsDisplayed()
        val voltage = activity.getString(R.string.format_value_voltage_2, 52.34)
        compose.onNodeWithText(voltage).performScrollTo()
        assertMetricFits(voltage)
        compose.onNodeWithText(activity.getString(R.string.protection_none)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.metric_temperature)).performScrollTo().assertIsDisplayed()
    }

    private fun assertMetricFits(value: String) {
        compose.onNodeWithText(value)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(getLayout(layouts))
                val layout = layouts.single()
                assertFalse(
                    "$value overflows ${layout.size} at ${layout.layoutInput.style.fontSize}",
                    layout.hasVisualOverflow
                )
            }
    }
}
