package com.razdeli.app.ui.heroui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Высококонтрастная монохромная система токенов HeroUI v3 (Zinc + чистый чёрный/белый акцент):
 * - Тёмная тема: глубокий OLED #000000, контрастные карточки #111113 с чёткой гранью,
 *   ослепительно белая главная кнопка #FFFFFF с чёрным текстом (контраст 21:1).
 * - Светлая тема: чистый #F4F4F5 / #FFFFFF, чёткие контуры #D4D4D8,
 *   глубокая чёрная главная кнопка #09090B с белым текстом (контраст 21:1).
 * - Цвет используется строго по смыслу: зелёный плюс (#22C55E), красный минус (#F43F5E), янтарный статус.
 */
@Immutable
data class HeroPalette(
    val isDark: Boolean,
    val isMonochrome: Boolean,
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
    ZINC("Monochrome", 0xFF09090B, 0xFFFFFFFF),
    BLUE("Hero Blue", 0xFF006FEE, 0xFF338EF7),
    VIOLET("Violet", 0xFF7828C8, 0xFFA855F7),
    EMERALD("Emerald", 0xFF12A150, 0xFF22C55E),
    ROSE("Rose", 0xFFE11D48, 0xFFF43F5E),
}

fun buildHeroPalette(
    darkTheme: Boolean,
    accent: HeroAccentPreset = HeroAccentPreset.ZINC,
): HeroPalette {
    val mono = accent == HeroAccentPreset.ZINC
    val primary = Color(if (darkTheme) accent.darkHex else accent.lightHex)
    val primaryFg = if (mono && darkTheme) Color(0xFF09090B) else Color.White

    return if (darkTheme) {
        val primaryFlat = if (mono) Color(0xFF27272A) else primary.copy(alpha = 0.18f)
        val secondary = if (mono) Color(0xFFE4E4E7) else Color(0xFFA855F7)
        val secondaryFlat = if (mono) Color(0xFF27272A) else Color(0xFFA855F7).copy(alpha = 0.18f)
        HeroPalette(
            isDark = true,
            isMonochrome = mono,
            background = Color(0xFF000000),
            foreground = Color(0xFFFFFFFF),
            foregroundMuted = Color(0xFFA1A1AA),
            foregroundSubtle = Color(0xFF71717A),
            content1 = Color(0xFF111113),
            content2 = Color(0xFF1C1C20),
            content3 = Color(0xFF27272A),
            content4 = Color(0xFF3F3F46),
            divider = Color(0x24FFFFFF),
            dividerStrong = Color(0x38FFFFFF),
            primary = primary,
            primaryForeground = primaryFg,
            primaryFlat = primaryFlat,
            secondary = secondary,
            secondaryForeground = Color(0xFF09090B),
            secondaryFlat = secondaryFlat,
            success = Color(0xFF22C55E),
            successForeground = Color(0xFF052E16),
            successFlat = Color(0xFF22C55E).copy(alpha = 0.16f),
            warning = Color(0xFFF59E0B),
            warningForeground = Color(0xFF2B1B04),
            warningFlat = Color(0xFFF59E0B).copy(alpha = 0.16f),
            danger = Color(0xFFF43F5E),
            dangerForeground = Color.White,
            dangerFlat = Color(0xFFF43F5E).copy(alpha = 0.16f),
            default = Color(0xFF27272A),
            defaultForeground = Color(0xFFFAFAFA),
            defaultFlat = Color(0xFF1C1C20),
        )
    } else {
        val primaryFlat = if (mono) Color(0xFFF4F4F5) else primary.copy(alpha = 0.12f)
        val secondary = if (mono) Color(0xFF27272A) else Color(0xFF7828C8)
        val secondaryFlat = if (mono) Color(0xFFF4F4F5) else Color(0xFF7828C8).copy(alpha = 0.12f)
        HeroPalette(
            isDark = false,
            isMonochrome = mono,
            background = Color(0xFFF4F4F5),
            foreground = Color(0xFF09090B),
            foregroundMuted = Color(0xFF52525B),
            foregroundSubtle = Color(0xFF71717A),
            content1 = Color(0xFFFFFFFF),
            content2 = Color(0xFFF4F4F5),
            content3 = Color(0xFFE4E4E7),
            content4 = Color(0xFFD4D4D8),
            divider = Color(0xFFE4E4E7),
            dividerStrong = Color(0xFFD4D4D8),
            primary = primary,
            primaryForeground = primaryFg,
            primaryFlat = primaryFlat,
            secondary = secondary,
            secondaryForeground = Color.White,
            secondaryFlat = secondaryFlat,
            success = Color(0xFF15803D),
            successForeground = Color.White,
            successFlat = Color(0xFF22C55E).copy(alpha = 0.14f),
            warning = Color(0xFFB45309),
            warningForeground = Color.White,
            warningFlat = Color(0xFFF59E0B).copy(alpha = 0.15f),
            danger = Color(0xFFE11D48),
            dangerForeground = Color.White,
            dangerFlat = Color(0xFFF43F5E).copy(alpha = 0.12f),
            default = Color(0xFFE4E4E7),
            defaultForeground = Color(0xFF09090B),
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
