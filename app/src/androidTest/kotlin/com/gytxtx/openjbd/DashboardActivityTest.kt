package com.gytxtx.openjbd

import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.protocol.JbdFrame
import com.gytxtx.openjbd.protocol.JbdParser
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

        // Basic-info response with 88% charge, 52.34 V, and -12.34 A.
        val frame = JbdFrame.parse(byteArrayOf(
            0xdd.toByte(), 0x03, 0x00, 0x17,
            0x14, 0x72, 0xfb.toByte(), 0x2e, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 88, 3, 4, 0,
            0xfd.toByte(), 0xdb.toByte(), 0x77
        ))
        val info = JbdParser.parseBasicInfo(frame)
        compose.runOnIdle {
            activity.repository.update(activity.repository.getSnapshot().withBasicInfo(info, null))
        }

        compose.onNodeWithText(activity.getString(R.string.dashboard_live)).assert(polite)
        assertMetricFits(activity.getString(R.string.format_value_percent, 88))
        assertMetricFits(activity.getString(R.string.format_value_voltage_2, 52.34))
        assertMetricFits(activity.getString(R.string.format_value_current_2, -12.34))
        assertMetricFits(activity.getString(R.string.format_value_power_1, -645.9))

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
