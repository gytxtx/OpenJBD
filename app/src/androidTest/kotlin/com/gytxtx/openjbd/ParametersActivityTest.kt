package com.gytxtx.openjbd

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdDeviceInfo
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

        try {
            compose.runOnIdle {
                activity.connectionManager.disconnect()
                repository.update(empty)
            }
            compose.onMainTab(activity.getString(R.string.nav_parameters)).performClick()
            compose.onNodeWithText(activity.getString(R.string.parameters_placeholder_title)).assertIsDisplayed()

            compose.runOnIdle { repository.update(live) }
            assertParameter(R.string.param_bluetooth_name, "Test BMS")
            assertParameter(R.string.param_device_address, "12:34:56:78:9A:BC")
            assertParameter(R.string.param_serial_number, unread)
            assertParameter(R.string.param_soc, activity.getString(R.string.format_value_percent, 88))
            assertParameter(R.string.param_pack_voltage, activity.getString(R.string.format_value_voltage_2, 52.34))
            assertParameter(R.string.param_extension_marker, unread)
            assertParameter(R.string.param_protection_state, activity.getString(R.string.protection_none))

            compose.runOnIdle {
                repository.update(live.withDeviceInfo(JbdDeviceInfo.EMPTY.withSerialNumber("JBD-123"), null))
            }
            assertParameter(R.string.param_serial_number, "JBD-123")
            assertParameter(R.string.param_barcode, unread)

            compose.runOnIdle { repository.update(empty) }
            compose.onNodeWithText(activity.getString(R.string.parameters_placeholder_title)).assertIsDisplayed()
        } finally {
            compose.runOnIdle { repository.update(empty) }
        }
    }

    private fun assertParameter(label: Int, value: String) {
        val title = hasText(compose.activity.getString(label))
        compose.onNodeWithTag("parameters_list").performScrollToNode(title)
        compose.onNode(title and hasText(value)).assertIsDisplayed()
    }
}
