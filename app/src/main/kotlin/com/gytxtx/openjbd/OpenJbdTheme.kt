package com.gytxtx.openjbd

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val TextStyle.tabular: TextStyle
    get() = copy(fontFeatureSettings = "tnum")

private val baseTypography = Typography()
private val openJbdTypography = baseTypography.copy(
    displayLarge = baseTypography.displayLarge.copy(
        fontSize = 64.sp, lineHeight = 68.sp, letterSpacing = (-1.5).sp, fontWeight = FontWeight.Bold
    ).tabular,
    displayMedium = baseTypography.displayMedium.copy(fontWeight = FontWeight.Bold).tabular,
    headlineLarge = baseTypography.headlineLarge.copy(fontWeight = FontWeight.Bold),
    headlineSmall = baseTypography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = baseTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = baseTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = baseTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold).tabular
)
private val openJbdShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
internal fun cardSurfaceColor() = with(MaterialTheme.colorScheme) {
    if (isSystemInDarkTheme()) surfaceContainerLow else surfaceContainerLowest
}

internal object OpenJbdMotion {
    val fadeIn = spring<Float>(stiffness = Spring.StiffnessMediumLow)
    val fadeOut = spring<Float>(stiffness = Spring.StiffnessMedium)
    val placement = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val resize = spring<IntSize>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val readings = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
        visibilityThreshold = 0.002f
    )
}

@Composable
internal fun OpenJbdTheme(content: @Composable () -> Unit) {
    // The Activity's configuration resolves both the theme preference and night resources.
    val schemeSurface = colorResource(R.color.surface)
    val schemeOnSurface = colorResource(R.color.on_surface)
    val baseScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    val colorScheme = baseScheme.copy(
        primary = colorResource(R.color.primary),
        onPrimary = colorResource(R.color.on_primary),
        primaryContainer = colorResource(R.color.primary_container),
        onPrimaryContainer = colorResource(R.color.on_primary_container),
        secondary = colorResource(R.color.secondary),
        onSecondary = colorResource(R.color.on_secondary),
        secondaryContainer = colorResource(R.color.secondary_container),
        onSecondaryContainer = colorResource(R.color.on_secondary_container),
        tertiary = colorResource(R.color.tertiary),
        onTertiary = colorResource(R.color.on_tertiary),
        tertiaryContainer = colorResource(R.color.tertiary_container),
        onTertiaryContainer = colorResource(R.color.on_tertiary_container),
        error = colorResource(R.color.error),
        onError = colorResource(R.color.on_error),
        errorContainer = colorResource(R.color.error_container),
        onErrorContainer = colorResource(R.color.on_error_container),
        surface = schemeSurface,
        onSurface = schemeOnSurface,
        surfaceVariant = colorResource(R.color.surface_variant),
        onSurfaceVariant = colorResource(R.color.on_surface_variant),
        surfaceDim = colorResource(R.color.surface_dim),
        surfaceBright = colorResource(R.color.surface_bright),
        surfaceContainerLowest = colorResource(R.color.surface_container_lowest),
        surfaceContainerLow = colorResource(R.color.surface_container_low),
        surfaceContainer = colorResource(R.color.surface_container),
        surfaceContainerHigh = colorResource(R.color.surface_container_high),
        surfaceContainerHighest = colorResource(R.color.surface_container_highest),
        outline = colorResource(R.color.outline),
        outlineVariant = colorResource(R.color.outline_variant),
        inverseSurface = colorResource(R.color.inverse_surface),
        inverseOnSurface = colorResource(R.color.inverse_on_surface),
        inversePrimary = colorResource(R.color.inverse_primary),
        scrim = colorResource(R.color.scrim),
        background = schemeSurface,
        onBackground = schemeOnSurface,
        surfaceTint = colorResource(R.color.primary)
    )
    OpenJbdMaterialTheme(colorScheme, content)
}

@Composable
internal fun DashboardTheme(content: @Composable () -> Unit) {
    OpenJbdMaterialTheme(
        darkColorScheme(
            surface = colorResource(R.color.dashboard_background),
            onSurface = colorResource(R.color.dashboard_on_surface),
            onSurfaceVariant = colorResource(R.color.dashboard_on_surface_variant),
            surfaceContainer = colorResource(R.color.dashboard_panel),
            surfaceContainerHigh = colorResource(R.color.dashboard_panel_high),
            outline = colorResource(R.color.dashboard_outline),
            primary = colorResource(R.color.telemetry_accent),
            onPrimary = colorResource(R.color.on_telemetry_accent),
            primaryContainer = colorResource(R.color.telemetry_container),
            onPrimaryContainer = colorResource(R.color.on_telemetry_container),
            tertiaryContainer = colorResource(R.color.dashboard_live_container),
            onTertiaryContainer = colorResource(R.color.dashboard_on_live_container),
            errorContainer = colorResource(R.color.dashboard_error_container),
            onErrorContainer = colorResource(R.color.dashboard_on_error_container)
        ),
        content
    )
}

@Composable
private fun OpenJbdMaterialTheme(colorScheme: ColorScheme, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colorScheme,
        typography = openJbdTypography,
        shapes = openJbdShapes,
        content = content
    )
}
