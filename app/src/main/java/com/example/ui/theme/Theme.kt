package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val EditorialLightColorScheme = lightColorScheme(
    primary = ForestInkPrimary,
    onPrimary = ForestInkOnPrimary,
    primaryContainer = ForestWashContainer,
    onPrimaryContainer = ForestInkDeep,
    secondary = VermilionAccent,
    onSecondary = VermilionOnAccent,
    secondaryContainer = VermilionSoftContainer,
    onSecondaryContainer = VermilionAccent,
    tertiary = WarmAmberHighlight,
    onTertiary = CharcoalInkText,
    tertiaryContainer = WarmAmberWash,
    onTertiaryContainer = WarmAmberDark,
    background = WarmPaperBackground,
    onBackground = CharcoalInkText,
    surface = CrispPaperSurface,
    onSurface = CharcoalInkText,
    surfaceVariant = ArchivalLinenSurface,
    onSurfaceVariant = SlateMetaText,
    surfaceContainerLowest = CrispPaperSurface,
    surfaceContainerLow = WarmPaperBackground,
    surfaceContainer = ArchivalLinenSurface,
    surfaceContainerHigh = SubtlePaperContainer,
    outline = HairlineOutline,
    outlineVariant = HairlineOutlineVariant,
    error = VermilionAccent,
    onError = VermilionOnAccent
)

private val EditorialDarkColorScheme = darkColorScheme(
    primary = SageInkPrimaryDark,
    onPrimary = SageInkOnPrimaryDark,
    primaryContainer = SageWashContainerDark,
    onPrimaryContainer = SageInkPrimaryDark,
    secondary = CoralAccentDark,
    onSecondary = DeepInkBackground,
    secondaryContainer = CoralContainerDark,
    onSecondaryContainer = CoralAccentDark,
    tertiary = AmberHighlightDark,
    onTertiary = DeepInkBackground,
    tertiaryContainer = AmberWashDark,
    onTertiaryContainer = AmberHighlightDark,
    background = DeepInkBackground,
    onBackground = IvoryInkTextDark,
    surface = DeepInkSurface,
    onSurface = IvoryInkTextDark,
    surfaceVariant = DeepInkSurfaceHigh,
    onSurfaceVariant = MutedInkTextDark,
    surfaceContainerLowest = DeepInkBackground,
    surfaceContainerLow = DeepInkSurface,
    surfaceContainer = DeepInkSurfaceHigh,
    surfaceContainerHigh = DeepInkOutline,
    outline = DeepInkOutline,
    outlineVariant = DeepInkSurfaceHigh,
    error = CoralAccentDark,
    onError = DeepInkBackground
)

val SorokShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SorokTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) EditorialDarkColorScheme else EditorialLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SorokTypography,
        shapes = SorokShapes,
        content = content
    )
}
