package com.gytxtx.openjbd

import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdCellVoltages
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OverviewActivityTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules = withoutBmsAutoConnect(compose)

    @After
    fun clearReadings() {
        val repository = compose.activity.repository
        compose.runOnUiThread { repository.update(BmsUiState.disconnected(null, null, null)) }
    }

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
            compose.onNodeWithText(activity.getString(R.string.format_value_percent, 88)).assertDoesNotExist()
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
            }
        }
    }

    @Test
    fun compactOverviewShowsProtectionAndKeyReadingsBeforeScrolling() {
        val activity = compose.activity
        val info = sampleBmsBasicInfo((1 shl 1) or (1 shl 9) or (1 shl 10) or (1 shl 15))
        val reading = activity.getString(R.string.status_ready_reading)
        val largeText = mutableStateOf(false)
        compose.runOnUiThread {
            activity.repository.update(BmsUiState.withConnectionState(
                ConnectionState.READING, true, "JBD", null, reading, info, null
            ))
            activity.setContent {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 640.dp)) then
                        DeviceConfigurationOverride.FontScale(if (largeText.value) 2f else 1f) then
                        DeviceConfigurationOverride.DarkMode(largeText.value)
                ) {
                    OpenJbdTheme {
                        MainScreen(
                            activity.repository.uiState, MainTab.Overview,
                            onSelectDevice = {}, onDashboard = {}, onDisconnect = {}, onCancelReconnect = {},
                            onSettingChanged = { _, _ -> }, onAutoConnectChanged = {}, onAbout = {}
                        )
                    }
                }
            }
        }

        val notice = hasText(activity.getString(R.string.protection_active)) and
            hasText(activity.getString(R.string.protection_cell_under_voltage)) and
            hasText(activity.getString(R.string.protection_discharge_over_current))
        val shortCircuit = activity.getString(R.string.protection_short_circuit)
        val soc = activity.getString(R.string.format_value_percent, info.soc)
        val noticeBounds = compose.onNode(notice).assertIsDisplayed().getBoundsInRoot()
        assertTrue(noticeBounds.bottom <= compose.onNodeWithText(soc).getBoundsInRoot().top)
        compose.onNode(notice and hasText(shortCircuit)).assertDoesNotExist()
        val readings = listOf(
            soc,
            activity.getString(R.string.charge_discharging),
            activity.getString(R.string.format_value_voltage_2, info.totalVoltage),
            activity.getString(R.string.format_value_current_2, info.current),
            activity.getString(R.string.format_value_power_1, info.totalVoltage * info.current)
        )
        // Power is the last row of the electrical group and can fall below the phone fold.
        readings.dropLast(1).forEach { value ->
            val node = compose.onNodeWithText(value).assertIsDisplayed()
            assertEquals(node.getUnclippedBoundsInRoot(), node.getBoundsInRoot())
        }
        val power = compose.onNodeWithText(readings.last()).performScrollTo().assertIsDisplayed()
        assertEquals(power.getUnclippedBoundsInRoot(), power.getBoundsInRoot())
        compose.onNodeWithText(activity.getString(R.string.action_view_all_protections)).performClick()
        compose.onNodeWithText(activity.getString(R.string.metric_status)).assertIsDisplayed()
        compose.onNodeWithText(shortCircuit).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.protection_additional_unknown)).assertIsDisplayed()

        compose.runOnIdle { largeText.value = true }
        compose.onNode(hasScrollAction()).performScrollToIndex(0)
        readings.forEach { value ->
            val node = compose.onNodeWithText(value).performScrollTo().assertIsDisplayed()
            assertEquals(node.getUnclippedBoundsInRoot(), node.getBoundsInRoot())
        }
    }

    @Test
    fun overviewDistinguishesWaitingFromLastReadings() {
        val activity = compose.activity
        val repository = activity.repository
        val reading = activity.getString(R.string.status_ready_reading)
        val error = activity.getString(R.string.status_parse_error, "Invalid frame")
        val showingLastReadings = activity.getString(R.string.showing_last_readings)
        val waiting = BmsUiState.withConnectionState(ConnectionState.READY, true, "JBD", null, reading, null, null)
        val firstReadError = waiting.withConnectionState(ConnectionState.PARSE_ERROR, true, error)
        val info = sampleBmsBasicInfo()

        compose.runOnIdle { repository.update(waiting) }
        compose.onNodeWithText(reading).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.placeholder_percent)).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.placeholder_voltage)).assertIsDisplayed()

        compose.runOnIdle { repository.update(firstReadError) }
        compose.onNodeWithText(error).assertIsDisplayed()
        compose.onNodeWithText(showingLastReadings, substring = true).assertDoesNotExist()

        compose.runOnIdle {
            repository.update(waiting.withBasicInfo(info, reading).withConnectionState(ConnectionState.PARSE_ERROR, true, error))
        }
        compose.onNodeWithText(showingLastReadings, substring = true).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.format_value_percent, info.soc)).assertIsDisplayed()

        compose.runOnIdle { repository.update(waiting.withBasicInfo(info, reading)) }
        compose.onNodeWithText(showingLastReadings, substring = true).assertDoesNotExist()
    }

    @Test
    fun overviewComposesCellRowsOnlyNearTheViewport() {
        val activity = compose.activity
        val prefs = AppSettings.prefs(activity)
        val savedCellView = prefs.getString(AppSettings.PREF_CELL_VIEW, null)
        val cellCount = 96
        val live = BmsUiState.withConnectionState(
            ConnectionState.READING, true, "JBD", null, activity.getString(R.string.status_ready_reading),
            sampleBmsBasicInfo(), JbdCellVoltages(List(cellCount) { 3.3f + it * 0.001f })
        )
        val compact = DpSize(420.dp, 800.dp)
        val expanded = DpSize(1280.dp, 800.dp)
        val first = hasText(activity.getString(R.string.cell_label, 1))
        val last = hasText(activity.getString(R.string.cell_label, cellCount))
        val list = compose.onNode(hasScrollAction())
        try {
            for ((size, view) in listOf(
                compact to AppSettings.VALUE_CELL_GRID,
                expanded to AppSettings.VALUE_CELL_GRID,
                expanded to AppSettings.VALUE_CELL_LIST
            )) {
                compose.runOnUiThread {
                    prefs.edit().putString(AppSettings.PREF_CELL_VIEW, view).apply()
                    activity.setContent {
                        DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)) {
                            OpenJbdTheme { OverviewScreen(live, {}, {}) }
                        }
                    }
                }
                list.performScrollToNode(first)
                compose.onNode(first).assertIsDisplayed()
                compose.onNode(last).assertDoesNotExist()
                list.performScrollToNode(last)
                compose.onNode(last).assertIsDisplayed()
            }
        } finally {
            compose.runOnUiThread {
                prefs.edit().putString(AppSettings.PREF_CELL_VIEW, savedCellView).apply()
            }
        }
    }

    @Test
    fun expandedOverviewPlacesReadingsAndCellsSideBySide() {
        val activity = compose.activity
        val info = sampleBmsBasicInfo((1 shl 1) or (1 shl 9) or (1 shl 10) or (1 shl 15))
        val reading = activity.getString(R.string.status_ready_reading)
        val cells = JbdCellVoltages(List(16) { 3.28f + (it % 4) * 0.01f })
        compose.runOnUiThread {
            activity.repository.update(BmsUiState.withConnectionState(
                ConnectionState.READING, true, "JBD", null, reading, info, cells
            ))
            activity.setContent {
                DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 800.dp))) {
                    OpenJbdTheme {
                        MainScreen(
                            activity.repository.uiState, MainTab.Overview,
                            onSelectDevice = {}, onDashboard = {}, onDisconnect = {}, onCancelReconnect = {},
                            onSettingChanged = { _, _ -> }, onAutoConnectChanged = {}, onAbout = {}
                        )
                    }
                }
            }
        }

        val list = compose.onNode(hasScrollAction())
        fun reveal(title: String): DpRect {
            list.performScrollToNode(hasText(title))
            val node = compose.onNodeWithText(title).assertIsDisplayed()
            assertEquals(node.getUnclippedBoundsInRoot(), node.getBoundsInRoot())
            return node.getBoundsInRoot()
        }

        // Row-major panels: the first three share a row, the next two wrap back to the left edge.
        val charge = reveal(activity.getString(R.string.state_of_charge))
        val status = reveal(activity.getString(R.string.metric_status))
        val capacity = reveal(activity.getString(R.string.parameters_group_capacity))
        val pack = reveal(activity.getString(R.string.metric_pack))
        val temperature = reveal(activity.getString(R.string.metric_temperature))
        assertTrue("Status sits beside the summary", status.left > charge.right)
        assertTrue("Capacity starts a new panel", capacity.left > status.right)
        assertTrue("Pack wraps to the next row", pack.left < capacity.left)
        assertTrue("Temperature sits beside pack", temperature.left > pack.right)

        val firstCell = reveal(activity.getString(R.string.cell_label, 1))
        val secondCell = compose.onNode(hasText(activity.getString(R.string.cell_label, 2))).getBoundsInRoot()
        assertTrue("Cell tiles flow across the full page width", secondCell.left > firstCell.right)
        val lastCell = hasText(activity.getString(R.string.cell_label, 16))
        list.performScrollToNode(lastCell)
        compose.onNode(lastCell).assertIsDisplayed()

        list.performScrollToIndex(0)
        compose.onNodeWithText(activity.getString(R.string.action_view_all_protections)).performClick()
        compose.onNodeWithText(activity.getString(R.string.protection_short_circuit)).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.protection_additional_unknown)).assertIsDisplayed()

        val prefs = AppSettings.prefs(activity)
        val savedCellView = prefs.getString(AppSettings.PREF_CELL_VIEW, null)
        try {
            compose.runOnIdle {
                prefs.edit().putString(AppSettings.PREF_CELL_VIEW, AppSettings.VALUE_CELL_GRID).apply()
            }
            val highlights = listOf(1 to R.string.cell_badge_min, 4 to R.string.cell_badge_max)
            for ((cellNumber, badgeLabel) in highlights) {
                val cell = hasText(activity.getString(R.string.cell_label, cellNumber))
                list.performScrollToNode(cell)
                val voltage = hasText(activity.getString(R.string.format_value_voltage_3, cells.cells[cellNumber - 1]))
                val badge = hasText(activity.getString(badgeLabel))
                val voltageBounds = compose.onNode(voltage and hasAnySibling(cell), useUnmergedTree = true)
                    .assertIsDisplayed().getBoundsInRoot()
                val badgeBounds = compose.onNode(badge and hasAnySibling(cell), useUnmergedTree = true)
                    .assertIsDisplayed().getBoundsInRoot()
                assertTrue(badgeBounds.left > voltageBounds.right)
                assertTrue(badgeBounds.top < voltageBounds.bottom && voltageBounds.top < badgeBounds.bottom)
            }
            list.performScrollToNode(lastCell)
            compose.onNode(lastCell).assertIsDisplayed()
        } finally {
            compose.runOnIdle {
                prefs.edit().putString(AppSettings.PREF_CELL_VIEW, savedCellView).apply()
            }
        }
    }

    @Test
    fun mediumOverviewKeepsOneReadableColumn() {
        val activity = compose.activity
        val info = sampleBmsBasicInfo()
        val reading = activity.getString(R.string.status_ready_reading)
        compose.runOnUiThread {
            activity.repository.update(BmsUiState.withConnectionState(
                ConnectionState.READING, true, "JBD", null, reading, info,
                JbdCellVoltages(List(16) { 3.3f })
            ))
            activity.setContent {
                DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(700.dp, 900.dp))) {
                    OpenJbdTheme {
                        MainScreen(
                            activity.repository.uiState, MainTab.Overview,
                            onSelectDevice = {}, onDashboard = {}, onDisconnect = {}, onCancelReconnect = {},
                            onSettingChanged = { _, _ -> }, onAutoConnectChanged = {}, onAbout = {}
                        )
                    }
                }
            }
        }

        val charge = compose.onNodeWithText(activity.getString(R.string.state_of_charge)).assertIsDisplayed()
        val list = compose.onNode(hasScrollAction())
        val capacityTitle = hasText(activity.getString(R.string.parameters_group_capacity))
        list.performScrollToNode(capacityTitle)
        val capacity = compose.onNode(capacityTitle).assertIsDisplayed().getBoundsInRoot()
        assertTrue("Capacity stays below the charge card", capacity.top > charge.getBoundsInRoot().bottom)
        val cellTitle = hasText(activity.getString(R.string.cell_label, 16))
        list.performScrollToNode(cellTitle)
        val cell = compose.onNode(cellTitle).assertIsDisplayed().getBoundsInRoot()
        assertTrue("Cell readings stay in the same column", cell.left < capacity.right && cell.right > capacity.left)
    }

    private fun assertReading(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).assertIsDisplayed()
    }
}
