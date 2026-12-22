package com.bettermyskoda.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.bettermyskoda.core.model.ThemeMode

private val LightColors: ColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    inverseSurface = LightInverseSurface,
    inverseOnSurface = LightInverseOnSurface,
    inversePrimary = LightInversePrimary,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    surfaceTint = LightPrimary,
)

private val DarkColors: ColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    inversePrimary = DarkInversePrimary,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    surfaceTint = DarkPrimary,
)

private val MambaLimeColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFA3E635),            // Mamba Lime
    onPrimary = Color(0xFF121417),          // Obsidian Charcoal
    primaryContainer = Color(0xFF263314),   // Deep Mamba Tint
    onPrimaryContainer = Color(0xFFD9F99D), // Pale Lime
    secondary = Color(0xFF10B981),          // Emerald/Mint (Locked / Charging / Healthy)
    onSecondary = Color(0xFF121417),
    secondaryContainer = Color(0xFF263314), // Deep Mamba Tint (matches tonal buttons, chips, segmented controls)
    onSecondaryContainer = Color(0xFFD9F99D), // Pale Lime
    tertiary = Color(0xFFF59E0B),           // Amber (Warnings)
    onTertiary = Color(0xFF121417),
    tertiaryContainer = Color(0xFF3A280A),
    onTertiaryContainer = Color(0xFFFDE68A),
    error = Color(0xFFF87171),              // Soft Red (Alerts)
    onError = Color(0xFF121417),
    errorContainer = Color(0xFF3B1518),
    onErrorContainer = Color(0xFFFECACA),
    background = Color(0xFF121417),         // Obsidian Graphite
    onBackground = Color(0xFFF1F5F9),       // Crisp Off-White
    surface = Color(0xFF1C2025),            // Cockpit Slate
    onSurface = Color(0xFFF1F5F9),          // Crisp Off-White
    surfaceVariant = Color(0xFF262B32),     // Brushed Charcoal
    onSurfaceVariant = Color(0xFF94A3B8),   // Cool Slate Grey
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF2E343D),     // Carbon Seam
    inverseSurface = Color(0xFFF1F5F9),
    inverseOnSurface = Color(0xFF121417),
    inversePrimary = Color(0xFF4D7C0F),
    surfaceContainerLowest = Color(0xFF0E1013),
    surfaceContainerLow = Color(0xFF1C2025),
    surfaceContainer = Color(0xFF21262C),
    surfaceContainerHigh = Color(0xFF262B32),
    surfaceContainerHighest = Color(0xFF2E343D),
    surfaceTint = Color(0xFFA3E635),
)

private val ItalyBlueColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF0B69A3),            // Deep Riviera Blue (text, links, strokes on white)
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF6CC4F0),   // Italy Pastel Blue (punchy fill for hero/pills)
    onPrimaryContainer = Color(0xFF121417), // Obsidian Charcoal (9.5:1 on Italy Blue)
    secondary = Color(0xFF16A34A),          // Forest Green (Locked / Charging)
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1F3FC), // Ice Blue Wash (soft info chips)
    onSecondaryContainer = Color(0xFF084C78), // Deep Navy (7.9:1)
    tertiary = Color(0xFFD97706),           // Warm Amber (Unlocked / Low Fuel)
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    error = Color(0xFFDC2626),              // Crimson (Alerts)
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = Color(0xFFF5F7F9),         // Moon White
    onBackground = Color(0xFF121417),       // Ink Charcoal
    surface = Color(0xFFFFFFFF),            // Pure White
    onSurface = Color(0xFF121417),          // Ink Charcoal
    surfaceVariant = Color(0xFFEAEFF4),     // Cool Mist
    onSurfaceVariant = Color(0xFF5B6573),   // Muted Steel
    outline = Color(0xFFB8C4D0),
    outlineVariant = Color(0xFFDCE3EA),     // Hairline Silver
    inverseSurface = Color(0xFF1C2025),
    inverseOnSurface = Color(0xFFF5F7F9),
    inversePrimary = Color(0xFF6CC4F0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF5F7F9),
    surfaceContainerHigh = Color(0xFFEAEFF4),
    surfaceContainerHighest = Color(0xFFDCE3EA),
    surfaceTint = Color(0xFF0B69A3),
)

@Composable
fun BetterMyskodaTheme(
    themeMode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val colorScheme = when (themeMode) {
        ThemeMode.System -> if (systemDark) MambaLimeColors else ItalyBlueColors
        ThemeMode.Light -> LightColors
        ThemeMode.Dark -> DarkColors
        ThemeMode.MambaLime -> MambaLimeColors
        ThemeMode.ItalyBlue -> ItalyBlueColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}

@Composable
fun BetterMyskodaTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    BetterMyskodaTheme(
        themeMode = if (darkTheme) ThemeMode.Dark else ThemeMode.Light,
        content = content,
    )
}
