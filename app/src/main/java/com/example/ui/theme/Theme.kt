package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ObsidianColorScheme = darkColorScheme(
    primary = AmberRadiance,
    onPrimary = ObsidianVoid,
    primaryContainer = AmberEmber,
    onPrimaryContainer = AmberChampagne,
    secondary = MercurySilver,
    onSecondary = ObsidianVoid,
    secondaryContainer = MercuryDeep,
    onSecondaryContainer = MercuryPearl,
    tertiary = AmberChampagne,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianGlassBorder,
    outlineVariant = ObsidianGlass,
    error = SoftError,
    onError = ObsidianVoid
)

@Composable
fun PersonalAiTheme(content: @Composable () -> Unit) {
    // Always render the intentional obsidian & warm amber-gold spatial aesthetic.
    MaterialTheme(
        colorScheme = ObsidianColorScheme,
        typography = Typography,
        content = content
    )
}
