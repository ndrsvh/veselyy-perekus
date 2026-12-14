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
 * Генерирует сочную, контрастную палитру в стиле Android 16 Material 3 Expressive (Vibrant)
 * из системного оттенка обоев (или фирменного Pixel Cobalt по умолчанию).
 *
 * Решает две частые проблемы стандартного Material You на Android/HyperOS:
 * 1) Подтягивает приглушённую «пыльную» насыщенность системного акцента до выразительного тона,
 *    сохраняя точный оттенок обоев пользователя.
 * 2) Строит чёткую иерархию поверхностей: слегка тонированный фон экрана (`surface`)
 *    + чистые контрастные карточки (`surfaceContainerLow` / `surfaceContainerLowest`),
 *    чтобы карточки не сливались с фоном.
 */
private fun buildExpressiveScheme(
    seedPrimary: Color,
    darkTheme: Boolean,
): ColorScheme {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedPrimary.toArgb(), hsl)
    // Если обои полностью чёрно-белые (насыщенность ~0), берём фирменный Pixel Cobalt (222°)
    val hue = if (hsl[1] < 0.08f) 222f else hsl[0]
    val secondaryHue = (hue + 28f) % 360f
    val tertiaryHue = (hue + 148f) % 360f

    fun hslColor(h: Float, s: Float, l: Float): Color =
        Color(ColorUtils.HSLToColor(floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

    return if (darkTheme) {
        darkColorScheme(
            primary = hslColor(hue, 0.88f, 0.72f),
            onPrimary = hslColor(hue, 0.72f, 0.14f),
            primaryContainer = hslColor(hue, 0.58f, 0.24f),
            onPrimaryContainer = hslColor(hue, 0.92f, 0.90f),
            secondary = hslColor(secondaryHue, 0.74f, 0.76f),
            onSecondary = hslColor(secondaryHue, 0.65f, 0.16f),
            secondaryContainer = hslColor(secondaryHue, 0.44f, 0.22f),
            onSecondaryContainer = hslColor(secondaryHue, 0.85f, 0.90f),
            tertiary = hslColor(tertiaryHue, 0.68f, 0.72f),
            onTertiary = hslColor(tertiaryHue, 0.65f, 0.14f),
            tertiaryContainer = hslColor(tertiaryHue, 0.42f, 0.21f),
            onTertiaryContainer = hslColor(tertiaryHue, 0.80f, 0.90f),
            background = hslColor(hue, 0.24f, 0.055f),
            onBackground = Color(0xFFF3F5FA),
            surface = hslColor(hue, 0.24f, 0.055f),
            onSurface = Color(0xFFF3F5FA),
            surfaceVariant = hslColor(hue, 0.18f, 0.18f),
            onSurfaceVariant = hslColor(hue, 0.14f, 0.70f),
            surfaceContainerLowest = hslColor(hue, 0.22f, 0.095f),
            surfaceContainerLow = hslColor(hue, 0.20f, 0.115f),
            surfaceContainer = hslColor(hue, 0.20f, 0.145f),
            surfaceContainerHigh = hslColor(hue, 0.22f, 0.185f),
            surfaceContainerHighest = hslColor(hue, 0.22f, 0.235f),
            outline = hslColor(hue, 0.14f, 0.44f),
            outlineVariant = hslColor(hue, 0.18f, 0.24f),
            inverseSurface = Color(0xFFEFF2FA),
            inverseOnSurface = Color(0xFF151822),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF560D09),
            errorContainer = Color(0xFF6B1B17),
            onErrorContainer = Color(0xFFFFDAD6),
        )
    } else {
        lightColorScheme(
            primary = hslColor(hue, 0.82f, 0.47f),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = hslColor(hue, 0.86f, 0.90f),
            onPrimaryContainer = hslColor(hue, 0.74f, 0.20f),
            secondary = hslColor(secondaryHue, 0.64f, 0.43f),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = hslColor(secondaryHue, 0.72f, 0.91f),
            onSecondaryContainer = hslColor(secondaryHue, 0.65f, 0.20f),
            tertiary = hslColor(tertiaryHue, 0.58f, 0.38f),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = hslColor(tertiaryHue, 0.60f, 0.90f),
            onTertiaryContainer = hslColor(tertiaryHue, 0.60f, 0.18f),
            // Выразительный мягко-тонированный холст + ослепительно чистые белые карточки
            background = hslColor(hue, 0.30f, 0.945f),
            onBackground = Color(0xFF121521),
            surface = hslColor(hue, 0.30f, 0.945f),
            onSurface = Color(0xFF121521),
            surfaceVariant = hslColor(hue, 0.22f, 0.88f),
            onSurfaceVariant = hslColor(hue, 0.16f, 0.38f),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFFFFFF),
            surfaceContainer = hslColor(hue, 0.26f, 0.92f),
            surfaceContainerHigh = hslColor(hue, 0.28f, 0.89f),
            surfaceContainerHighest = hslColor(hue, 0.26f, 0.845f),
            outline = hslColor(hue, 0.16f, 0.54f),
            outlineVariant = hslColor(hue, 0.20f, 0.82f),
            inverseSurface = Color(0xFF151823),
            inverseOnSurface = Color(0xFFF4F6FC),
            error = Color(0xFFD93025),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFE4E2),
            onErrorContainer = Color(0xFF5A0E0A),
        )
    }
}

private val DefaultSeedBlue = Color(0xFF2962FF)

private fun ColorScheme.toRazdeliColors(darkTheme: Boolean): RazdeliColors = RazdeliColors(
    isDark = darkTheme,
    bg = surface,
    surface1 = surfaceContainerLow,
    surface2 = surfaceContainerHigh,
    surface3 = surfaceContainerHighest,
    glassPill = surfaceContainerHigh,
    hairline = outlineVariant.copy(alpha = if (darkTheme) 0.45f else 0.65f),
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
    accentRing = primary.copy(alpha = 0.45f),
    pos = if (darkTheme) Color(0xFF5EE89A) else Color(0xFF0E8F4E),
    posSoft = if (darkTheme) Color(0xFF0E3A23) else Color(0xFFD9F7E6),
    neg = if (darkTheme) Color(0xFFFF7B78) else Color(0xFFD93025),
    negSoft = if (darkTheme) Color(0xFF4B1817) else Color(0xFFFFE5E3),
    warn = if (darkTheme) Color(0xFFFFD166) else Color(0xFFC26A00),
    warnSoft = if (darkTheme) Color(0xFF423009) else Color(0xFFFFF0CC),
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
    val materialScheme = buildExpressiveScheme(seedPrimary = seedPrimary, darkTheme = darkTheme)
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
