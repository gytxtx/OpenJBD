package com.gytxtx.openjbd

import android.content.Context
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdBasicInfo
import com.gytxtx.openjbd.protocol.JbdDeviceInfo
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun ParametersScreen(snapshot: BmsUiState) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val info = snapshot.basicInfo
    val groups = remember(context, configuration, info, snapshot.deviceInfo) {
        info?.let { context.parameterGroups(it, snapshot.deviceInfo) }.orEmpty()
    }
    val showConnection = snapshot.connected || snapshot.connectionState != ConnectionState.DISCONNECTED
    val scrollState = rememberParameterScrollState()
    val scope = rememberCoroutineScope()
    val sectionOffsets = remember { mutableMapOf<Int, Int>() }
    val topPadding = 8.dp
    val bottomPadding = 24.dp
    val topPaddingPx = with(LocalDensity.current) { topPadding.roundToPx() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageWidthDp = pageMeasure(maxWidth)
        val useRail = showConnection && sideRailUsable(pageWidthDp)
        // Leave enough room below the final heading for it to align like the other jump targets.
        val lastGroupHeight = (maxHeight - bottomPadding).coerceAtLeast(0.dp)
        val onGroupSelected: (Int) -> Unit = { heading ->
            val offset = sectionOffsets[heading]
            if (offset != null) scope.launch { scrollState.animateScrollTo(offset) }
        }
        val parameterContent: @Composable (Boolean) -> Unit = { anchored ->
            ParameterContent(
                snapshot = snapshot,
                groups = groups,
                sectionOffsets = sectionOffsets,
                topPaddingPx = topPaddingPx,
                lastGroupHeight = lastGroupHeight,
                anchored = anchored,
                onGroupSelected = onGroupSelected
            )
        }
        if (useRail) {
            Row(Modifier.fillMaxSize().pageWidth(pageWidthDp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ParameterRail(
                    headings = listOf(R.string.parameters_group_connection) + groups.map { it.heading },
                    modifier = Modifier.weight(0.42f).padding(top = topPadding),
                    onGroupSelected = onGroupSelected
                )
                Box(
                    Modifier.weight(1f).testTag("parameters_list").verticalScroll(scrollState)
                        .padding(top = topPadding, bottom = bottomPadding),
                    contentAlignment = Alignment.TopCenter
                ) { parameterContent(true) }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().pageWidth(pageWidthDp).testTag("parameters_list").verticalScroll(scrollState)
                    .padding(start = PageGutter, top = topPadding, end = PageGutter, bottom = bottomPadding),
                verticalArrangement = if (showConnection) Arrangement.spacedBy(12.dp) else Arrangement.Center
            ) {
                if (showConnection) parameterContent(false) else EmptyPageContent(
                    R.drawable.ic_info_24,
                    R.string.parameters_placeholder_title,
                    R.string.parameters_placeholder_subtitle,
                    Modifier.pageWidth(440.dp)
                )
            }
        }
    }
}

@Composable
private fun ParameterContent(
    snapshot: BmsUiState,
    groups: List<ParameterGroup>,
    sectionOffsets: MutableMap<Int, Int>,
    topPaddingPx: Int,
    lastGroupHeight: Dp,
    anchored: Boolean,
    onGroupSelected: (Int) -> Unit
) {
    val unread = stringResource(R.string.param_unread)
    val connection = ParameterGroup(R.string.parameters_group_connection, listOf(
        Parameter(R.string.param_bluetooth_name, snapshot.deviceName.orEmpty().ifBlank { unread }, stacked = true),
        Parameter(R.string.param_device_address, snapshot.deviceAddress.orEmpty().ifBlank { unread }, stacked = true)
    ))
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = if (anchored) PageGutter else 0.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ParameterSection(connection, status = parameterStatus(snapshot))
        if (groups.isNotEmpty()) {
            if (!anchored) {
                ParameterGroupLinks(connection.heading, groups, onGroupSelected)
            }
            groups.forEachIndexed { index, group ->
                val height = if (index == groups.lastIndex) Modifier.heightIn(min = lastGroupHeight) else Modifier
                ParameterSection(
                    group,
                    modifier = height.onPlaced { coordinates ->
                        sectionOffsets[group.heading] = coordinates.positionInParent().y.roundToInt() + topPaddingPx
                    }
                )
            }
        }
    }
}

/** On wide pages the jump targets become a permanent side list instead of wrapping chips. */
@Composable
private fun ParameterRail(
    headings: List<Int>,
    modifier: Modifier = Modifier,
    onGroupSelected: (Int) -> Unit
) {
    Column(
        modifier.padding(start = PageGutter, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        headings.forEach { heading ->
            OutlinedButton(
                onClick = { onGroupSelected(heading) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) { Text(stringResource(heading), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun parameterStatus(snapshot: BmsUiState): String? {
    val detail = snapshot.status?.takeIf { it.isNotBlank() }
    return when {
        snapshot.connectionState == ConnectionState.PARSE_ERROR -> {
            val error = detail ?: stringResource(R.string.connection_issue)
            if (snapshot.basicInfo != null) "$error\n${stringResource(R.string.showing_last_readings)}" else error
        }
        snapshot.basicInfoStale -> stringResource(R.string.status_basic_readings_stale)
        snapshot.basicInfo != null -> null
        detail != null -> detail
        snapshot.connected -> stringResource(R.string.status_ready_reading)
        else -> null
    }
}

@Composable
private fun ParameterGroupLinks(connectionHeading: Int, groups: List<ParameterGroup>, onGroupSelected: (Int) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        (listOf(connectionHeading) + groups.map { it.heading }).forEach { heading ->
            OutlinedButton(
                onClick = { onGroupSelected(heading) },
                modifier = Modifier.heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) { Text(stringResource(heading)) }
        }
    }
}

@Composable
private fun ParameterSection(group: ParameterGroup, modifier: Modifier = Modifier, status: String? = null) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ListSectionHeading(group.heading, Modifier.padding(start = 4.dp), color = MaterialTheme.colorScheme.primary)
        GroupCard {
            if (status != null) {
                LiveStatus(status, Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                InsetDivider()
            }
            group.rows.forEachIndexed { index, row ->
                if (index > 0) InsetDivider()
                ReadoutRow(stringResource(row.title), row.value, stacked = row.stacked)
            }
        }
    }
}

private class ParameterScroll(restoredOffset: Int = 0) {
    val state = ScrollState(restoredOffset)
    var pendingOffset = restoredOffset.takeIf { it > 0 }
}

private val parameterScrollSaver = Saver<ParameterScroll, Int>(
    save = { it.pendingOffset ?: it.state.value },
    restore = { ParameterScroll(it) }
)

@Composable
private fun rememberParameterScrollState(): ScrollState {
    val position = rememberSaveable(saver = parameterScrollSaver) { ParameterScroll() }
    val state = position.state
    LaunchedEffect(position) {
        val offset = position.pendingOffset ?: return@LaunchedEffect
        // The first measure after recreation can clamp the offset before the system bar insets arrive.
        val (_, scrolling) = snapshotFlow { state.maxValue to state.isScrollInProgress }
            .first { (limit, scrolling) -> scrolling || (limit != Int.MAX_VALUE && limit >= offset) }
        position.pendingOffset = null
        if (!scrolling) state.scrollTo(offset)
    }
    return state
}

private data class ParameterGroup(val heading: Int, val rows: List<Parameter>)

private data class Parameter(val title: Int, val value: String, val stacked: Boolean = false)

private fun Context.parameterGroups(info: JbdBasicInfo, device: JbdDeviceInfo?): List<ParameterGroup> {
    val unread = getString(R.string.param_unread)
    val ratings = device?.takeIf { it.hasRatings }
    val learnedCapacity = if (info.hasLearnCapacity) {
        getString(R.string.format_value_capacity_2, info.learnCapacityAh)
    } else unread
    val extensionMarker = if (info.hasExtendedInfo) {
        getString(R.string.format_value_integer, info.extensionMarker)
    } else unread
    val alter = if (info.hasExtendedInfo) {
        getString(R.string.format_value_integer, info.alter)
    } else unread
    val balanceCurrent = if (info.hasBalanceCurrent) {
        getString(R.string.format_value_current_2, info.balanceCurrentA)
    } else unread

    return listOf(
        ParameterGroup(R.string.parameters_group_identity, listOf(
            Parameter(R.string.param_battery_model, device?.batteryModel.orEmpty().ifEmpty { unread }, stacked = true),
            Parameter(R.string.param_serial_number, device?.serialNumber.orEmpty().ifEmpty { unread }, stacked = true),
            Parameter(R.string.param_bms_version, info.softwareVersion),
            Parameter(R.string.param_manufacturing_date, info.productionDate),
            Parameter(R.string.param_bms_model, device?.bmsModel.orEmpty().ifEmpty { unread }, stacked = true),
            Parameter(R.string.param_bms_address, device?.bmsAddress.orEmpty().ifEmpty { unread }, stacked = true),
            Parameter(R.string.param_manufacturer, device?.manufacturer.orEmpty().ifEmpty { unread }, stacked = true),
            Parameter(R.string.param_barcode, device?.barcode.orEmpty().ifEmpty { unread }, stacked = true)
        )),
        ParameterGroup(R.string.parameters_group_capacity, listOf(
            Parameter(R.string.param_nominal_capacity, getString(R.string.format_value_capacity_2, info.nominalAh)),
            Parameter(R.string.param_remaining_capacity, getString(R.string.format_value_capacity_2, info.remainingAh)),
            Parameter(R.string.param_learn_capacity, learnedCapacity),
            Parameter(R.string.param_soc, getString(R.string.format_value_percent, info.soc)),
            Parameter(R.string.param_cycle_count, getString(R.string.format_value_integer, info.cycleCount))
        )),
        ParameterGroup(R.string.parameters_group_electrical, listOf(
            Parameter(R.string.param_pack_voltage, getString(R.string.format_value_voltage_2, info.totalVoltage)),
            Parameter(R.string.param_pack_current, getString(R.string.format_value_current_2, info.current)),
            Parameter(R.string.param_pack_power, getString(R.string.format_value_power_1, info.totalVoltage * info.current)),
            Parameter(R.string.param_rated_charge_current,
                ratings?.let { getString(R.string.format_value_current_2, it.ratedChargeCurrentA) } ?: unread),
            Parameter(R.string.param_rated_discharge_current,
                ratings?.let { getString(R.string.format_value_current_2, it.ratedDischargeCurrentA) } ?: unread),
            Parameter(R.string.param_rated_discharge_power,
                ratings?.let { getString(R.string.format_value_power_1, it.ratedDischargePowerW) } ?: unread),
            Parameter(R.string.param_cell_count, getString(R.string.format_value_integer, info.cellCount)),
            Parameter(R.string.param_ntc_count, getString(R.string.format_value_integer, info.ntcCount)),
            Parameter(R.string.param_charge_mos, onOff(info.chargeEnabled)),
            Parameter(R.string.param_discharge_mos, onOff(info.dischargeEnabled))
        )),
        ParameterGroup(R.string.parameters_group_status, listOf(
            Parameter(R.string.param_extension_marker, extensionMarker),
            Parameter(R.string.param_alter, alter),
            Parameter(R.string.param_balance_current, balanceCurrent),
            Parameter(R.string.param_balance_state, balanceSummary(info)),
            Parameter(R.string.param_protection_state, protectionSummary(info), stacked = true)
        ))
    )
}
