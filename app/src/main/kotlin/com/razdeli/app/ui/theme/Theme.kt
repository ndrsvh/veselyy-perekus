package com.razdeli.app.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val FallbackDarkScheme = darkColorScheme(
    primary = Color(0xFFB5C4FF),
    onPrimary = Color(0xFF0E2578),
    primaryContainer = Color(0xFF2B3E90),
    onPrimaryContainer = Color(0xFFDCE1FF),
    secondary = Color(0xFFC1C5DD),
    onSecondary = Color(0xFF2B3042),
    secondaryContainer = Color(0xFF414659),
    onSecondaryContainer = Color(0xFFDDE1F9),
    tertiary = Color(0xFFE3BADA),
    onTertiary = Color(0xFF43273F),
    tertiaryContainer = Color(0xFF5B3D57),
    onTertiaryContainer = Color(0xFFFFD7F5),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF45464F),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF1A1B21),
    surfaceContainer = Color(0xFF1E1F25),
    surfaceContainerHigh = Color(0xFF282A30),
    surfaceContainerHighest = Color(0xFF33353B),
    outline = Color(0xFF8F909A),
    outlineVariant = Color(0xFF45464F),
    error = Color(0xFFFFB4AB),
)

private val FallbackLightScheme = lightColorScheme(
    primary = Color(0xFF3D52B3),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE1FF),
    onPrimaryContainer = Color(0xFF001453),
    secondary = Color(0xFF595E72),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE1F9),
    onSecondaryContainer = Color(0xFF161B2C),
    tertiary = Color(0xFF745470),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD7F5),
    onTertiaryContainer = Color(0xFF2B122A),
    background = Color(0xFFFAF8FF),
    onBackground = Color(0xFF1A1B21),
    surface = Color(0xFFFAF8FF),
    onSurface = Color(0xFF1A1B21),
    surfaceVariant = Color(0xFFE2E1EC),
    onSurfaceVariant = Color(0xFF45464F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F3FA),
    surfaceContainer = Color(0xFFEDEDFA),
    surfaceContainerHigh = Color(0xFFE7E7F1),
    surfaceContainerHighest = Color(0xFFE2E2EC),
    outline = Color(0xFF757680),
    outlineVariant = Color(0xFFC5C6D0),
    error = Color(0xFFBA1A1A),
)

private fun ColorScheme.toRazdeliColors(darkTheme: Boolean): RazdeliColors = RazdeliColors(
    isDark = darkTheme,
    bg = surface,
    surface1 = surfaceContainerLow,
    surface2 = surfaceContainerHigh,
    surface3 = surfaceContainerHighest,
    glassPill = surfaceContainerHigh,
    hairline = outlineVariant.copy(alpha = if (darkTheme) 0.35f else 0.45f),
    hairlineStrong = outline.copy(alpha = if (darkTheme) 0.45f else 0.35f),
    specular = Color.Transparent,
    text = onSurface,
    text2 = onSurfaceVariant,
    text3 = onSurfaceVariant.copy(alpha = 0.68f),
    ctaBg = primary,
    ctaText = onPrimary,
    accent = primary,
    accentOnContainer = onPrimaryContainer,
    accentSoft = primaryContainer,
    accentRing = primary.copy(alpha = 0.55f),
    pos = if (darkTheme) Color(0xFF7CE8A5) else Color(0xFF148545),
    posSoft = if (darkTheme) Color(0xFF163825) else Color(0xFFD9F6E4),
    neg = if (darkTheme) Color(0xFFFF897D) else Color(0xFFBA1A1A),
    negSoft = if (darkTheme) Color(0xFF441B19) else Color(0xFFFFDAD6),
    warn = if (darkTheme) Color(0xFFFFCE67) else Color(0xFF9A5B00),
    warnSoft = if (darkTheme) Color(0xFF3E2E10) else Color(0xFFFFEBC2),
)

@Composable
fun RazdeliTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val materialScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkScheme
        else -> FallbackLightScheme
    }

    val razdeliColors = materialScheme.toRazdeliColors(darkTheme)

    CompositionLocalProvider(LocalRazdeliColors provides razdeliColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = Typography,
            content = content,
        )
    }
}
