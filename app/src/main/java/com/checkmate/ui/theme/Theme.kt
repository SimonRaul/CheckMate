package com.checkmate.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.dp

private val LightScheme = lightColorScheme(
    primary = CheckGreenLight,
    onPrimary = OnCheckGreenLight,
    primaryContainer = CheckGreenContainerLight,
    onPrimaryContainer = OnCheckGreenContainerLight,
    secondary = InkMutedLight,
    onSecondary = PaperLight,
    secondaryContainer = CheckGreenContainerLight,
    onSecondaryContainer = OnCheckGreenContainerLight,
    tertiary = OwedLight,
    tertiaryContainer = OwedContainerLight,
    onTertiaryContainer = OnOwedContainerLight,
    background = DeskLight,
    onBackground = InkLight,
    surface = PaperLight,
    onSurface = InkLight,
    surfaceVariant = DeskLight,
    onSurfaceVariant = InkMutedLight,
    surfaceContainerLowest = PaperLight,
    surfaceContainerLow = PaperLight,
    surfaceContainer = PaperLight,
    surfaceContainerHigh = PaperLight,
    surfaceContainerHighest = DeskLight,
    outline = OutlineLight,
    outlineVariant = RuleLight,
    error = ErrorLight,
)

private val DarkScheme = darkColorScheme(
    primary = CheckGreenDark,
    onPrimary = OnCheckGreenDark,
    primaryContainer = CheckGreenContainerDark,
    onPrimaryContainer = OnCheckGreenContainerDark,
    secondary = InkMutedDark,
    onSecondary = PaperDark,
    secondaryContainer = CheckGreenContainerDark,
    onSecondaryContainer = OnCheckGreenContainerDark,
    tertiary = OwedDark,
    tertiaryContainer = OwedContainerDark,
    onTertiaryContainer = OnOwedContainerDark,
    background = DeskDark,
    onBackground = InkDark,
    surface = PaperDark,
    onSurface = InkDark,
    surfaceVariant = DeskDark,
    onSurfaceVariant = InkMutedDark,
    surfaceContainerLowest = DeskDark,
    surfaceContainerLow = PaperDark,
    surfaceContainer = PaperDark,
    surfaceContainerHigh = PaperDark,
    surfaceContainerHighest = RuleDark,
    outline = OutlineDark,
    outlineVariant = RuleDark,
    error = ErrorDark,
)

private val CheckMateShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * CheckMate theme: the "guest check" palette in light and dark, a type scale with
 * size-specific tracking, and monospaced money ([MoneyType]).
 * Brand roles live in [CheckMateTheme.colors].
 */
@Composable
fun CheckMateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalCheckMateColors provides if (darkTheme) DarkCheckMateColors else LightCheckMateColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = CheckMateTypography,
            shapes = CheckMateShapes,
            content = content,
        )
    }
}

object CheckMateTheme {
    val colors: CheckMateColors
        @Composable @ReadOnlyComposable get() = LocalCheckMateColors.current
}
