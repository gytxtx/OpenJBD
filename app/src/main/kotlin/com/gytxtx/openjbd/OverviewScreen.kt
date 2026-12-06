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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdBasicInfo
import com.gytxtx.openjbd.protocol.JbdCellVoltages
import kotlinx.coroutines.launch

private const val PROTECTION_PREVIEW_LIMIT = 2

private class OverviewSection(
    val key: String = "summary",
    val fullWidth: Boolean = false,
    val content: @Composable () -> Unit
)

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
    val context = LocalContext.current
    val cellView = rememberCellViewMode(context)
    val protectionReasons = info?.let { context.activeProtectionLabels(it) }.orEmpty()
    val protectionActive = info != null && info.protectionState != 0
    val hasUnknownProtection = info != null && info.protectionState.countOneBits() > protectionReasons.size
    val hasDisconnectDetail = !snapshot.status.isNullOrBlank() && snapshot.status != initialStatus
    val showConnection = showTelemetry || snapshot.connectionState != ConnectionState.DISCONNECTED || hasDisconnectDetail
    val showPrompt = !showTelemetry && !connecting && !reconnecting
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageWidthDp = pageMeasure(maxWidth)
        // The header and the prompt keep the full measure; only telemetry splits into panels.
        val pageColumns = if (showTelemetry) contentColumns(pageWidthDp) else 1
        val sections = mutableListOf<OverviewSection>()
        if (showConnection) {
            sections += OverviewSection {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConnectionCard(snapshot, onCancelReconnect)
                    if (showTelemetry) {
                        if (protectionActive) {
                            val hasMore = protectionReasons.size > PROTECTION_PREVIEW_LIMIT ||
                                (protectionReasons.isNotEmpty() && hasUnknownProtection)
                            ProtectionNotice(protectionReasons, hasMore) {
                                val statusRow = packRows(sections, pageColumns)
                                    .indexOfFirst { row -> row.any { it.key == "status" } }
                                if (statusRow >= 0) scope.launch { listState.animateScrollToItem(statusRow) }
                            }
                        }
                        ChargeCard(info)
                        ElectricalReadings(info)
                    }
                }
            }
        }
        if (showPrompt) {
            sections += OverviewSection("empty") { ConnectPrompt(onSelectDevice) }
        }
        if (showTelemetry) {
            sections += OverviewSection("status") {
                BatteryStatusCard(info, protectionReasons, hasUnknownProtection)
            }
            if (info != null) {
                sections += OverviewSection("capacity") { CapacityCard(info) }
            }
            sections += OverviewSection("pack") { PackCard(info) }
            sections += OverviewSection("temperature") { TemperatureCard(info) }
            if (pageColumns == 1) {
                sections += OverviewSection("cell-heading") {
                    ListSectionHeading(R.string.cell_voltages_title, Modifier.padding(start = 4.dp, top = 4.dp))
                }
                if (voltages == null) {
                    sections += OverviewSection("empty-cells") {
                        Text(
                            stringResource(R.string.empty_cells),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    sections += OverviewSection("cell-summary") { CellSummary(voltages) }
                    if (cellView == AppSettings.VALUE_CELL_GRID) {
                        sections += OverviewSection("cell-grid") {
                            CellVoltageGrid(voltages, info?.balanceStates)
                        }
                    } else {
                        voltages.cells.forEachIndexed { index, voltage ->
                            sections += OverviewSection("cell-$index") {
                                CellVoltage(index, voltage, voltages, info?.balanceStates?.getOrNull(index) == true)
                            }
                        }
                    }
                }
            } else {
                // The heading travels with its readings; the block spans the page so it can flow wide.
                sections += OverviewSection("cells", fullWidth = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ListSectionHeading(R.string.cell_voltages_title, Modifier.padding(start = 4.dp, top = 4.dp))
                        if (voltages == null) {
                            Text(
                                stringResource(R.string.empty_cells),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            CellSummary(voltages)
                            CellReadings(cellView, voltages, info?.balanceStates)
                        }
                    }
                }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().pageWidth(pageWidthDp),
            state = listState,
            contentPadding = PaddingValues(start = PageGutter, top = 8.dp, end = PageGutter, bottom = 24.dp),
            verticalArrangement = if (showPrompt) Arrangement.Center else Arrangement.Top
        ) {
            packRows(sections, pageColumns).forEach { row ->
                item(row.first().key) {
                    ResponsivePanels(
                        columns = if (row.size == 1 && row.first().fullWidth) 1 else pageColumns,
                        panels = row.map { section ->
                            @Composable {
                                Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), content = { section.content() })
                            }
                        }
                    )
                }
            }
        }
    }
}

/** Sections grouped into grid rows; a full-width section always starts a row of its own. */
private fun packRows(sections: List<OverviewSection>, columns: Int): List<List<OverviewSection>> {
    if (columns <= 1) return sections.map { listOf(it) }
    val rows = mutableListOf<List<OverviewSection>>()
    val current = mutableListOf<OverviewSection>()
    sections.forEach { section ->
        if (section.fullWidth) {
            if (current.isNotEmpty()) {
                rows += current.toList()
                current.clear()
            }
            rows += listOf(section)
            return@forEach
        }
        if (current.size == columns) {
            rows += current.toList()
            current.clear()
        }
        current += section
    }
    if (current.isNotEmpty()) rows += current.toList()
    return rows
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
    val telemetryIssue = snapshot.telemetryIssue()
    val (label, icon, tone) = when {
        state == ConnectionState.WAITING_RECONNECT ->
            Triple(R.string.reconnect_banner_title, R.drawable.ic_sync_24, BadgeTone.Accent)
        state in connectingStates ->
            Triple(R.string.connection_connecting, R.drawable.ic_bluetooth_searching_24, BadgeTone.Accent)
        state == ConnectionState.PARSE_ERROR || telemetryIssue != null ->
            Triple(R.string.connection_issue, R.drawable.ic_info_24, BadgeTone.Alert)
        snapshot.connected ->
            Triple(R.string.connection_connected, R.drawable.ic_bluetooth_connected_24, BadgeTone.Positive)
        state == ConnectionState.DISCONNECTED ->
            Triple(R.string.connection_disconnected, R.drawable.ic_bluetooth_disabled_24, BadgeTone.Neutral)
        else -> Triple(R.string.connection_issue, R.drawable.ic_link_off_24, BadgeTone.Alert)
    }
    val (background, foreground) = tone.colors()
    val status = snapshot.status?.takeIf { it.isNotBlank() }
    val detail = when {
        state == ConnectionState.PARSE_ERROR && snapshot.basicInfo != null ->
            listOfNotNull(status, stringResource(R.string.showing_last_readings)).joinToString("\n")
        telemetryIssue != null -> telemetryIssue
        else -> status
    }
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
private fun ProtectionNotice(reasons: List<String>, hasMore: Boolean, onViewAll: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ListSectionHeading(R.string.protection_active, color = colors.onErrorContainer)
                reasons.take(PROTECTION_PREVIEW_LIMIT).forEach { reason ->
                    Text(reason, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (hasMore) {
                TextButton(
                    onClick = onViewAll,
                    modifier = Modifier.widthIn(max = 128.dp).heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_view_all_protections), color = colors.onErrorContainer)
                }
            }
        }
    }
}

@Composable
private fun ChargeCard(info: JbdBasicInfo?) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ListSectionHeading(R.string.state_of_charge, color = colors.onPrimaryContainer)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    info?.let { stringResource(R.string.format_value_percent, it.soc) }
                        ?: stringResource(R.string.placeholder_percent),
                    style = MaterialTheme.typography.displayLarge.tabular
                )
                if (info != null) {
                    val chargeStatus = when {
                        info.current >= 0.05f -> R.string.charge_charging
                        info.current <= -0.05f -> R.string.charge_discharging
                        else -> R.string.charge_idle
                    }
                    StatusBadge(
                        stringResource(chargeStatus),
                        if (chargeStatus == R.string.charge_charging) BadgeTone.Positive else BadgeTone.Neutral
                    )
                }
            }
            if (info != null) {
                TelemetryProgress(
                    info.soc / 100f, colors.onPrimaryContainer,
                    lerp(colors.primaryContainer, colors.onPrimaryContainer, 0.22f),
                    thickness = 8.dp
                )
            }
        }
    }
}

@Composable
private fun CapacityCard(info: JbdBasicInfo) {
    val context = LocalContext.current
    OverviewPanel(R.string.parameters_group_capacity) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniReadout(
                R.string.param_remaining_capacity,
                stringResource(R.string.format_value_capacity_2, info.remainingAh),
                Modifier.weight(1f)
            )
            MiniReadout(
                R.string.label_nominal_capacity,
                stringResource(R.string.format_value_capacity_2, info.learnedOrNominalAh),
                Modifier.weight(1f)
            )
        }
        MiniReadout(R.string.metric_cycles, stringResource(R.string.format_value_integer, info.cycleCount), Modifier.fillMaxWidth())
        Text(
            context.chargeEstimate(info),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.tabular
        )
    }
}

private fun Context.chargeEstimate(info: JbdBasicInfo): String =
    chargeEstimateOrNull(info) ?: getString(R.string.local_ble_note)

@Composable
private fun ElectricalReadings(info: JbdBasicInfo?) {
    val voltage = info?.let { stringResource(R.string.format_value_voltage_2, it.totalVoltage) }
        ?: stringResource(R.string.placeholder_voltage)
    val current = info?.let { stringResource(R.string.format_value_current_2, it.current) }
        ?: stringResource(R.string.placeholder_current)
    val power = info?.let { stringResource(R.string.format_value_power_1, it.totalVoltage * it.current) }
        ?: stringResource(R.string.placeholder_power)
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, cardSurfaceColor()) {
        BoxWithConstraints(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            val columns = columnsFor(maxWidth, 3, 130.dp * fontScale)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = columns,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ElectricalReading(R.string.metric_voltage, voltage, Modifier.weight(1f))
                ElectricalReading(R.string.metric_current, current, Modifier.weight(1f))
                ElectricalReading(R.string.metric_power, power, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ElectricalReading(@StringRes label: Int, value: String, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(label), style = typography.labelLarge, color = colors.onSurfaceVariant)
        val unitStart = value.lastIndexOf(' ')
        val reading = buildAnnotatedString {
            if (unitStart < 0) {
                append(value)
            } else {
                append(value, 0, unitStart)
                withStyle(typography.labelLarge.toSpanStyle().copy(color = colors.onSurfaceVariant)) {
                    append(value, unitStart, value.length)
                }
            }
        }
        Text(reading, style = typography.titleLarge.tabular)
    }
}

@Composable
private fun BatteryStatusCard(info: JbdBasicInfo?, protectionReasons: List<String>, hasUnknownProtection: Boolean) {
    val context = LocalContext.current
    val placeholder = stringResource(R.string.placeholder_value)
    OverviewPanel(R.string.metric_status) {
        BatteryStatusRow(R.string.metric_protection) {
            when {
                info == null -> StatusBadge(placeholder)
                info.protectionState == 0 -> StatusBadge(stringResource(R.string.protection_none), BadgeTone.Positive)
                protectionReasons.isEmpty() -> StatusBadge(stringResource(R.string.protection_active), BadgeTone.Alert)
                else -> {
                    protectionReasons.forEach { StatusBadge(it, BadgeTone.Alert) }
                    if (hasUnknownProtection) {
                        StatusBadge(stringResource(R.string.protection_additional_unknown), BadgeTone.Alert)
                    }
                }
            }
        }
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
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = columnsFor(maxWidth, 4, 112.dp * fontScale)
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
private fun rememberCellViewMode(context: Context): String {
    val prefs = remember(context) { AppSettings.prefs(context) }
    var cellView by remember(context, prefs) { mutableStateOf(AppSettings.cellViewValue(context)) }
    DisposableEffect(context, prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == AppSettings.PREF_CELL_VIEW) cellView = AppSettings.cellViewValue(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        cellView = AppSettings.cellViewValue(context)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return cellView
}

@Composable
private fun CellVoltage(
    index: Int,
    voltage: Float,
    voltages: JbdCellVoltages,
    balancing: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val highlight = cellHighlight(voltage, voltages, balancing)

    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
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
                CellBadges(highlight, balancing)
                Text(
                    stringResource(R.string.format_value_voltage_3, voltage),
                    style = MaterialTheme.typography.titleMedium.tabular,
                    maxLines = 1
                )
            }
            TelemetryProgress(
                highlight.fraction, highlight.color, colors.surfaceVariant,
                Modifier.clearAndSetSemantics {}, thickness = 5.dp
            )
        }
        InsetDivider(start = 8.dp, end = 8.dp)
    }
}

@Composable
private fun CellVoltageGrid(voltages: JbdCellVoltages, balanceStates: BooleanArray?, modifier: Modifier = Modifier) {
    val spacing = 8.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        CellVoltageGridRows(voltages, balanceStates, cellGridColumns(maxWidth, spacing), spacing)
    }
}

@Composable
private fun cellGridColumns(width: Dp, spacing: Dp): Int {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    return columnsFor(width, 6, 150.dp * fontScale + spacing)
}

@Composable
private fun CellVoltageGridRows(
    voltages: JbdCellVoltages,
    balanceStates: BooleanArray?,
    columns: Int,
    spacing: Dp
) {
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        voltages.cells.chunked(columns).forEachIndexed { rowIndex, row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(spacing)
            ) {
                row.forEachIndexed { columnIndex, voltage ->
                    val index = rowIndex * columns + columnIndex
                    CellVoltageGridTile(
                        index = index,
                        voltage = voltage,
                        voltages = voltages,
                        balancing = balanceStates?.getOrNull(index) == true,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Wide pages keep their own scroll position, so cell readings arrive as chunked rows instead. */
@Composable
private fun CellReadings(
    cellView: String,
    voltages: JbdCellVoltages,
    balanceStates: BooleanArray?
) {
    val spacing = 8.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (cellView == AppSettings.VALUE_CELL_GRID) {
            CellVoltageGridRows(voltages, balanceStates, cellGridColumns(maxWidth, spacing), spacing)
        } else {
            val columns = cellListColumns(maxWidth)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                voltages.cells.chunked(columns).forEachIndexed { rowIndex, row ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(spacing)
                    ) {
                        row.forEachIndexed { columnIndex, voltage ->
                            val index = rowIndex * columns + columnIndex
                            CellVoltage(
                                index = index,
                                voltage = voltage,
                                voltages = voltages,
                                balancing = balanceStates?.getOrNull(index) == true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun cellListColumns(width: Dp): Int {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    return columnsFor(width, 3, 240.dp * fontScale)
}

@Composable
private fun CellVoltageGridTile(
    index: Int,
    voltage: Float,
    voltages: JbdCellVoltages,
    balancing: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val highlight = cellHighlight(voltage, voltages, balancing)
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.medium,
        color = cardSurfaceColor()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                stringResource(R.string.cell_label, index + 1),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.format_value_voltage_3, voltage),
                    style = MaterialTheme.typography.titleMedium.tabular,
                    maxLines = 1
                )
                CellExtremeBadge(highlight)
            }
            if (balancing) CellBalanceBadge()
            TelemetryProgress(
                highlight.fraction, highlight.color, colors.surfaceVariant,
                Modifier.clearAndSetSemantics {}, thickness = 4.dp
            )
        }
    }
}

private class CellHighlight(
    val isHigh: Boolean,
    val isLow: Boolean,
    val fraction: Float,
    val color: Color
)

@Composable
private fun cellHighlight(voltage: Float, voltages: JbdCellVoltages, balancing: Boolean): CellHighlight {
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
    return CellHighlight(isHigh, isLow, fraction, color)
}

@Composable
private fun CellBadges(highlight: CellHighlight, balancing: Boolean) {
    if (!highlight.isHigh && !highlight.isLow && !balancing) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        CellExtremeBadge(highlight)
        if (balancing) CellBalanceBadge()
    }
}

@Composable
private fun CellExtremeBadge(highlight: CellHighlight) {
    when {
        highlight.isHigh -> CellBadge(R.string.cell_badge_max_short, R.string.cell_badge_max, BadgeTone.Accent)
        highlight.isLow -> CellBadge(R.string.cell_badge_min_short, R.string.cell_badge_min, BadgeTone.Neutral)
    }
}

@Composable
private fun CellBalanceBadge() {
    CellBadge(R.string.cell_badge_balance_short, R.string.cell_badge_balance, BadgeTone.Positive)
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
