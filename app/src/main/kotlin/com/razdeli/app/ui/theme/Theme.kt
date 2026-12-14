package com.razdeli.app.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils

/**
 * Сдержанная, чистая и премиальная палитра Material 3 (Google Pixel / Android 16):
 * - берёт оттенок обоев (или спокойный Pixel Blue), но ограничивает насыщенность,
 *   чтобы цвета оставались благородными и не уходили в «кислоту»;
 * - нейтральный слегка тонированный холст + чёткие контрастные карточки (`#FFFFFF` / графит).
 */
private fun buildRefinedScheme(
    seedPrimary: Color,
    darkTheme: Boolean,
): ColorScheme {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedPrimary.toArgb(), hsl)
    val hue = if (hsl[1] < 0.08f) 220f else hsl[0]
    val secondaryHue = (hue + 20f) % 360f
    val tertiaryHue = (hue + 160f) % 360f

    fun hslColor(h: Float, s: Float, l: Float): Color =
        Color(ColorUtils.HSLToColor(floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

    return if (darkTheme) {
        darkColorScheme(
            primary = hslColor(hue, 0.52f, 0.76f),
            onPrimary = hslColor(hue, 0.45f, 0.14f),
            primaryContainer = hslColor(hue, 0.30f, 0.22f),
            onPrimaryContainer = hslColor(hue, 0.45f, 0.90f),
            secondary = hslColor(secondaryHue, 0.38f, 0.74f),
            onSecondary = hslColor(secondaryHue, 0.35f, 0.16f),
            secondaryContainer = hslColor(secondaryHue, 0.22f, 0.20f),
            onSecondaryContainer = hslColor(secondaryHue, 0.35f, 0.88f),
            tertiary = hslColor(tertiaryHue, 0.38f, 0.72f),
            onTertiary = hslColor(tertiaryHue, 0.35f, 0.15f),
            tertiaryContainer = hslColor(tertiaryHue, 0.22f, 0.20f),
            onTertiaryContainer = hslColor(tertiaryHue, 0.35f, 0.88f),
            // Чистый глубокий графитовый фон + аккуратно приподнятые карточки
            background = hslColor(hue, 0.08f, 0.065f),
            onBackground = Color(0xFFF1F3F6),
            surface = hslColor(hue, 0.08f, 0.065f),
            onSurface = Color(0xFFF1F3F6),
            surfaceVariant = hslColor(hue, 0.08f, 0.18f),
            onSurfaceVariant = Color(0xFFA6AAB6),
            surfaceContainerLowest = hslColor(hue, 0.07f, 0.095f),
            surfaceContainerLow = hslColor(hue, 0.08f, 0.115f),
            surfaceContainer = hslColor(hue, 0.08f, 0.145f),
            surfaceContainerHigh = hslColor(hue, 0.09f, 0.18f),
            surfaceContainerHighest = hslColor(hue, 0.09f, 0.225f),
            outline = Color(0xFF5D6270),
            outlineVariant = Color(0xFF2B2F3A),
            inverseSurface = Color(0xFFF1F3F6),
            inverseOnSurface = Color(0xFF171A21),
            error = Color(0xFFF28B82),
            onError = Color(0xFF56130E),
            errorContainer = Color(0xFF5E1D19),
            onErrorContainer = Color(0xFFFFDAD6),
        )
    } else {
        lightColorScheme(
            primary = hslColor(hue, 0.50f, 0.43f),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = hslColor(hue, 0.36f, 0.91f),
            onPrimaryContainer = hslColor(hue, 0.45f, 0.20f),
            secondary = hslColor(secondaryHue, 0.34f, 0.42f),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = hslColor(secondaryHue, 0.28f, 0.91f),
            onSecondaryContainer = hslColor(secondaryHue, 0.38f, 0.22f),
            tertiary = hslColor(tertiaryHue, 0.36f, 0.38f),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = hslColor(tertiaryHue, 0.28f, 0.91f),
            onTertiaryContainer = hslColor(tertiaryHue, 0.38f, 0.20f),
            // Чистый нейтрально-прохладный холст (#F2F3F7) + ослепительно белые карточки (#FFFFFF)
            background = hslColor(hue, 0.10f, 0.948f),
            onBackground = Color(0xFF15171E),
            surface = hslColor(hue, 0.10f, 0.948f),
            onSurface = Color(0xFF15171E),
            surfaceVariant = hslColor(hue, 0.08f, 0.89f),
            onSurfaceVariant = Color(0xFF5E6370),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFFFFFF),
            surfaceContainer = hslColor(hue, 0.10f, 0.925f),
            surfaceContainerHigh = hslColor(hue, 0.10f, 0.895f),
            surfaceContainerHighest = hslColor(hue, 0.10f, 0.855f),
            outline = Color(0xFF8C919E),
            outlineVariant = Color(0xFFD9DCE3),
            inverseSurface = Color(0xFF181A22),
            inverseOnSurface = Color(0xFFF3F4F8),
            error = Color(0xFFC93B32),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFCE6E4),
            onErrorContainer = Color(0xFF5A140F),
        )
    }
}

private val DefaultSeedBlue = Color(0xFF3367D6)

private fun ColorScheme.toRazdeliColors(darkTheme: Boolean): RazdeliColors = RazdeliColors(
    isDark = darkTheme,
    bg = surface,
    surface1 = surfaceContainerLow,
    surface2 = surfaceContainerHigh,
    surface3 = surfaceContainerHighest,
    glassPill = surfaceContainerHigh,
    hairline = outlineVariant.copy(alpha = if (darkTheme) 0.45f else 0.70f),
    hairlineStrong = outline.copy(alpha = if (darkTheme) 0.55f else 0.45f),
    specular = Color.Transparent,
    text = onSurface,
    text2 = onSurfaceVariant,
    text3 = onSurfaceVariant.copy(alpha = 0.72f),
    ctaBg = primary,
    ctaText = onPrimary,
    accent = primary,
    accentOnContainer = onPrimaryContainer,
    accentSoft = primaryContainer,
    accentRing = primary.copy(alpha = 0.40f),
    pos = if (darkTheme) Color(0xFF6DD59A) else Color(0xFF16794A),
    posSoft = if (darkTheme) Color(0xFF143525) else Color(0xFFE3F5EC),
    neg = if (darkTheme) Color(0xFFF28B82) else Color(0xFFC93B32),
    negSoft = if (darkTheme) Color(0xFF3D1D1B) else Color(0xFFFBE9E7),
    warn = if (darkTheme) Color(0xFFF5C96B) else Color(0xFFB5670A),
    warnSoft = if (darkTheme) Color(0xFF382C14) else Color(0xFFFCF2DC),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RazdeliTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val seedPrimary = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val sysScheme = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        sysScheme.primary
    } else {
        DefaultSeedBlue
    }
    val materialScheme = buildRefinedScheme(seedPrimary = seedPrimary, darkTheme = darkTheme)
    val razdeliColors = materialScheme.toRazdeliColors(darkTheme)

    CompositionLocalProvider(LocalRazdeliColors provides razdeliColors) {
        MaterialExpressiveTheme(
            colorScheme = materialScheme,
            motionScheme = MotionScheme.expressive(),
            typography = Typography,
            content = content,
        )
    }
}
