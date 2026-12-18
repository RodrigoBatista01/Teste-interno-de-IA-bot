package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RedWhiteLightScheme = lightColorScheme(
    primary = RedPrimary,
    onPrimary = PureWhite,
    primaryContainer = RedSoftContainer,
    onPrimaryContainer = RedSoftOnContainer,
    secondary = RedPrimaryDark,
    onSecondary = PureWhite,
    secondaryContainer = RedBlushBg,
    onSecondaryContainer = RedSoftOnContainer,
    background = PureWhite,
    onBackground = InkPrimary,
    surface = PureWhite,
    onSurface = InkPrimary,
    surfaceVariant = SoftCardSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLow = SoftSnowBg,
    surfaceContainer = SoftCardSurface,
    surfaceContainerHigh = SoftCardElevated,
    outline = NeutralOutline,
    outlineVariant = HairlineBorder,
    error = RedPrimaryDark,
    onError = PureWhite,
    errorContainer = RedSoftContainer,
    onErrorContainer = RedSoftOnContainer
)

private val RedDarkScheme = darkColorScheme(
    primary = DarkRedAccent,
    onPrimary = PureWhite,
    primaryContainer = DarkRedContainer,
    onPrimaryContainer = RedSoftContainer,
    secondary = RedPrimary,
    onSecondary = PureWhite,
    background = DarkCanvas,
    onBackground = DarkInkLight,
    surface = DarkSurface,
    onSurface = DarkInkLight,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkInkMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkRedAccent,
    onError = PureWhite,
    errorContainer = DarkRedContainer,
    onErrorContainer = RedSoftContainer
)

val DocMindShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DocMindTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) RedDarkScheme else RedWhiteLightScheme,
        typography = Typography,
        shapes = DocMindShapes,
        content = content
    )
}
