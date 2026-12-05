package com.gytxtx.openjbd

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DeviceListActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = AppSettings.preferredContext(instrumentation.targetContext)

    @Test
    fun selectingADiscoveredDeviceReturnsItsAddressAndName() {
        val battery = DiscoveredDevice("12:34:56:78:9A:BC", "Test battery", -42, isDisplay = false)
        val display = DiscoveredDevice("12:34:56:78:9A:BD", "Test display", -61, isDisplay = true)
        withDeviceList { activity, result ->
            compose.runOnIdle {
                activity.recordScanResult(battery.address) { battery }
                activity.recordScanResult(display.address) { display }
                activity.recordScanResult(battery.address) { error("Duplicate result was decoded") }
            }

            compose.onAllNodesWithText(battery.name).assertCountEquals(1)
            assertDeviceReadouts(battery, R.string.device_type_battery)
            assertDeviceReadouts(display, R.string.device_type_display)
            compose.onNodeWithText(display.name).performClick()

            val selected = awaitResult(result)
            assertEquals(Activity.RESULT_OK, selected.resultCode)
            val data = checkNotNull(selected.data)
            assertEquals(display.address, data.getStringExtra(DeviceListActivity.EXTRA_DEVICE_ADDRESS))
            assertEquals(display.name, data.getStringExtra(DeviceListActivity.EXTRA_DEVICE_NAME))
        }
    }

    @Test
    fun toolbarAndSystemBackCancelSelection() {
        withDeviceList { _, result ->
            compose.onNodeWithContentDescription(context.getString(R.string.action_back)).performClick()
            assertEquals(Activity.RESULT_CANCELED, awaitResult(result).resultCode)
        }
        withDeviceList { _, result ->
            compose.onNodeWithText(context.getString(R.string.toolbar_devices_title)).assertIsDisplayed()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            assertEquals(Activity.RESULT_CANCELED, awaitResult(result).resultCode)
        }
    }

    @Test
    fun permissionRecoveryActionsAndBothRefreshInputsReachTheirCallbacks() {
        val denied = context.getString(R.string.status_ble_permission_denied)
        val scanning = context.getString(R.string.status_scanning)
        val state = mutableStateOf(DeviceListUiState(
            DeviceListPlaceholder(
                R.string.device_placeholder_permission_denied_title,
                R.string.device_placeholder_permission_denied_subtitle,
                R.drawable.ic_bluetooth_disabled_24,
                PermissionRecovery.Request
            ),
            status = denied
        ))
        val recoveryActions = mutableListOf<PermissionRecovery>()
        val systemSettingsActions = mutableListOf<String>()
        var refreshes = 0
        withDeviceList { activity, _ ->
            compose.runOnIdle {
                activity.setContent {
                    OpenJbdTheme {
                        DeviceListScreen(
                            state = state.value,
                            onRefresh = {
                                refreshes++
                                state.value = state.value.copy(status = scanning, refreshing = true)
                            },
                            onRecoverPermission = { recoveryActions.add(it) },
                            onOpenSystemSettings = { systemSettingsActions.add(it) },
                            onSelect = {},
                            onBack = activity::finish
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

            compose.onNode(hasScrollAction()).performTouchInput {
                swipeDown(startY = height * 0.1f, endY = height * 0.85f)
            }
            compose.onNodeWithText(scanning).assert(polite)
            compose.runOnIdle {
                assertEquals(1, refreshes)
                state.value = state.value.copy(refreshing = false)
            }
            compose.onNodeWithContentDescription(context.getString(R.string.action_refresh)).performClick()
            compose.runOnIdle {
                assertEquals(2, refreshes)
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
        }
    }

    private fun withDeviceList(test: (DeviceListActivity, AtomicReference<ActivityResult>) -> Unit) {
        val main = compose.activity
        val result = AtomicReference<ActivityResult>()
        val launcher = compose.runOnIdle {
            main.activityResultRegistry.register(
                "device-list-test",
                ActivityResultContracts.StartActivityForResult(),
                result::set
            ).also { it.launch(Intent(main, DeviceListActivity::class.java)) }
        }
        var deviceList: DeviceListActivity? = null
        try {
            compose.waitUntil(5_000) {
                instrumentation.runOnMainSync {
                    deviceList = ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED).filterIsInstance<DeviceListActivity>().firstOrNull()
                }
                deviceList != null
            }
            test(checkNotNull(deviceList), result)
        } finally {
            instrumentation.runOnMainSync {
                deviceList?.takeUnless { it.isFinishing }?.finish()
                launcher.unregister()
            }
        }
    }

    private fun awaitResult(result: AtomicReference<ActivityResult>): ActivityResult {
        compose.waitUntil(5_000) { result.get() != null }
        return checkNotNull(result.get())
    }

    private fun assertDeviceReadouts(device: DiscoveredDevice, type: Int) {
        compose.onNode(
            hasText(device.name) and hasText(context.getString(type)) and
                hasText(device.address) and hasText(context.getString(R.string.device_signal, device.rssi))
        ).assertIsDisplayed()
    }
}
