package com.gytxtx.openjbd

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdBasicInfo
import com.gytxtx.openjbd.protocol.JbdCellVoltages
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun OverviewScreen(
    snapshot: BmsUiState,
    onSelectDevice: () -> Unit,
    onCancelReconnect: () -> Unit
) {
    val info = snapshot.basicInfo
    val voltages = snapshot.cellVoltages.takeIf { info != null && it?.cells?.isNotEmpty() == true }
    val connecting = snapshot.connectionState in connectingStates
    val reconnecting = snapshot.connectionState == ConnectionState.WAITING_RECONNECT
    val showTelemetry = info != null || snapshot.connected
    val initialStatus = stringResource(R.string.status_select_bms)
    val hasDisconnectDetail = !snapshot.status.isNullOrBlank() && snapshot.status != initialStatus
    val showConnection = showTelemetry || snapshot.connectionState != ConnectionState.DISCONNECTED || hasDisconnectDetail
    val showPrompt = !showTelemetry && !connecting && !reconnecting
    LazyColumn(
        modifier = Modifier.fillMaxSize().pageWidth(),
        contentPadding = PaddingValues(start = PageGutter, top = 8.dp, end = PageGutter, bottom = 24.dp),
        verticalArrangement = if (showPrompt) Arrangement.Center else Arrangement.Top
    ) {
        if (showConnection) {
            overviewSection("connection") { ConnectionCard(snapshot, onCancelReconnect) }
        }
        if (showPrompt) {
            item("empty") { ConnectPrompt(onSelectDevice) }
        }
        if (showTelemetry) {
            overviewSection("soc") { ChargeCard(info) }
            overviewSection("electrical") { ElectricalReadings(info) }
            overviewSection("status") { BatteryStatusCard(info) }
            overviewSection("pack") { PackCard(info) }
            overviewSection("temperature") { TemperatureCard(info) }
            overviewSection("cell-heading") {
                ListSectionHeading(R.string.cell_voltages_title, Modifier.padding(start = 4.dp, top = 4.dp))
            }
            if (voltages == null) {
                item("empty-cells") {
                    Text(
                        stringResource(R.string.empty_cells),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                overviewSection("cell-summary") { CellSummary(voltages) }
                itemsIndexed(voltages.cells, key = { index, _ -> "cell-$index" }) { index, voltage ->
                    CellVoltage(index, voltage, voltages, info?.balanceStates?.getOrNull(index) == true)
                }
            }
        }
    }
}

private fun LazyListScope.overviewSection(key: String, content: @Composable () -> Unit) {
    item(key) { Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) { content() } }
}

@Composable
private fun ConnectPrompt(onSelectDevice: () -> Unit) {
    Surface(
        modifier = Modifier.pageWidth(560.dp),
        shape = MaterialTheme.shapes.large,
        color = cardSurfaceColor()
    ) {
        BoxWithConstraints {
            if (maxWidth >= 460.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(28.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SignalIllustration(R.drawable.ic_bluetooth_24, 104.dp)
                    ConnectPromptContent(onSelectDevice, Modifier.weight(1f), centered = false)
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SignalIllustration(R.drawable.ic_bluetooth_24, 104.dp)
                    ConnectPromptContent(onSelectDevice, centered = true)
                }
            }
        }
    }
}

@Composable
private fun ConnectPromptContent(
    onSelectDevice: () -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean
) {
    val alignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start
    Column(modifier, horizontalAlignment = alignment, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.connect_placeholder_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            textAlign = textAlign
        )
        Text(
            stringResource(R.string.connect_placeholder_subtitle),
            modifier = Modifier.widthIn(max = 320.dp),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = textAlign
        )
        Button(onClick = onSelectDevice, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(painterResource(R.drawable.ic_bluetooth_searching_24), contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(R.string.action_select_device), Modifier.padding(start = 8.dp))
        }
    }
}

private val connectingStates = setOf(
    ConnectionState.CONNECTING, ConnectionState.DISCOVERING_SERVICES, ConnectionState.ENABLING_NOTIFICATIONS
)

@Composable
private fun ConnectionCard(snapshot: BmsUiState, onCancelReconnect: () -> Unit) {
    val state = snapshot.connectionState
    val (label, icon, tone) = when {
        state == ConnectionState.WAITING_RECONNECT ->
            Triple(R.string.reconnect_banner_title, R.drawable.ic_sync_24, BadgeTone.Accent)
        state in connectingStates ->
            Triple(R.string.connection_connecting, R.drawable.ic_bluetooth_searching_24, BadgeTone.Accent)
        state == ConnectionState.PARSE_ERROR ->
            Triple(R.string.connection_issue, R.drawable.ic_info_24, BadgeTone.Alert)
        snapshot.connected ->
            Triple(R.string.connection_connected, R.drawable.ic_bluetooth_connected_24, BadgeTone.Positive)
        state == ConnectionState.DISCONNECTED ->
            Triple(R.string.connection_disconnected, R.drawable.ic_bluetooth_disabled_24, BadgeTone.Neutral)
        else -> Triple(R.string.connection_issue, R.drawable.ic_link_off_24, BadgeTone.Alert)
    }
    val (background, foreground) = tone.colors()
    val detail = snapshot.status?.takeIf { it.isNotBlank() }
    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(OpenJbdMotion.resize),
        shape = MaterialTheme.shapes.large,
        color = cardSurfaceColor()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconTile(icon, Modifier.size(42.dp), background, foreground, CircleShape)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        snapshot.deviceName?.takeIf { it.isNotBlank() }?.let {
                            Text(it.displayText(), style = MaterialTheme.typography.titleMedium.tabular)
                        }
                        StatusBadge(
                            stringResource(label),
                            tone,
                            if (detail == null) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
                        )
                    }
                    detail?.let { LiveStatus(it) }
                }
            }
            if (state == ConnectionState.WAITING_RECONNECT) {
                val cancelDescription = stringResource(R.string.action_cancel_reconnect)
                TextButton(
                    onClick = onCancelReconnect,
                    modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)
                        .semantics { contentDescription = cancelDescription }
                ) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    }
}

@Composable
private fun ChargeCard(info: JbdBasicInfo?) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer
    ) {
        Column(
            Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    ListSectionHeading(R.string.state_of_charge, color = colors.onPrimaryContainer)
                    Text(
                        info?.let { stringResource(R.string.format_value_percent, it.soc) }
                            ?: stringResource(R.string.placeholder_percent),
                        style = MaterialTheme.typography.displayLarge
                    )
                }
                IconTile(
                    R.drawable.ic_battery_android_bolt_24,
                    Modifier.size(42.dp),
                    lerp(colors.primaryContainer, colors.onPrimaryContainer, 0.12f),
                    colors.onPrimaryContainer,
                    MaterialTheme.shapes.small,
                    iconSize = 22.dp
                )
            }
            if (info != null) {
                TelemetryProgress(
                    info.soc / 100f, colors.onPrimaryContainer,
                    lerp(colors.primaryContainer, colors.onPrimaryContainer, 0.22f),
                    thickness = 12.dp
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val chargeStatus = when {
                        info.current >= 0.05f -> R.string.charge_charging
                        info.current <= -0.05f -> R.string.charge_discharging
                        else -> R.string.charge_idle
                    }
                    StatusBadge(
                        stringResource(chargeStatus),
                        if (chargeStatus == R.string.charge_charging) BadgeTone.Positive else BadgeTone.Neutral
                    )
                    Text(
                        context.chargeEstimate(info),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall.tabular,
                        textAlign = TextAlign.End
                    )
                }
                HorizontalDivider(color = colors.onPrimaryContainer.copy(alpha = 0.20f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledValue(
                        stringResource(R.string.param_remaining_capacity),
                        stringResource(R.string.format_value_capacity_2, info.remainingAh),
                        colors.onPrimaryContainer,
                        Modifier.weight(1f)
                    )
                    LabeledValue(
                        stringResource(R.string.label_nominal_capacity),
                        stringResource(R.string.format_value_capacity_2, info.learnedOrNominalAh),
                        colors.onPrimaryContainer,
                        Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun Context.chargeEstimate(info: JbdBasicInfo): String {
    val current = abs(info.current)
    if (current < 0.05f) return getString(R.string.local_ble_note)
    val charging = info.current >= 0f
    val capacity = if (charging) maxOf(0f, info.learnedOrNominalAh - info.remainingAh) else info.remainingAh
    val hours = capacity / current
    val duration = if (!hours.isFinite() || hours <= 0f) {
        getString(R.string.estimate_duration_zero)
    } else {
        val minutes = (hours * 60f).roundToInt()
        getString(R.string.estimate_duration_hours_minutes, minutes / 60, minutes % 60)
    }
    return getString(if (charging) R.string.estimate_time_to_full else R.string.estimate_time_to_empty, duration)
}

@Composable
private fun ElectricalReadings(info: JbdBasicInfo?) {
    val placeholder = stringResource(R.string.placeholder_value)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ListSectionHeading(R.string.overview_electrical, Modifier.padding(start = 4.dp, top = 4.dp))
        MetricPair(
            Metric(R.string.metric_voltage, R.drawable.ic_battery_4_bar_24, info?.let {
                stringResource(R.string.format_value_voltage_2, it.totalVoltage)
            } ?: placeholder),
            Metric(R.string.metric_current, R.drawable.ic_electric_bolt_24, info?.let {
                stringResource(R.string.format_value_current_2, it.current)
            } ?: placeholder)
        )
        MetricPair(
            Metric(R.string.metric_power, R.drawable.ic_bolt_24, info?.let {
                stringResource(R.string.format_value_power_1, it.totalVoltage * it.current)
            } ?: placeholder),
            Metric(R.string.metric_cycles, R.drawable.ic_cycle_24, info?.let {
                stringResource(R.string.format_value_integer, it.cycleCount)
            } ?: placeholder)
        )
    }
}

private data class Metric(val label: Int, val icon: Int, val value: String)

@Composable
private fun MetricPair(first: Metric, second: Metric) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricCard(first, Modifier.weight(1f).fillMaxHeight())
        MetricCard(second, Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun MetricCard(metric: Metric, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Surface(modifier, MaterialTheme.shapes.medium, cardSurfaceColor()) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconTile(metric.icon, Modifier.size(26.dp), shape = MaterialTheme.shapes.extraSmall, iconSize = 16.dp)
                Text(stringResource(metric.label), style = typography.labelLarge, color = colors.onSurfaceVariant)
            }
            val unitStart = metric.value.lastIndexOf(' ')
            val reading = buildAnnotatedString {
                if (unitStart < 0) {
                    append(metric.value)
                } else {
                    append(metric.value.substring(0, unitStart))
                    withStyle(typography.labelLarge.toSpanStyle().copy(color = colors.onSurfaceVariant)) {
                        append(metric.value.substring(unitStart))
                    }
                }
            }
            Text(reading, style = typography.headlineSmall.tabular)
        }
    }
}

@Composable
private fun BatteryStatusCard(info: JbdBasicInfo?) {
    val context = LocalContext.current
    val placeholder = stringResource(R.string.placeholder_value)
    OverviewPanel(R.string.metric_status) {
        BatteryStatusRow(R.string.metric_mos) {
            MosState(R.string.label_charge, info?.chargeEnabled)
            MosState(R.string.label_discharge, info?.dischargeEnabled)
        }
        val balancing = info?.balanceStates?.any { it } == true
        BatteryStatusRow(R.string.metric_balance) {
            StatusBadge(
                info?.let { context.balanceSummary(it) } ?: placeholder,
                if (balancing) BadgeTone.Accent else BadgeTone.Neutral
            )
        }
        BatteryStatusRow(R.string.metric_protection) {
            val alerts = info?.let { context.activeProtectionLabels(it) }.orEmpty()
            if (info == null || info.protectionState == 0) {
                StatusBadge(
                    if (info == null) placeholder else stringResource(R.string.protection_none),
                    if (info == null) BadgeTone.Neutral else BadgeTone.Positive
                )
            } else {
                alerts.ifEmpty { listOf(stringResource(R.string.protection_active)) }.forEach {
                    StatusBadge(it, BadgeTone.Alert)
                }
            }
        }
    }
}

@Composable
private fun BatteryStatusRow(@StringRes label: Int, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            stringResource(label),
            modifier = Modifier.weight(1f).padding(top = 5.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.weight(2.25f),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) { content() }
    }
}

@Composable
private fun MosState(label: Int, enabled: Boolean?) {
    val context = LocalContext.current
    val state = enabled?.let(context::onOff) ?: stringResource(R.string.placeholder_value)
    StatusBadge(
        stringResource(R.string.format_mos_badge, stringResource(label), state),
        if (enabled == true) BadgeTone.Positive else BadgeTone.Neutral
    )
}

@Composable
private fun PackCard(info: JbdBasicInfo?) {
    val placeholder = stringResource(R.string.placeholder_value)
    OverviewPanel(R.string.metric_pack) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniReadout(
                R.string.pack_cells,
                info?.let { stringResource(R.string.format_value_integer, it.cellCount) } ?: placeholder,
                Modifier.weight(1f).fillMaxHeight()
            )
            MiniReadout(
                R.string.pack_ntc,
                info?.let { stringResource(R.string.format_value_integer, it.ntcCount) } ?: placeholder,
                Modifier.weight(1f).fillMaxHeight()
            )
            MiniReadout(R.string.pack_firmware, info?.softwareVersion ?: placeholder, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun TemperatureCard(info: JbdBasicInfo?) {
    OverviewPanel(R.string.metric_temperature) {
        if (info == null || info.temperaturesC.isEmpty()) {
            Text(
                stringResource(if (info == null) R.string.placeholder_value else R.string.temperature_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            TemperatureGrid(info.temperaturesC)
        }
    }
}

@Composable
private fun TemperatureGrid(temperatures: List<Float>) {
    val context = LocalContext.current
    val prefs = remember(context) { AppSettings.prefs(context) }
    var unitLabel by remember(context, prefs) { mutableStateOf(AppSettings.temperatureUnitLabel(context)) }
    DisposableEffect(context, prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == AppSettings.PREF_TEMP_UNIT) unitLabel = AppSettings.temperatureUnitLabel(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        unitLabel = AppSettings.temperatureUnitLabel(context)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val readings = temperatures.map { AppSettings.displayTemperature(context, it) }
    val tiles = buildList {
        readings.forEachIndexed { index, value ->
            val label = if (index == 0) R.string.temperature_mos_probe_label else R.string.temperature_probe_label
            val tone = if (index == 0) BadgeTone.Positive else BadgeTone.Neutral
            add(TemperatureTile(stringResource(label, index + 1), value, tone))
        }
        if (readings.size > 1) {
            add(TemperatureTile(
                stringResource(R.string.temperature_delta), readings.max() - readings.min(), BadgeTone.Accent
            ))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { tile ->
                    MiniReadout(
                        tile.label,
                        stringResource(R.string.temperature_value, tile.value, unitLabel),
                        Modifier.weight(1f).fillMaxHeight(),
                        tile.tone
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private data class TemperatureTile(val label: String, val value: Float, val tone: BadgeTone)

@Composable
private fun OverviewPanel(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = cardSurfaceColor()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ListSectionHeading(title)
            content()
        }
    }
}

@Composable
private fun MiniReadout(label: Int, value: String, modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.Neutral) {
    MiniReadout(stringResource(label), value, modifier, tone)
}

@Composable
private fun MiniReadout(label: String, value: String, modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.Neutral) {
    val (background, foreground) = tone.colors()
    Surface(
        modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.medium,
        color = background,
        contentColor = foreground
    ) {
        LabeledValue(label, value, foreground, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

@Composable
private fun LabeledValue(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
        Text(value.displayText(), style = MaterialTheme.typography.titleMedium.tabular, color = color)
    }
}

@Composable
private fun CellSummary(voltages: JbdCellVoltages) {
    val metrics = listOf(
        Triple(R.string.cell_min_voltage, voltages.min, BadgeTone.Neutral),
        Triple(R.string.cell_max_voltage, voltages.max, BadgeTone.Neutral),
        Triple(R.string.cell_delta_voltage, voltages.delta, BadgeTone.Accent),
        Triple(R.string.cell_average_voltage, voltages.average, BadgeTone.Neutral)
    )
    BoxWithConstraints {
        val columns = if (maxWidth >= 520.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            metrics.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, voltage, tone) ->
                        MiniReadout(label, stringResource(R.string.format_value_voltage_3, voltage), Modifier.weight(1f), tone)
                    }
                }
            }
        }
    }
}

@Composable
private fun CellVoltage(index: Int, voltage: Float, voltages: JbdCellVoltages, balancing: Boolean) {
    val colors = MaterialTheme.colorScheme
    val varied = voltages.delta > 0f
    val isHigh = varied && voltage == voltages.max
    val isLow = varied && voltage == voltages.min
    val fraction = if (varied) {
        0.08f + 0.92f * (voltage - voltages.min) / voltages.delta
    } else {
        0.5f
    }
    val color = when {
        balancing -> colors.tertiary
        isHigh || isLow -> colors.primary
        else -> colors.outline
    }

    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    stringResource(R.string.cell_label, index + 1),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isHigh) CellBadge(R.string.cell_badge_max_short, R.string.cell_badge_max, BadgeTone.Accent)
                if (isLow) CellBadge(R.string.cell_badge_min_short, R.string.cell_badge_min, BadgeTone.Neutral)
                if (balancing) CellBadge(R.string.cell_badge_balance_short, R.string.cell_badge_balance, BadgeTone.Positive)
                Text(
                    stringResource(R.string.format_value_voltage_3, voltage),
                    style = MaterialTheme.typography.titleMedium.tabular,
                    maxLines = 1
                )
            }
            TelemetryProgress(fraction, color, colors.surfaceVariant, Modifier.clearAndSetSemantics {}, thickness = 5.dp)
        }
        InsetDivider(start = 8.dp, end = 8.dp)
    }
}

@Composable
private fun CellBadge(@StringRes abbreviation: Int, @StringRes label: Int, tone: BadgeTone) {
    val fullLabel = stringResource(label)
    StatusBadge(
        text = stringResource(abbreviation),
        tone = tone,
        modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(fullLabel) },
        compact = true
    )
}
