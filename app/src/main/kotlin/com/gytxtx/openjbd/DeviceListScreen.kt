package com.gytxtx.openjbd

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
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
    val status: String = "",
    val refreshing: Boolean = false,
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
    onBack: () -> Unit
) {
    val pullState = rememberPullToRefreshState()
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            PageAppBar(
                R.string.toolbar_devices_title,
                navigationIcon = { AppBarAction(R.drawable.ic_arrow_back_24, R.string.action_back, onBack) },
                actions = { AppBarAction(R.drawable.ic_refresh_24, R.string.action_refresh, onRefresh) }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).pageWidth(),
            state = pullState,
            indicator = {
                if (!state.refreshing) {
                    PullToRefreshDefaults.Indicator(
                        state = pullState,
                        isRefreshing = false,
                        modifier = Modifier.align(Alignment.TopEnd).padding(end = PageGutter)
                    )
                }
            }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = PageGutter, top = 8.dp, end = PageGutter, bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(SegmentGap)
            ) {
                if (state.status.isNotEmpty()) {
                    item("status") {
                        ScanStatus(
                            state.status,
                            state.refreshing,
                            Modifier.padding(bottom = 9.dp)
                        )
                    }
                }
                if (state.devices.isEmpty()) {
                    item("placeholder") {
                        DevicePlaceholderCard(state.placeholder, onRecoverPermission, onOpenSystemSettings, onRefresh)
                    }
                } else {
                    itemsIndexed(state.devices, key = { _, device -> device.address }) { index, device ->
                        SegmentSurface(
                            index, state.devices.size,
                            Modifier.animateItem(
                                fadeInSpec = OpenJbdMotion.fadeIn,
                                placementSpec = OpenJbdMotion.placement,
                                fadeOutSpec = null
                            )
                        ) {
                            DeviceRow(device, onSelect = { onSelect(device) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DevicePlaceholderCard(
    placeholder: DeviceListPlaceholder,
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
    EmptyPageContent(icon, placeholder.title, placeholder.subtitle, tone = tone) {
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
private fun ScanStatus(status: String, refreshing: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (container, foreground) = if (refreshing) BadgeTone.Accent.colors() else BadgeTone.Neutral.colors()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (refreshing) {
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
            LiveStatus(status)
        }
    }
}

@Composable
private fun DeviceRow(device: DiscoveredDevice, onSelect: () -> Unit) {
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
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    device.name.displayText(),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.tabular,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StatusBadge(stringResource(type), tone, compact = true)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val metadata = MaterialTheme.typography.labelMedium.tabular
                Text(
                    device.address.displayText(),
                    modifier = Modifier.weight(1f),
                    style = metadata,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                        color = colors.onSurfaceVariant,
                        maxLines = 1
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
