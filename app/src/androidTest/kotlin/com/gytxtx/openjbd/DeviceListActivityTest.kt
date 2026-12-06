package com.gytxtx.openjbd

import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DeviceListActivityTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules = withoutBmsAutoConnect(compose)

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = AppSettings.preferredContext(instrumentation.targetContext)

    @Test
    fun selectingADiscoveredDeviceFinishesWithItsAddressAndName() {
        val battery = DiscoveredDevice("12:34:56:78:9A:BC", "Test battery", -42, isDisplay = false)
        val display = DiscoveredDevice("12:34:56:78:9A:BD", "Test display", -61, isDisplay = true)
        ActivityScenario.launch(DeviceListActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.recordScanResult(display.address) { display }
                activity.recordScanResult(battery.address) { battery }
                activity.recordScanResult(battery.address) { error("Duplicate result was decoded") }
                val data = DeviceListActivity.selectionIntent(display)
                assertEquals(display.address, data.getStringExtra(DeviceListActivity.EXTRA_DEVICE_ADDRESS))
                assertEquals(display.name, data.getStringExtra(DeviceListActivity.EXTRA_DEVICE_NAME))
                activity.selectDevice(display)
                assertTrue(activity.isFinishing)
            }
        }
    }

    @Test
    fun permissionRecoveryActionsAndBothRefreshInputsReachTheirCallbacks() {
        val denied = context.getString(R.string.device_placeholder_permission_denied_title)
        val scanning = context.getString(R.string.status_scanning)
        val noDevices = DeviceListPlaceholder(
            R.string.device_placeholder_no_devices_title, R.string.device_placeholder_no_devices_subtitle
        )
        val state = mutableStateOf(DeviceListUiState(
            DeviceListPlaceholder(
                R.string.device_placeholder_permission_denied_title,
                R.string.device_placeholder_permission_denied_subtitle,
                R.drawable.ic_bluetooth_disabled_24,
                PermissionRecovery.Request
            )
        ))
        val recoveryActions = mutableListOf<PermissionRecovery>()
        val systemSettingsActions = mutableListOf<String>()
        var refreshes = 0
        var backRequests = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                OpenJbdTheme {
                    DeviceListScreen(
                        state = state.value,
                        onRefresh = {
                            refreshes++
                            state.value = state.value.copy(
                                placeholder = DeviceListPlaceholder(
                                    R.string.device_placeholder_scanning_title, R.string.device_placeholder_scanning_subtitle
                                ),
                                refreshing = true
                            )
                        },
                        onRecoverPermission = { recoveryActions.add(it) },
                        onOpenSystemSettings = { systemSettingsActions.add(it) },
                        onSelect = {},
                        onBack = { backRequests++ }
                    )
                }
            }
        }

        val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        compose.onNodeWithText(denied).assert(polite)
        compose.onNodeWithText(context.getString(R.string.action_grant_permission))
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle {
            state.value = state.value.copy(placeholder = state.value.placeholder.copy(recovery = PermissionRecovery.OpenSettings))
        }
        compose.onNodeWithText(context.getString(R.string.action_open_app_settings)).performClick()

        val list = compose.onNode(hasScrollAction())
        list.performTouchInput {
            down(Offset(centerX, height * 0.1f))
            moveTo(Offset(centerX, height * 0.85f))
        }
        val listBounds = list.getBoundsInRoot()
        val indicatorBounds = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
            useUnmergedTree = true
        ).assertIsDisplayed().getBoundsInRoot()
        val listCenter = (listBounds.left.value + listBounds.right.value) / 2f
        val indicatorCenter = (indicatorBounds.left.value + indicatorBounds.right.value) / 2f
        assertEquals(listCenter, indicatorCenter, 1f)
        assertTrue(indicatorBounds.top >= listBounds.top)
        list.performTouchInput { up() }
        compose.onNodeWithText(scanning).assert(polite)
        compose.onAllNodesWithText(scanning).assertCountEquals(1)
        compose.onNodeWithContentDescription(context.getString(R.string.action_refresh)).assertIsNotEnabled()
        compose.onNode(hasScrollAction()).performTouchInput {
            swipeDown(startY = height * 0.1f, endY = height * 0.85f)
        }
        compose.runOnIdle {
            assertEquals(1, refreshes)
            state.value = DeviceListUiState(noDevices)
        }
        compose.onAllNodesWithText(context.getString(R.string.device_placeholder_no_devices_title)).assertCountEquals(1)
        compose.onNodeWithText(context.getString(R.string.action_retry_scan)).performClick()
        compose.runOnIdle {
            assertEquals(2, refreshes)
            state.value = DeviceListUiState(noDevices)
        }
        compose.onNodeWithContentDescription(context.getString(R.string.action_refresh)).assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(3, refreshes)
            assertEquals(listOf(PermissionRecovery.Request, PermissionRecovery.OpenSettings), recoveryActions)
        }

        compose.runOnIdle {
            state.value = DeviceListUiState(DeviceListPlaceholder(
                R.string.device_placeholder_bluetooth_off_title,
                R.string.device_placeholder_bluetooth_off_subtitle
            ))
        }
        compose.onNodeWithText(context.getString(R.string.action_open_bluetooth_settings)).performClick()
        compose.runOnIdle {
            state.value = DeviceListUiState(DeviceListPlaceholder(
                R.string.device_placeholder_location_off_title,
                R.string.device_placeholder_location_off_subtitle
            ))
        }
        compose.onNodeWithText(context.getString(R.string.action_open_location_settings)).performClick()
        compose.runOnIdle {
            assertEquals(
                listOf(Settings.ACTION_BLUETOOTH_SETTINGS, Settings.ACTION_LOCATION_SOURCE_SETTINGS),
                systemSettingsActions
            )
        }

        compose.onNodeWithContentDescription(context.getString(R.string.action_back)).performClick()
        compose.runOnIdle { assertEquals(1, backRequests) }
    }

    @Test
    fun compactDeviceListKeepsSameNameRowsDistinctWhileScanning() {
        val display = DiscoveredDevice("12:34:56:78:9A:BD", "Test JBD", -52, isDisplay = true)
        val firstBattery = DiscoveredDevice("12:34:56:78:9A:BE", "Test JBD", -85, isDisplay = false)
        val secondBattery = DiscoveredDevice("12:34:56:78:9A:BF", "Test JBD", -42, isDisplay = false)
        val state = mutableStateOf(DeviceListUiState(
            DeviceListPlaceholder(R.string.device_placeholder_scanning_title, R.string.device_placeholder_scanning_subtitle),
            refreshing = true,
            devices = listOf(display, firstBattery, secondBattery)
        ))
        val largeChinese = mutableStateOf(false)
        val selected = mutableListOf<DiscoveredDevice>()
        val longName = "A longer device name for checking the entire Bluetooth advertisement name at large text sizes"

        val host = compose.activity
        compose.runOnUiThread {
            host.setContent {
                val large = largeChinese.value
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 640.dp)) then
                        DeviceConfigurationOverride.FontScale(if (large) 2f else 1f) then
                        DeviceConfigurationOverride.DarkMode(large) then
                        DeviceConfigurationOverride.Locales(LocaleList(if (large) "zh-CN" else "en"))
                ) {
                    OpenJbdTheme {
                        DeviceListScreen(
                            state.value, onRefresh = {}, onRecoverPermission = {}, onOpenSystemSettings = {},
                            onSelect = { selected.add(it) }, onBack = {},
                            lastSelectedAddress = firstBattery.address.lowercase()
                        )
                    }
                }
            }
        }

        val firstRow = compose.onNode(hasText(firstBattery.address) and hasText("Battery") and hasText("Last selected"))
        val secondRow = compose.onNode(hasText(secondBattery.address) and hasText("Battery"))
        val displayRow = compose.onNode(hasText(display.address) and hasText("Display"))
        assertTrue(firstRow.getBoundsInRoot().top < secondRow.getBoundsInRoot().top)
        assertTrue(secondRow.getBoundsInRoot().top < displayRow.getBoundsInRoot().top)
        compose.onAllNodesWithText("Last selected").assertCountEquals(1)
        compose.onAllNodesWithText("Scanning…").assertCountEquals(1)
        compose.onNodeWithText("Found 3 devices").assertIsDisplayed()
        listOf(firstBattery.address, secondBattery.address, display.address).forEach { address ->
            val node = compose.onNodeWithText(address, useUnmergedTree = true).assertIsDisplayed()
            assertEquals(node.getUnclippedBoundsInRoot(), node.getBoundsInRoot())
        }
        displayRow.performClick()
        compose.runOnIdle { assertEquals(listOf(display), selected) }

        compose.runOnIdle {
            largeChinese.value = true
            state.value = state.value.copy(refreshing = false, devices = listOf(display.copy(name = longName), firstBattery, secondBattery))
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(longName))
        val displayName = compose.onNodeWithText(longName, useUnmergedTree = true).assertIsDisplayed()
        val textLayouts = mutableListOf<TextLayoutResult>()
        displayName.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(textLayouts) }
        assertTrue(textLayouts.single().lineCount > 1)
        assertFalse(textLayouts.single().hasVisualOverflow)
        compose.onNodeWithContentDescription("刷新").assertIsEnabled()
    }
}
