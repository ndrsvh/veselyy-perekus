package com.razdeli.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.razdeli.app.data.AppSkin
import com.razdeli.app.ui.heroui.HeroAccentPreset
import com.razdeli.app.ui.heroui.HeroPalette
import com.razdeli.app.ui.heroui.LocalHeroPalette
import com.razdeli.app.ui.heroui.buildHeroPalette

/**
 * Проекция официальной дизайн-системы HeroUI (Zinc content1..4 + семантические цвета
 * Primary #006FEE, Secondary #9353D3, Success #17C964, Warning #F5A524, Danger #F31260)
 * на ColorScheme, чтобы нативные диалоги, шторки и экраны были идеально консистентны.
 */
private fun HeroPalette.toMaterialColorScheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = primary,
        onPrimary = primaryForeground,
        primaryContainer = primaryFlat,
        onPrimaryContainer = primary,
        secondary = secondary,
        onSecondary = secondaryForeground,
        secondaryContainer = secondaryFlat,
        onSecondaryContainer = secondary,
        tertiary = success,
        onTertiary = successForeground,
        tertiaryContainer = successFlat,
        onTertiaryContainer = success,
        background = background,
        onBackground = foreground,
        surface = background,
        onSurface = foreground,
        surfaceVariant = content2,
        onSurfaceVariant = foregroundMuted,
        surfaceContainerLowest = background,
        surfaceContainerLow = content1,
        surfaceContainer = content1,
        surfaceContainerHigh = content2,
        surfaceContainerHighest = content3,
        outline = content4,
        outlineVariant = divider,
        inverseSurface = foreground,
        inverseOnSurface = content1,
        error = danger,
        onError = dangerForeground,
        errorContainer = dangerFlat,
        onErrorContainer = danger,
    )
} else {
    lightColorScheme(
        primary = primary,
        onPrimary = primaryForeground,
        primaryContainer = primaryFlat,
        onPrimaryContainer = primary,
        secondary = secondary,
        onSecondary = secondaryForeground,
        secondaryContainer = secondaryFlat,
        onSecondaryContainer = secondary,
        tertiary = success,
        onTertiary = successForeground,
        tertiaryContainer = successFlat,
        onTertiaryContainer = success,
        background = background,
        onBackground = foreground,
        surface = background,
        onSurface = foreground,
        surfaceVariant = content2,
        onSurfaceVariant = foregroundMuted,
        surfaceContainerLowest = content1,
        surfaceContainerLow = content1,
        surfaceContainer = content2,
        surfaceContainerHigh = content2,
        surfaceContainerHighest = content3,
        outline = content4,
        outlineVariant = divider,
        inverseSurface = foreground,
        inverseOnSurface = content1,
        error = danger,
        onError = dangerForeground,
        errorContainer = dangerFlat,
        onErrorContainer = danger,
    )
}

private fun HeroPalette.toRazdeliColors(): RazdeliColors = RazdeliColors(
    isDark = isDark,
    bg = background,
    surface1 = content1,
    surface2 = content2,
    surface3 = content3,
    glassPill = content1,
    hairline = divider,
    hairlineStrong = dividerStrong,
    specular = dividerStrong,
    text = foreground,
    text2 = foregroundMuted,
    text3 = foregroundSubtle,
    ctaBg = primary,
    ctaText = primaryForeground,
    accent = primary,
    accentOnContainer = primary,
    accentSoft = primaryFlat,
    accentRing = primary.copy(alpha = 0.45f),
    pos = success,
    posSoft = successFlat,
    neg = danger,
    negSoft = dangerFlat,
    warn = warning,
    warnSoft = warningFlat,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RazdeliTheme(
    darkTheme: Boolean = true,
    accentPreset: HeroAccentPreset = HeroAccentPreset.ZINC,
    skin: AppSkin = AppSkin.OBSIDIAN_PAPER,
    content: @Composable () -> Unit,
) {
    val heroPalette = buildHeroPalette(darkTheme = darkTheme, accent = accentPreset, skin = skin)
    val materialScheme = heroPalette.toMaterialColorScheme()
    val razdeliColors = heroPalette.toRazdeliColors()

    CompositionLocalProvider(
        LocalHeroPalette provides heroPalette,
        LocalRazdeliColors provides razdeliColors,
    ) {
        MaterialExpressiveTheme(
            colorScheme = materialScheme,
            motionScheme = MotionScheme.expressive(),
            typography = Typography,
            content = content,
        )
    }
}
