package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorAlphaBorder = StudioBorder.copy(alpha = 0.65f)

private val PrismDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = AmberOnPrimary,
    primaryContainer = AmberContainer,
    onPrimaryContainer = AmberOnContainer,
    secondary = TealSecondary,
    onSecondary = TealOnSecondary,
    secondaryContainer = TealContainer,
    onSecondaryContainer = TealOnContainer,
    tertiary = CoralTertiary,
    onTertiary = CoralOnTertiary,
    tertiaryContainer = CoralContainer,
    onTertiaryContainer = CoralOnContainer,
    background = ObsidianBackground,
    onBackground = IvoryText,
    surface = CharcoalSurface,
    onSurface = IvoryText,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHighlight,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = ColorAlphaBorder,
    error = ErrorRed,
    onError = OnErrorRed,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

val PrismShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PrismEditTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PrismDarkColorScheme,
        typography = AppTypography,
        shapes = PrismShapes,
        content = content
    )
}
