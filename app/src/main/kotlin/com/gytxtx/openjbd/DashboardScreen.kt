package com.gytxtx.openjbd

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.annotation.DimenRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdBasicInfo
import com.gytxtx.openjbd.protocol.JbdCellVoltages
import java.util.Date

private val dashboardConnectingStates = setOf(
    ConnectionState.CONNECTING,
    ConnectionState.DISCOVERING_SERVICES,
    ConnectionState.ENABLING_NOTIFICATIONS,
    ConnectionState.WAITING_RECONNECT
)

@Composable
internal fun DashboardScreen(snapshot: BmsUiState, onBack: () -> Unit) {
    val info = snapshot.basicInfo
    val voltages = snapshot.cellVoltages?.takeIf { info != null && it.cells.isNotEmpty() }
    val state = snapshot.connectionState
    val telemetryIssue = snapshot.telemetryIssue()
    val status = when {
        telemetryIssue != null -> telemetryIssue
        snapshot.connected && info != null && state != ConnectionState.PARSE_ERROR ->
            stringResource(R.string.dashboard_live)
        !snapshot.status.isNullOrEmpty() -> snapshot.status
        info != null -> stringResource(R.string.dashboard_live)
        else -> stringResource(R.string.dashboard_waiting_data)
    }
    val statusTone = when {
        telemetryIssue != null -> BadgeTone.Alert
        snapshot.connected && info != null && state != ConnectionState.PARSE_ERROR -> BadgeTone.Positive
        state in dashboardConnectingStates -> BadgeTone.Accent
        state != ConnectionState.DISCONNECTED && !snapshot.connected -> BadgeTone.Alert
        state == ConnectionState.PARSE_ERROR -> BadgeTone.Alert
        info != null -> BadgeTone.Positive
        else -> BadgeTone.Neutral
    }

    val layoutDirection = LocalLayoutDirection.current
    val safeDrawing = WindowInsets.safeDrawing.asPaddingValues()
    val cutout = WindowInsets.displayCutout.asPaddingValues()
    val startInset = maxOf(
        safeDrawing.calculateStartPadding(layoutDirection),
        cutout.calculateStartPadding(layoutDirection)
    )
    val endInset = maxOf(
        safeDrawing.calculateEndPadding(layoutDirection),
        cutout.calculateEndPadding(layoutDirection)
    )
    val horizontalPad = maxOf(startInset, endInset) + 12.dp
    val topPad = safeDrawing.calculateTopPadding() + 6.dp
    val bottomPad = maxOf(safeDrawing.calculateBottomPadding(), 10.dp)

    DashboardTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(
                Modifier.fillMaxSize().padding(
                    start = horizontalPad, top = topPad, end = horizontalPad, bottom = bottomPad
                )
            ) {
                val fontScale = LocalDensity.current.fontScale
                val compact = maxWidth < 620.dp || maxHeight < 270.dp || maxWidth <= maxHeight || fontScale > 1.3f
                if (compact) {
                    val heightScale = fontScale.coerceAtLeast(1f)
                    Column(
                        modifier = Modifier.align(Alignment.TopCenter)
                            .widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DashboardHeader(snapshot, status, statusTone, onBack, compact = true)
                        DashboardPrimaryColumn(info, Modifier.fillMaxWidth().height(225.dp * heightScale))
                        DashboardElectricalColumn(info, Modifier.fillMaxWidth().height(270.dp * heightScale))
                        DashboardSafetyPanel(info, Modifier.fillMaxWidth().heightIn(min = 100.dp))
                        DashboardCellsPanel(info, voltages, Modifier.fillMaxWidth().height(156.dp * heightScale))
                        DashboardTemperaturePanel(info, Modifier.fillMaxWidth().height(104.dp * heightScale))
                    }
                } else {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DashboardHeader(snapshot, status, statusTone, onBack, compact = false)
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DashboardPrimaryColumn(info, Modifier.weight(1.04f).fillMaxHeight())
                            DashboardElectricalColumn(info, Modifier.weight(0.96f).fillMaxHeight())
                            DashboardHealthColumn(info, voltages, Modifier.weight(1.22f).fillMaxHeight())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardHeader(
    snapshot: BmsUiState,
    status: String,
    statusTone: BadgeTone,
    onBack: () -> Unit,
    compact: Boolean
) {
    val context = LocalContext.current
    val info = snapshot.basicInfo
    val deviceName = snapshot.deviceName?.takeIf { it.isNotBlank() }
    val deviceAddress = snapshot.deviceAddress?.takeIf { it.isNotBlank() }
    val hostStatus = rememberHostTimeAndBattery(context)

    val identity: @Composable () -> Unit = {
        if (deviceName != null) {
            Text(
                text = deviceName.displayText(),
                style = MaterialTheme.typography.titleMedium.tabular,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp)
            )
        }
        if (deviceAddress != null) {
            Text(
                text = deviceAddress.displayText(),
                style = MaterialTheme.typography.labelMedium.tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    val readings: @Composable () -> Unit = {
        if (info != null) {
            val chargeStatus = when {
                info.current >= 0.05f -> R.string.charge_charging
                info.current <= -0.05f -> R.string.charge_discharging
                else -> R.string.charge_idle
            }
            val estimate = context.chargeEstimateOrNull(info)
            val chargeLabel = if (estimate != null) {
                "${stringResource(chargeStatus)}  $estimate"
            } else {
                stringResource(chargeStatus)
            }
            val chargeTone = when (chargeStatus) {
                R.string.charge_charging -> BadgeTone.Positive
                R.string.charge_discharging -> BadgeTone.Accent
                else -> BadgeTone.Neutral
            }
            StatusBadge(text = chargeLabel, tone = chargeTone)
        }

        val (background, foreground) = statusTone.colors()
        Surface(shape = CircleShape, color = background, contentColor = foreground) {
            LiveStatus(
                text = status,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                color = foreground
            )
        }
        Text(
            text = hostStatus,
            style = MaterialTheme.typography.labelMedium.tabular,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
            maxLines = 1
        )
    }

    if (compact) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppBarAction(R.drawable.ic_arrow_back_24, R.string.action_back, onBack)
                Column(Modifier.weight(1f)) { identity() }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) { readings() }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppBarAction(R.drawable.ic_arrow_back_24, R.string.action_back, onBack)
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) { identity() }
            readings()
        }
    }
}

@Composable
private fun DashboardPrimaryColumn(info: JbdBasicInfo?, modifier: Modifier = Modifier) {
    val typography = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val subCardColor = lerp(colors.primaryContainer, colors.surface, 0.28f)
    val placeholder = stringResource(R.string.placeholder_value)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.state_of_charge),
                color = colors.onPrimaryContainer,
                style = typography.titleMedium
            )
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center
            ) {
                BasicText(
                    text = if (info == null) stringResource(R.string.placeholder_percent)
                    else stringResource(R.string.format_value_percent, info.soc),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    style = typography.displayLarge.tabular.copy(
                        color = colors.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = TextUnit.Unspecified
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = textSizeResource(R.dimen.dashboard_primary_value_min_size),
                        maxFontSize = textSizeResource(R.dimen.dashboard_primary_value_size),
                        stepSize = 2.sp
                    )
                )
                if (info != null) {
                    TelemetryProgress(
                        fraction = info.soc / 100f,
                        color = colors.primary,
                        track = colorResource(R.color.telemetry_track),
                        modifier = Modifier.padding(top = 8.dp).clearAndSetSemantics {},
                        thickness = 12.dp
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DashboardSubMetric(
                        label = stringResource(R.string.param_remaining_capacity),
                        value = info?.let { stringResource(R.string.format_value_capacity_2, it.remainingAh) } ?: placeholder,
                        containerColor = subCardColor,
                        contentColor = colors.onPrimaryContainer,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    DashboardSubMetric(
                        label = stringResource(R.string.label_nominal_capacity),
                        value = info?.let { stringResource(R.string.format_value_capacity_2, it.learnedOrNominalAh) } ?: placeholder,
                        containerColor = subCardColor,
                        contentColor = colors.onPrimaryContainer,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                DashboardSubMetric(
                    label = stringResource(R.string.metric_cycles),
                    value = info?.let { stringResource(R.string.format_value_integer, it.cycleCount) } ?: placeholder,
                    containerColor = subCardColor,
                    contentColor = colors.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                    horizontal = true
                )
            }
        }
    }
}

@Composable
private fun DashboardElectricalColumn(info: JbdBasicInfo?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DashboardMetric(
            value = if (info == null) stringResource(R.string.placeholder_voltage)
            else stringResource(R.string.format_value_voltage_2, info.totalVoltage),
            label = stringResource(R.string.metric_voltage),
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        DashboardMetric(
            value = if (info == null) stringResource(R.string.placeholder_current)
            else stringResource(R.string.format_value_current_2, info.current),
            label = stringResource(R.string.metric_current),
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        DashboardMetric(
            value = if (info == null) stringResource(R.string.placeholder_power)
            else stringResource(R.string.format_value_power_1, info.totalVoltage * info.current),
            label = stringResource(R.string.metric_power),
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
    }
}

@Composable
private fun DashboardHealthColumn(
    info: JbdBasicInfo?,
    voltages: JbdCellVoltages?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DashboardCellsPanel(
            info = info,
            voltages = voltages,
            modifier = Modifier.weight(1.38f).fillMaxWidth()
        )
        DashboardTemperaturePanel(
            info = info,
            modifier = Modifier.weight(0.92f).fillMaxWidth()
        )
        DashboardSafetyPanel(
            info = info,
            modifier = Modifier.weight(0.78f).fillMaxWidth()
        )
    }
}

@Composable
private fun DashboardCellsPanel(
    info: JbdBasicInfo?,
    voltages: JbdCellVoltages?,
    modifier: Modifier = Modifier
) {
    val placeholder = stringResource(R.string.placeholder_value)
    val cellCountBadge = info?.cellCount?.takeIf { it > 0 }?.let {
        stringResource(R.string.dashboard_cells_count, it)
    }
    DashboardSidePanel(
        title = R.string.cell_voltages_title,
        badge = cellCountBadge,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DashboardMiniTile(
                    label = stringResource(R.string.cell_delta_voltage),
                    value = voltages?.let { stringResource(R.string.format_value_voltage_3, it.delta) } ?: placeholder,
                    tone = if (voltages != null) BadgeTone.Accent else BadgeTone.Neutral,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                DashboardMiniTile(
                    label = stringResource(R.string.cell_average_voltage),
                    value = voltages?.let { stringResource(R.string.format_value_voltage_3, it.average) } ?: placeholder,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DashboardMiniTile(
                    label = stringResource(R.string.cell_max_voltage),
                    value = voltages?.let { stringResource(R.string.format_value_voltage_3, it.max) } ?: placeholder,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                DashboardMiniTile(
                    label = stringResource(R.string.cell_min_voltage),
                    value = voltages?.let { stringResource(R.string.format_value_voltage_3, it.min) } ?: placeholder,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun DashboardTemperaturePanel(
    info: JbdBasicInfo?,
    modifier: Modifier = Modifier
) {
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

    val placeholder = stringResource(R.string.placeholder_value)
    val readings = info?.temperaturesC?.map { AppSettings.displayTemperature(context, it) }.orEmpty()
    val mosValue = readings.firstOrNull()?.let {
        stringResource(R.string.temperature_value, it, unitLabel)
    } ?: placeholder
    val batteryProbes = if (readings.size > 1) readings.drop(1) else emptyList()
    val batteryValue = when {
        batteryProbes.isEmpty() -> placeholder
        batteryProbes.size == 1 -> stringResource(R.string.temperature_value, batteryProbes.first(), unitLabel)
        else -> {
            val minTemp = batteryProbes.min()
            val maxTemp = batteryProbes.max()
            if (maxTemp - minTemp < 0.05f) {
                stringResource(R.string.temperature_value, maxTemp, unitLabel)
            } else {
                stringResource(R.string.dashboard_temp_range, minTemp, maxTemp, unitLabel)
            }
        }
    }
    val deltaValue = if (readings.size > 1) {
        stringResource(R.string.temperature_value, readings.max() - readings.min(), unitLabel)
    } else placeholder

    DashboardSidePanel(
        title = R.string.metric_temperature,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DashboardMiniTile(
                label = stringResource(R.string.dashboard_temp_mos),
                value = mosValue,
                tone = if (readings.isNotEmpty()) BadgeTone.Positive else BadgeTone.Neutral,
                modifier = Modifier.weight(0.95f).fillMaxHeight()
            )
            DashboardMiniTile(
                label = stringResource(R.string.dashboard_temp_battery),
                value = batteryValue,
                modifier = Modifier.weight(1.35f).fillMaxHeight()
            )
            DashboardMiniTile(
                label = stringResource(R.string.dashboard_temp_delta),
                value = deltaValue,
                tone = if (readings.size > 1) BadgeTone.Accent else BadgeTone.Neutral,
                modifier = Modifier.weight(0.95f).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun DashboardSafetyPanel(
    info: JbdBasicInfo?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val placeholder = stringResource(R.string.placeholder_value)
    val protectionReasons = info?.let { context.activeProtectionLabels(it) }.orEmpty()
    val protectionActive = info != null && info.protectionState != 0
    val hasUnknownProtection = info != null && info.protectionState.countOneBits() > protectionReasons.size
    val balancing = info?.balanceStates?.any { it } == true

    val containerColor = if (protectionActive) colors.errorContainer else colors.surfaceContainer
    val contentColor = if (protectionActive) colors.onErrorContainer else colors.onSurface

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(if (protectionActive) R.string.protection_active else R.string.metric_status),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (protectionActive) colors.onErrorContainer else colors.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DashboardMosBadge(R.string.label_charge, info?.chargeEnabled)
                    DashboardMosBadge(R.string.label_discharge, info?.dischargeEnabled)
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(
                    text = info?.let { context.balanceSummary(it) } ?: placeholder,
                    tone = if (balancing) BadgeTone.Accent else BadgeTone.Neutral,
                    compact = true
                )
                when {
                    info == null -> StatusBadge(placeholder, compact = true)
                    !protectionActive -> StatusBadge(
                        text = stringResource(R.string.protection_none),
                        tone = BadgeTone.Positive,
                        compact = true
                    )
                    protectionReasons.isEmpty() -> StatusBadge(
                        text = stringResource(R.string.protection_active),
                        tone = BadgeTone.Alert,
                        compact = true
                    )
                    else -> {
                        protectionReasons.forEach { reason ->
                            StatusBadge(text = reason, tone = BadgeTone.Alert, compact = true)
                        }
                        if (hasUnknownProtection) {
                            StatusBadge(
                                text = stringResource(R.string.protection_additional_unknown),
                                tone = BadgeTone.Alert,
                                compact = true
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardMosBadge(@StringRes label: Int, enabled: Boolean?) {
    val context = LocalContext.current
    val state = enabled?.let(context::onOff) ?: stringResource(R.string.placeholder_value)
    StatusBadge(
        text = stringResource(R.string.format_mos_badge, stringResource(label), state),
        tone = if (enabled == true) BadgeTone.Positive else BadgeTone.Neutral,
        compact = true
    )
}

@Composable
private fun DashboardSidePanel(
    @StringRes title: Int,
    modifier: Modifier = Modifier,
    badge: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (badge != null) {
                    StatusBadge(text = badge, tone = BadgeTone.Neutral, compact = true)
                }
            }
            content()
        }
    }
}

@Composable
private fun DashboardMiniTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    tone: BadgeTone = BadgeTone.Neutral
) {
    val (background, foreground) = tone.colors()
    val typography = MaterialTheme.typography
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.small,
        color = background,
        contentColor = foreground
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 9.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = typography.labelSmall.copy(lineHeight = TextUnit.Unspecified),
                color = foreground.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            BasicText(
                text = value.displayText(),
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                style = typography.titleMedium.tabular.copy(
                    color = foreground,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = TextUnit.Unspecified
                ),
                maxLines = 1,
                overflow = TextOverflow.Clip,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = textSizeResource(R.dimen.dashboard_mini_value_min_size),
                    maxFontSize = textSizeResource(R.dimen.dashboard_mini_value_size),
                    stepSize = 1.sp
                )
            )
        }
    }
}

@Composable
private fun DashboardSubMetric(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    horizontal: Boolean = false
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        contentColor = contentColor
    ) {
        if (horizontal) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor.copy(alpha = 0.86f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value.displayText(),
                    style = MaterialTheme.typography.titleSmall.tabular,
                    color = contentColor,
                    maxLines = 1
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.86f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value.displayText(),
                    style = MaterialTheme.typography.titleSmall.tabular,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DashboardMetric(
    value: String,
    label: String,
    modifier: Modifier
) {
    val typography = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                color = colors.onSurfaceVariant,
                style = typography.labelLarge
            )
            BasicText(
                text = value,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                style = typography.displayMedium.tabular.copy(
                    color = colors.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = TextUnit.Unspecified
                ),
                maxLines = 1,
                // Clip makes auto-sizing account for height as well as width.
                overflow = TextOverflow.Clip,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = textSizeResource(R.dimen.dashboard_metric_value_min_size),
                    maxFontSize = textSizeResource(R.dimen.dashboard_metric_value_size),
                    stepSize = 2.sp
                )
            )
        }
    }
}

@Composable
private fun rememberHostTimeAndBattery(context: Context): String {
    var currentTime by remember(context) { mutableStateOf(formatHostTime(context)) }
    var batteryPercent by remember(context) { mutableStateOf(readHostBatteryPercent(context, null)) }

    DisposableEffect(context) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                currentTime = formatHostTime(context)
                if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                    batteryPercent = readHostBatteryPercent(context, intent)
                }
            }
        }
        val stickyBattery = context.registerReceiver(receiver, filter)
        currentTime = formatHostTime(context)
        batteryPercent = readHostBatteryPercent(context, stickyBattery)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    return if (batteryPercent != null) {
        stringResource(R.string.dashboard_host_time_battery, currentTime, batteryPercent!!)
    } else {
        currentTime
    }
}

private fun formatHostTime(context: Context): String =
    DateFormat.getTimeFormat(context).format(Date())

private fun readHostBatteryPercent(context: Context, batteryIntent: Intent?): Int? {
    if (batteryIntent != null) {
        val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) {
            return (level * 100) / scale
        }
    }
    val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val capacity = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    return capacity.takeIf { it in 0..100 }
}

@Composable
private fun textSizeResource(@DimenRes id: Int) = with(LocalDensity.current) {
    dimensionResource(id).toSp()
}
