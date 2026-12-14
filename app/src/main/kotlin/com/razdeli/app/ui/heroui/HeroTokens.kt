package com.razdeli.app.ui.heroui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Официальная система токенов HeroUI (ex-NextUI) v2/v3, адаптированная под Android Jetpack Compose.
 *
 * - Тёмная тема: OLED #000000 фон + Zinc слои content1 (#18181B), content2 (#27272A), content3 (#3F3F46)
 * - Светлая тема: чистый #FAFAFA фон + белые карточки #FFFFFF + Zinc слои content2 (#F4F4F5), content3 (#E4E4E7)
 * - Семантические цвета: Primary #006FEE, Secondary #9353D3, Success #17C964, Warning #F5A524, Danger #F31260
 */
@Immutable
data class HeroPalette(
    val isDark: Boolean,
    val background: Color,
    val foreground: Color,
    val foregroundMuted: Color,
    val foregroundSubtle: Color,
    val content1: Color,
    val content2: Color,
    val content3: Color,
    val content4: Color,
    val divider: Color,
    val dividerStrong: Color,
    val primary: Color,
    val primaryForeground: Color,
    val primaryFlat: Color,
    val secondary: Color,
    val secondaryForeground: Color,
    val secondaryFlat: Color,
    val success: Color,
    val successForeground: Color,
    val successFlat: Color,
    val warning: Color,
    val warningForeground: Color,
    val warningFlat: Color,
    val danger: Color,
    val dangerForeground: Color,
    val dangerFlat: Color,
    val default: Color,
    val defaultForeground: Color,
    val defaultFlat: Color,
)

enum class HeroAccentPreset(val label: String, val lightHex: Long, val darkHex: Long) {
    BLUE("Hero Blue", 0xFF006FEE, 0xFF006FEE),
    VIOLET("Violet", 0xFF7828C8, 0xFF9353D3),
    EMERALD("Emerald", 0xFF12A150, 0xFF17C964),
    ROSE("Rose", 0xFFF31260, 0xFFF31260),
    ZINC("Monochrome", 0xFF18181B, 0xFFFAFAFA),
}

fun buildHeroPalette(
    darkTheme: Boolean,
    accent: HeroAccentPreset = HeroAccentPreset.BLUE,
): HeroPalette {
    val primary = Color(if (darkTheme) accent.darkHex else accent.lightHex)
    val primaryFg = if (accent == HeroAccentPreset.ZINC && darkTheme) Color(0xFF09090B) else Color.White
    val primaryFlatAlpha = if (darkTheme) 0.20f else 0.14f

    return if (darkTheme) {
        HeroPalette(
            isDark = true,
            background = Color(0xFF000000),
            foreground = Color(0xFFECEDEE),
            foregroundMuted = Color(0xFFA1A1AA),
            foregroundSubtle = Color(0xFF71717A),
            content1 = Color(0xFF18181B),
            content2 = Color(0xFF27272A),
            content3 = Color(0xFF3F3F46),
            content4 = Color(0xFF52525B),
            divider = Color(0x1AFFFFFF),
            dividerStrong = Color(0x2EFFFFFF),
            primary = primary,
            primaryForeground = primaryFg,
            primaryFlat = primary.copy(alpha = primaryFlatAlpha),
            secondary = Color(0xFF9353D3),
            secondaryForeground = Color.White,
            secondaryFlat = Color(0xFF9353D3).copy(alpha = 0.20f),
            success = Color(0xFF17C964),
            successForeground = Color(0xFF052814),
            successFlat = Color(0xFF17C964).copy(alpha = 0.18f),
            warning = Color(0xFFF5A524),
            warningForeground = Color(0xFF312107),
            warningFlat = Color(0xFFF5A524).copy(alpha = 0.18f),
            danger = Color(0xFFF31260),
            dangerForeground = Color.White,
            dangerFlat = Color(0xFFF31260).copy(alpha = 0.20f),
            default = Color(0xFF3F3F46),
            defaultForeground = Color(0xFFECEDEE),
            defaultFlat = Color(0xFF27272A),
        )
    } else {
        HeroPalette(
            isDark = false,
            background = Color(0xFFFAFAFA),
            foreground = Color(0xFF11181C),
            foregroundMuted = Color(0xFF71717A),
            foregroundSubtle = Color(0xFFA1A1AA),
            content1 = Color(0xFFFFFFFF),
            content2 = Color(0xFFF4F4F5),
            content3 = Color(0xFFE4E4E7),
            content4 = Color(0xFFD4D4D8),
            divider = Color(0xFFE4E4E7),
            dividerStrong = Color(0xFFD4D4D8),
            primary = primary,
            primaryForeground = primaryFg,
            primaryFlat = primary.copy(alpha = primaryFlatAlpha),
            secondary = Color(0xFF7828C8),
            secondaryForeground = Color.White,
            secondaryFlat = Color(0xFF7828C8).copy(alpha = 0.12f),
            success = Color(0xFF12A150),
            successForeground = Color.White,
            successFlat = Color(0xFF17C964).copy(alpha = 0.15f),
            warning = Color(0xFFC4841D),
            warningForeground = Color.White,
            warningFlat = Color(0xFFF5A524).copy(alpha = 0.16f),
            danger = Color(0xFFF31260),
            dangerForeground = Color.White,
            dangerFlat = Color(0xFFF31260).copy(alpha = 0.13f),
            default = Color(0xFFD4D4D8),
            defaultForeground = Color(0xFF11181C),
            defaultFlat = Color(0xFFF4F4F5),
        )
    }
}

object HeroRadius {
    val Small = 8.dp
    val Medium = 12.dp
    val Large = 16.dp
    val XLarge = 20.dp
}

val LocalHeroPalette = staticCompositionLocalOf { buildHeroPalette(darkTheme = true) }

object HeroTheme {
    val colors: HeroPalette
        @androidx.compose.runtime.Composable
        get() = LocalHeroPalette.current
}
