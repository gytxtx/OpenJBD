package com.gytxtx.openjbd

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gytxtx.openjbd.data.BmsUiState

internal val PageGutter = 20.dp
internal val SegmentGap = 3.dp

private val displaySeparators = Regex("[\u00b7\u0387\u2022\u2027\u2219\u22c5\u30fb\uff65]")

internal fun String.displayText(): String = replace(displaySeparators, " ")

/** Content column for a container of [width]: tablets split the page into panels. */
internal fun contentColumns(width: Dp): Int = when {
    width >= 1180.dp -> 3
    width >= 840.dp -> 2
    else -> 1
}

/** Readable page measure for a container of [width]; the cap never exceeds what is available. */
internal fun pageMeasure(width: Dp): Dp = when {
    width >= 1180.dp -> 1180.dp
    width >= 840.dp -> 900.dp
    else -> width.coerceAtMost(720.dp)
}

/** Column count for cards that hold [minimum] per column inside a [width] container. */
internal fun columnsFor(width: Dp, count: Int, minimum: Dp): Int =
    (count downTo 1).firstOrNull { width >= minimum * it } ?: 1

internal fun Modifier.pageWidth(maxWidth: Dp? = 720.dp): Modifier =
    wrapContentWidth().then(if (maxWidth == null) Modifier else Modifier.widthIn(max = maxWidth)).fillMaxWidth()

/** Pages wide enough to keep a side anchor rail without starving the content column. */
internal fun sideRailUsable(width: Dp): Boolean = width >= 1000.dp

/** Viewport-aware variant of [pageWidth] for pages that have no constraints of their own. */
@Composable
internal fun Modifier.viewportPageWidth(): Modifier =
    pageWidth(pageMeasure(LocalConfiguration.current.screenWidthDp.dp))

/** Distributes sections across [columns] so each column receives a contiguous, balanced run. */
internal fun <T> distributeSections(sections: List<T>, columns: Int): List<List<T>> {
    if (columns <= 1) return listOf(sections)
    val runs = minOf(columns, sections.size)
    val base = sections.size / runs
    val wider = sections.size % runs
    var from = 0
    return (0 until runs).map { index ->
        val size = base + if (index < wider) 1 else 0
        sections.subList(from, from + size).also { from += size }
    }
}

/** Single scrolling row of equal-width panels, or one stacked column when [columns] is 1. */
@Composable
internal fun ResponsivePanels(
    columns: Int,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(12.dp),
    panels: List<@Composable () -> Unit>
) {
    if (columns <= 1) {
        Column(modifier.fillMaxWidth().wrapContentHeight(), verticalArrangement = verticalArrangement) {
            panels.forEach { it() }
        }
        return
    }
    // No intrinsic height here: panels hold BoxWithConstraints, which cannot answer intrinsic queries.
    Row(modifier.fillMaxWidth(), horizontalArrangement = horizontalArrangement) {
        repeat(columns) { index ->
            Column(
                Modifier.weight(1f).wrapContentHeight(),
                verticalArrangement = verticalArrangement
            ) { panels.getOrNull(index)?.invoke() }
        }
    }
}

@Composable
internal fun EmptyPageContent(
    @DrawableRes icon: Int,
    @StringRes title: Int,
    @StringRes subtitle: Int,
    modifier: Modifier = Modifier,
    tone: BadgeTone = BadgeTone.Neutral,
    action: @Composable () -> Unit = {}
) {
    val (container, foreground) = tone.colors()
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.large, cardSurfaceColor()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconTile(icon, Modifier.size(56.dp), container, foreground, CircleShape)
            Text(
                stringResource(title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Text(
                stringResource(subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            action()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageAppBar(
    @StringRes title: Int,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = {
            Text(
                stringResource(title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

@Composable
internal fun AppBarAction(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(dimensionResource(R.dimen.touch_target_min))
    ) {
        Icon(painterResource(icon), contentDescription = stringResource(label))
    }
}

@Composable
internal fun ListSectionHeading(
    @StringRes title: Int,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Text(
        stringResource(title),
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = color
    )
}

@Composable
internal fun ReadoutRow(
    label: String,
    value: String,
    stacked: Boolean
) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        val singleColumn = stacked || '\n' in value || maxWidth < 248.dp * fontScale
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = if (singleColumn) 1 else 2,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                value.displayText(),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium.tabular,
                fontWeight = FontWeight.SemiBold,
                textAlign = if (singleColumn) TextAlign.Start else TextAlign.End
            )
        }
    }
}

@Composable
internal fun SegmentSurface(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shapes = MaterialTheme.shapes
    val outer = shapes.large.topStart
    val inner = shapes.extraSmall.topStart
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(top, top, bottom, bottom),
        color = cardSurfaceColor(),
        content = content
    )
}

@Composable
internal fun GroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.large, cardSurfaceColor()) {
        Column(content = content)
    }
}

@Composable
internal fun InsetDivider(start: Dp = 16.dp, end: Dp = 16.dp) {
    HorizontalDivider(Modifier.padding(start = start, end = end))
}

@Composable
internal fun ListGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SegmentGap), content = content)
}

@Composable
internal fun ListDetailRow(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val supportingContent: (@Composable () -> Unit)? = if (subtitle != null) {
        { Text(subtitle.displayText(), style = MaterialTheme.typography.bodyMedium.tabular) }
    } else null
    ListItem(
        headlineContent = { Text(title.displayText(), style = MaterialTheme.typography.titleMedium.tabular) },
        modifier = Modifier.fillMaxWidth().then(modifier)
            .heightIn(min = dimensionResource(R.dimen.touch_target_min)),
        supportingContent = supportingContent,
        leadingContent = { IconTile(icon, Modifier.size(40.dp), shape = CircleShape) },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@Composable
internal fun IconTile(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    shape: Shape = MaterialTheme.shapes.medium,
    iconSize: Dp = 24.dp
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = shape
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
internal fun RowChevron() {
    Icon(painterResource(R.drawable.ic_chevron_right_24), contentDescription = null)
}
internal enum class BadgeTone {
    Neutral, Accent, Positive, Alert;

    @Composable
    fun colors(): Pair<Color, Color> {
        val scheme = MaterialTheme.colorScheme
        return when (this) {
            Neutral -> scheme.surfaceContainerHigh to scheme.onSurfaceVariant
            Accent -> scheme.primaryContainer to scheme.onPrimaryContainer
            Positive -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            Alert -> scheme.errorContainer to scheme.onErrorContainer
        }
    }
}

@Composable
internal fun StatusBadge(
    text: String,
    tone: BadgeTone = BadgeTone.Neutral,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val (container, content) = tone.colors()
    Surface(modifier, shape = CircleShape, color = container, contentColor = content) {
        Text(
            text.displayText(),
            modifier = if (compact) Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                else Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium).tabular,
            maxLines = if (compact) 1 else Int.MAX_VALUE,
            overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip
        )
    }
}

@Composable
internal fun LiveStatus(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Text(
        text.displayText(),
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = color,
        style = MaterialTheme.typography.bodyMedium.tabular
    )
}

@Composable
internal fun TelemetryProgress(
    fraction: Float,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
    thickness: Dp = 12.dp
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = OpenJbdMotion.readings,
        label = "Telemetry progress"
    )
    LinearProgressIndicator(
        progress = { animated.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(thickness).clip(CircleShape),
        color = color,
        trackColor = track,
        gapSize = if (thickness >= 8.dp) 4.dp else 2.dp,
        drawStopIndicator = {}
    )
}

@Composable
internal fun SignalIllustration(@DrawableRes icon: Int, size: Dp) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val side = this.size.minDimension
            val ring = lerp(colors.primaryContainer, colors.primary, 0.25f)
            drawCircle(colors.primaryContainer, radius = side * 0.34f)
            drawCircle(ring, radius = side * 0.40f, style = Stroke(1.5.dp.toPx()))
            drawCircle(ring, radius = side * 0.48f, style = Stroke(1.dp.toPx()))
        }
        IconTile(icon, Modifier.size(size * 0.5f), colors.primaryContainer, colors.onPrimaryContainer, CircleShape, size * 0.24f)
    }
}

@Composable
internal fun BmsUiState.telemetryIssue(): String? = when {
    basicInfoStale && cellVoltagesStale -> stringResource(R.string.status_all_readings_stale)
    basicInfoStale -> stringResource(R.string.status_basic_readings_stale)
    cellVoltagesStale -> stringResource(R.string.status_cell_readings_stale)
    else -> null
}
