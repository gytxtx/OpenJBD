package com.gytxtx.openjbd

import androidx.annotation.DimenRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gytxtx.openjbd.data.BmsUiState

@Composable
internal fun DashboardScreen(snapshot: BmsUiState, onBack: () -> Unit) {
    val info = snapshot.basicInfo
    val status = when {
        info != null -> stringResource(R.string.dashboard_live)
        !snapshot.status.isNullOrEmpty() -> snapshot.status
        else -> stringResource(R.string.dashboard_waiting_data)
    }

    DashboardTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.safeDrawingPadding()
                    .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DashboardHeader(status, info != null, onBack)
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DashboardMetric(
                        value = if (info == null) stringResource(R.string.placeholder_percent)
                            else stringResource(R.string.format_value_percent, info.soc),
                        label = stringResource(R.string.state_of_charge),
                        modifier = Modifier.weight(1.18f).fillMaxHeight(),
                        primary = true,
                        charge = info?.soc
                    )
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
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
            }
        }
    }
}

@Composable
private fun DashboardHeader(status: String, live: Boolean, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) {
            AppBarAction(R.drawable.ic_arrow_back_24, R.string.action_back, onBack)
        }
        val tone = if (live) BadgeTone.Positive else BadgeTone.Neutral
        val (background, foreground) = tone.colors()
        Surface(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
            shape = CircleShape,
            color = background,
            contentColor = foreground
        ) {
            LiveStatus(status, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = foreground)
        }
    }
}

@Composable
private fun DashboardMetric(
    value: String,
    label: String,
    modifier: Modifier,
    primary: Boolean = false,
    charge: Int? = null
) {
    val typography = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val minSize = if (primary) R.dimen.dashboard_primary_value_min_size else R.dimen.dashboard_metric_value_min_size
    val maxSize = if (primary) R.dimen.dashboard_primary_value_size else R.dimen.dashboard_metric_value_size

    Surface(
        modifier = modifier,
        shape = if (primary) RoundedCornerShape(24.dp) else MaterialTheme.shapes.medium,
        color = if (primary) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (primary) colors.onPrimaryContainer else colors.onSurface
    ) {
        Column(
            modifier = Modifier.padding(horizontal = if (primary) 24.dp else 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                color = if (primary) colors.onPrimaryContainer else colors.onSurfaceVariant,
                style = if (primary) typography.titleMedium else typography.labelLarge
            )
            BasicText(
                text = value,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                style = (if (primary) typography.displayLarge else typography.displayMedium).tabular.copy(
                    color = if (primary) colors.onPrimaryContainer else colors.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = TextUnit.Unspecified
                ),
                maxLines = 1,
                // Clip makes auto-sizing account for height as well as width.
                overflow = TextOverflow.Clip,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = textSizeResource(minSize),
                    maxFontSize = textSizeResource(maxSize),
                    stepSize = 2.sp
                )
            )
            if (charge != null) {
                TelemetryProgress(
                    fraction = charge / 100f,
                    color = colors.primary,
                    track = colorResource(R.color.telemetry_track),
                    modifier = Modifier.padding(top = 12.dp).clearAndSetSemantics {},
                    thickness = 14.dp
                )
            }
        }
    }
}

@Composable
private fun textSizeResource(@DimenRes id: Int) = with(LocalDensity.current) {
    dimensionResource(id).toSp()
}
