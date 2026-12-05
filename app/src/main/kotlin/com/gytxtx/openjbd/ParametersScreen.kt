package com.gytxtx.openjbd

import android.content.Context
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.protocol.JbdBasicInfo
import kotlinx.coroutines.flow.first

@Composable
internal fun ParametersScreen(snapshot: BmsUiState) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val info = snapshot.basicInfo
    val groups = remember(
        context, configuration, info, snapshot.deviceInfo, snapshot.deviceName, snapshot.deviceAddress
    ) {
        info?.let { context.parameterGroups(snapshot, it) }
    }

    val sectionColor = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier.fillMaxSize().pageWidth().testTag("parameters_list")
            .verticalScroll(rememberParameterScrollState())
            .padding(start = PageGutter, top = 8.dp, end = PageGutter, bottom = 24.dp),
        verticalArrangement = if (groups == null) Arrangement.Center else Arrangement.spacedBy(16.dp)
    ) {
        if (groups == null) {
            EmptyPageContent(
                R.drawable.ic_info_24,
                R.string.parameters_placeholder_title,
                R.string.parameters_placeholder_subtitle,
                Modifier.pageWidth(440.dp)
            )
        } else {
            groups.forEach { group ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ListSectionHeading(group.heading, Modifier.padding(start = 4.dp), color = sectionColor)
                    GroupCard {
                        group.rows.forEachIndexed { index, row ->
                            if (index > 0) InsetDivider()
                            ReadoutRow(stringResource(row.title), row.value)
                        }
                    }
                }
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

private data class Parameter(val title: Int, val value: String)

private fun Context.parameterGroups(snapshot: BmsUiState, info: JbdBasicInfo): List<ParameterGroup> {
    val device = snapshot.deviceInfo
    val unread = getString(R.string.param_unread)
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
        ParameterGroup(R.string.parameters_group_connection, listOf(
            Parameter(R.string.param_bluetooth_name, snapshot.deviceName.orEmpty().ifEmpty { unread }),
            Parameter(R.string.param_device_address, snapshot.deviceAddress.orEmpty().ifEmpty { unread })
        )),
        ParameterGroup(R.string.parameters_group_identity, listOf(
            Parameter(R.string.param_bms_version, info.softwareVersion),
            Parameter(R.string.param_manufacturing_date, info.productionDate),
            Parameter(R.string.param_bms_model, device?.bmsModel.orEmpty().ifEmpty { unread }),
            Parameter(R.string.param_battery_model, device?.batteryModel.orEmpty().ifEmpty { unread }),
            Parameter(R.string.param_manufacturer, device?.manufacturer.orEmpty().ifEmpty { unread }),
            Parameter(R.string.param_serial_number, device?.serialNumber.orEmpty().ifEmpty { unread }),
            Parameter(R.string.param_barcode, device?.barcode.orEmpty().ifEmpty { unread })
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
            Parameter(R.string.param_protection_state, protectionSummary(info))
        ))
    )
}
