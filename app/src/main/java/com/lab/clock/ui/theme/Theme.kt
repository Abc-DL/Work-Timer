package com.lab.clock.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0B5C73),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDEEF4),
    onPrimaryContainer = Color(0xFF063542),
    secondary = Color(0xFF007F78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC4F2EA),
    onSecondaryContainer = Color(0xFF003B38),
    tertiary = Color(0xFF4F6B8A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD5E4F7),
    onTertiaryContainer = Color(0xFF1B324C),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF4F8FA),
    onBackground = Color(0xFF14272E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14272E),
    surfaceVariant = Color(0xFFE6EFF2),
    onSurfaceVariant = Color(0xFF49616B),
    outline = Color(0xFF7C929B),
    outlineVariant = Color(0xFFD5E1E6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7FAFB),
    surfaceContainer = Color(0xFFF0F5F7),
    surfaceContainerHigh = Color(0xFFE9F1F4),
    surfaceContainerHighest = Color(0xFFE2ECEF),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7DD7E8),
    onPrimary = Color(0xFF003642),
    primaryContainer = Color(0xFF0E4D61),
    onPrimaryContainer = Color(0xFFB6EBF7),
    secondary = Color(0xFF6BDBCB),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF0B514B),
    onSecondaryContainer = Color(0xFFA1F2E6),
    tertiary = Color(0xFFA8C8EA),
    onTertiary = Color(0xFF10304A),
    tertiaryContainer = Color(0xFF294B66),
    onTertiaryContainer = Color(0xFFD4E6FA),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF08151D),
    onBackground = Color(0xFFDDEAF0),
    surface = Color(0xFF0E202A),
    onSurface = Color(0xFFDDEAF0),
    surfaceVariant = Color(0xFF19313D),
    onSurfaceVariant = Color(0xFFBACCD4),
    outline = Color(0xFF8199A4),
    outlineVariant = Color(0xFF314B58),
    surfaceContainerLowest = Color(0xFF07131B),
    surfaceContainerLow = Color(0xFF10232E),
    surfaceContainer = Color(0xFF142A35),
    surfaceContainerHigh = Color(0xFF1B3440),
    surfaceContainerHighest = Color(0xFF223E4B),
)

/** App-specific colours that are not part of the Material 3 colour roles. */
@Immutable
data class LabClockColors(
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val heroPanel: Color,
    val heroBorder: Color,
    val heroProgress: Color,
    val pageGradientStart: Color,
    val pageGradientEnd: Color,
    val cardOutline: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccentSoft: Color,
    val todayRing: Color,
)

private val LightLabClockColors = LabClockColors(
    heroGradientStart = Color(0xFF083B5C),
    heroGradientEnd = Color(0xFF007F78),
    onHero = Color(0xFFFFFFFF),
    onHeroMuted = Color(0xFFCDE8EA),
    heroPanel = Color(0x24FFFFFF),
    heroBorder = Color(0x4DFFFFFF),
    heroProgress = Color(0xFF8CE8D5),
    pageGradientStart = Color(0xFFF2F8FA),
    pageGradientEnd = Color(0xFFE9F4F2),
    cardOutline = Color(0xFFD9E7EB),
    accent = Color(0xFF007F78),
    accentSoft = Color(0xFFD4F1EA),
    onAccentSoft = Color(0xFF004D48),
    todayRing = Color(0xFFD38218),
)

private val DarkLabClockColors = LabClockColors(
    heroGradientStart = Color(0xFF0B3347),
    heroGradientEnd = Color(0xFF0B5C57),
    onHero = Color(0xFFFFFFFF),
    onHeroMuted = Color(0xFFC4E2E4),
    heroPanel = Color(0x20FFFFFF),
    heroBorder = Color(0x4DFFFFFF),
    heroProgress = Color(0xFF8CE8D5),
    pageGradientStart = Color(0xFF08151D),
    pageGradientEnd = Color(0xFF0C2025),
    cardOutline = Color(0xFF26404C),
    accent = Color(0xFF57D1C0),
    accentSoft = Color(0xFF123F3B),
    onAccentSoft = Color(0xFFA0EEE2),
    todayRing = Color(0xFFFFC66D),
)

val LocalLabClockColors = staticCompositionLocalOf { LightLabClockColors }

@Composable
fun LabClockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkLabClockColors else LightLabClockColors
    CompositionLocalProvider(LocalLabClockColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colors,
            content = content,
        )
    }
}
