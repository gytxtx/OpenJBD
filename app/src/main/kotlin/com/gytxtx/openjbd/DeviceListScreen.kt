package com.gytxtx.openjbd

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

internal data class DiscoveredDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val isDisplay: Boolean
)

internal enum class PermissionRecovery(@param:StringRes val label: Int) {
    Request(R.string.action_grant_permission),
    OpenSettings(R.string.action_open_app_settings)
}

internal data class DeviceListPlaceholder(
    @param:StringRes val title: Int,
    @param:StringRes val subtitle: Int,
    @param:DrawableRes val icon: Int = R.drawable.ic_bluetooth_searching_24,
    val recovery: PermissionRecovery? = null
)

internal data class DeviceListUiState(
    val placeholder: DeviceListPlaceholder,
    val refreshing: Boolean = false,
    val requestingPermissions: Boolean = false,
    val scanFailure: String? = null,
    val devices: List<DiscoveredDevice> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeviceListScreen(
    state: DeviceListUiState,
    onRefresh: () -> Unit,
    onRecoverPermission: (PermissionRecovery) -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    onSelect: (DiscoveredDevice) -> Unit,
    onBack: () -> Unit,
    lastSelectedAddress: String? = null
) {
    val pullState = rememberPullToRefreshState()
    val canRefresh = !state.refreshing && !state.requestingPermissions
    val (batteries, displays) = remember(state.devices) { state.devices.partition { !it.isDisplay } }
    val deviceCount = state.devices.size
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            PageAppBar(
                R.string.toolbar_devices_title,
                navigationIcon = { AppBarAction(R.drawable.ic_arrow_back_24, R.string.action_back, onBack) },
                actions = { AppBarAction(R.drawable.ic_refresh_24, R.string.action_refresh, onRefresh, enabled = canRefresh) }
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).viewportPageWidth()
                .pullToRefresh(isRefreshing = state.refreshing, state = pullState, enabled = canRefresh, onRefresh = onRefresh)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = PageGutter, top = 8.dp, end = PageGutter, bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(SegmentGap)
            ) {
                when {
                    state.requestingPermissions -> item("status") {
                        ScanStatus(stringResource(R.string.status_requesting_permissions), busy = true)
                    }
                    state.refreshing -> item("status") {
                        val detail = if (deviceCount == 0) stringResource(state.placeholder.subtitle)
                            else pluralStringResource(R.plurals.status_found_devices, deviceCount, deviceCount)
                        ScanStatus(stringResource(R.string.status_scanning), busy = true, detail = detail)
                    }
                    deviceCount > 0 -> item("status") {
                        val found = pluralStringResource(R.plurals.status_found_devices, deviceCount, deviceCount)
                        ScanStatus(state.scanFailure ?: found, detail = found.takeIf { state.scanFailure != null })
                    }
                    else -> item("placeholder") {
                        DevicePlaceholderCard(
                            state.placeholder, state.scanFailure, onRecoverPermission, onOpenSystemSettings, onRefresh
                        )
                    }
                }
                deviceGroup(R.string.device_type_battery, batteries, lastSelectedAddress, onSelect)
                deviceGroup(R.string.device_type_display, displays, lastSelectedAddress, onSelect)
            }
            if (canRefresh) {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = false,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = PageGutter)
                )
            }
        }
    }
}

private fun LazyListScope.deviceGroup(
    @StringRes title: Int,
    devices: List<DiscoveredDevice>,
    lastSelectedAddress: String?,
    onSelect: (DiscoveredDevice) -> Unit
) {
    if (devices.isEmpty()) return
    item(title) {
        ListSectionHeading(title, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp))
    }
    itemsIndexed(devices, key = { _, device -> device.address }) { index, device ->
        SegmentSurface(index, devices.size, Modifier.animateItem(
            fadeInSpec = OpenJbdMotion.fadeIn,
            placementSpec = OpenJbdMotion.placement,
            fadeOutSpec = null
        )) {
            DeviceRow(device, device.address.equals(lastSelectedAddress, ignoreCase = true)) { onSelect(device) }
        }
    }
}

@Composable
private fun DevicePlaceholderCard(
    placeholder: DeviceListPlaceholder,
    scanFailure: String?,
    onRecoverPermission: (PermissionRecovery) -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val (icon, tone) = when (placeholder.title) {
        R.string.device_placeholder_bluetooth_off_title -> R.drawable.ic_bluetooth_disabled_24 to BadgeTone.Alert
        R.string.device_placeholder_location_off_title, R.string.device_placeholder_permission_denied_title ->
            placeholder.icon to BadgeTone.Alert
        else -> placeholder.icon to BadgeTone.Neutral
    }
    EmptyPageContent(
        icon, placeholder.title, placeholder.subtitle,
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        tone = tone
    ) {
        scanFailure?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        val recovery = placeholder.recovery
        when {
            recovery != null -> RecoveryButton(recovery.label) { onRecoverPermission(recovery) }
            placeholder.title == R.string.device_placeholder_bluetooth_off_title ->
                RecoveryButton(R.string.action_open_bluetooth_settings) {
                    onOpenSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
                }
            placeholder.title == R.string.device_placeholder_location_off_title ->
                RecoveryButton(R.string.action_open_location_settings) {
                    onOpenSystemSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                }
            placeholder.title == R.string.device_placeholder_no_devices_title ||
                placeholder.title == R.string.device_placeholder_scanner_unavailable_title ->
                RecoveryButton(R.string.action_retry_scan, onRefresh)
        }
    }
}

@Composable
private fun RecoveryButton(@StringRes label: Int, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(label))
    }
}

@Composable
private fun ScanStatus(status: String, busy: Boolean = false, detail: String? = null) {
    val colors = MaterialTheme.colorScheme
    val (container, foreground) = if (busy) BadgeTone.Accent.colors() else BadgeTone.Neutral.colors()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (busy) {
                Surface(shape = CircleShape, color = container, contentColor = foreground) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(9.dp).size(18.dp).clearAndSetSemantics {},
                        color = foreground,
                        strokeWidth = 2.dp
                    )
                }
            } else {
                IconTile(R.drawable.ic_bluetooth_24, Modifier.size(36.dp), container, foreground, CircleShape, 18.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LiveStatus(status)
                detail?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: DiscoveredDevice, lastSelected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = if (device.isDisplay) R.string.device_type_display else R.string.device_type_battery
    val icon = if (device.isDisplay) R.drawable.ic_monitor_24 else R.drawable.ic_battery_4_bar_24
    val tone = if (device.isDisplay) BadgeTone.Accent else BadgeTone.Positive
    val (container, foreground) = tone.colors()
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onSelect)
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        IconTile(icon, Modifier.size(34.dp), container, foreground, CircleShape, 20.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    device.name.displayText(),
                    style = MaterialTheme.typography.titleMedium.tabular
                )
                StatusBadge(stringResource(type), tone)
                if (lastSelected) StatusBadge(stringResource(R.string.device_last_selected))
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                val metadata = MaterialTheme.typography.labelMedium.tabular
                Text(
                    device.address.displayText(),
                    style = metadata,
                    color = colors.onSurfaceVariant
                )
                val signalLabel = stringResource(R.string.device_signal, device.rssi)
                Row(
                    modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(signalLabel) },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SignalBars(device.rssi)
                    Text(
                        stringResource(R.string.device_signal_value, device.rssi),
                        style = metadata,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SignalBars(rssi: Int) {
    val colors = MaterialTheme.colorScheme
    val bars = when {
        rssi >= -55 -> 4
        rssi >= -67 -> 3
        rssi >= -78 -> 2
        else -> 1
    }
    Canvas(Modifier.size(width = 18.dp, height = 14.dp)) {
        val width = size.width / 7f
        for (index in 0 until 4) {
            val height = size.height * (0.35f + index * 0.2f)
            drawRoundRect(
                color = if (index < bars) colors.primary else colors.outlineVariant,
                topLeft = Offset(index * width * 2, size.height - height),
                size = Size(width, height),
                cornerRadius = CornerRadius(width / 2)
            )
        }
    }
}
