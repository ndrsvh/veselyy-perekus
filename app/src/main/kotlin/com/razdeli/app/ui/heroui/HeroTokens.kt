package com.razdeli.app.ui.heroui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.razdeli.app.data.AppSkin

/**
 * Система дизайн-токенов v2.0 с 4 дизайнерскими палитрами:
 * - OLED Obsidian (тёмная по умолчанию): глубокий чёрный #000000, карточки #111114, мягкие семантические акценты.
 * - Warm Paper (светлая по умолчанию): тёплый фарфор #F7F6F2, чистые белые карточки #FFFFFF, чернильный текст #141413.
 * - Nothing Mono: чистый монохром, тонкая матрица точек на фоне и алый маркер #EF4444.
 * - Titanium Blue: глубокий графит #080C14 с холодным титановым бликом #60A5FA.
 */
@Immutable
data class HeroPalette(
    val isDark: Boolean,
    val isMonochrome: Boolean,
    val skin: AppSkin,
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
    val ambientGlow: Color,
    val ambientGlowSecondary: Color,
    val dotMatrixAlpha: Float,
    val dockBackground: Color,
    val cardTopHighlight: Color,
    val cardBottomBorder: Color,
)

enum class HeroAccentPreset(val label: String, val lightHex: Long, val darkHex: Long) {
    ZINC("Monochrome", 0xFF141413, 0xFFFFFFFF),
    BLUE("Hero Blue", 0xFF006FEE, 0xFF338EF7),
    VIOLET("Violet", 0xFF7828C8, 0xFFA855F7),
    EMERALD("Emerald", 0xFF12A150, 0xFF34D399),
    ROSE("Rose", 0xFFE11D48, 0xFFFB7185),
}

fun buildHeroPalette(
    darkTheme: Boolean,
    accent: HeroAccentPreset = HeroAccentPreset.ZINC,
    skin: AppSkin = AppSkin.OBSIDIAN_PAPER,
): HeroPalette {
    val mono = accent == HeroAccentPreset.ZINC
    val basePrimary = Color(if (darkTheme) accent.darkHex else accent.lightHex)

    return when (skin) {
        AppSkin.OBSIDIAN_PAPER -> if (darkTheme) {
            val primary = basePrimary
            val primaryFg = if (mono) Color(0xFF09090B) else Color.White
            val primaryFlat = if (mono) Color(0xFF232329) else primary.copy(alpha = 0.18f)
            val secondary = if (mono) Color(0xFFE4E4E7) else Color(0xFFA855F7)
            val secondaryFlat = if (mono) Color(0xFF232329) else Color(0xFFA855F7).copy(alpha = 0.18f)
            HeroPalette(
                isDark = true,
                isMonochrome = mono,
                skin = skin,
                background = Color(0xFF000000),
                foreground = Color(0xFFFAFAFC),
                foregroundMuted = Color(0xFFA1A1AA),
                foregroundSubtle = Color(0xFF71717A),
                content1 = Color(0xFF111114),
                content2 = Color(0xFF1B1B20),
                content3 = Color(0xFF27272D),
                content4 = Color(0xFF3F3F48),
                divider = Color(0x20FFFFFF),
                dividerStrong = Color(0x36FFFFFF),
                primary = primary,
                primaryForeground = primaryFg,
                primaryFlat = primaryFlat,
                secondary = secondary,
                secondaryForeground = Color(0xFF09090B),
                secondaryFlat = secondaryFlat,
                success = Color(0xFF34D399),
                successForeground = Color(0xFF042F21),
                successFlat = Color(0xFF34D399).copy(alpha = 0.15f),
                warning = Color(0xFFFBBF24),
                warningForeground = Color(0xFF2B1B04),
                warningFlat = Color(0xFFFBBF24).copy(alpha = 0.16f),
                danger = Color(0xFFFB7185),
                dangerForeground = Color.White,
                dangerFlat = Color(0xFFFB7185).copy(alpha = 0.15f),
                default = Color(0xFF27272D),
                defaultForeground = Color(0xFFFAFAFC),
                defaultFlat = Color(0xFF1B1B20),
                ambientGlow = if (mono) Color(0xFF60A5FA) else primary,
                ambientGlowSecondary = Color(0xFF34D399),
                dotMatrixAlpha = 0f,
                dockBackground = Color(0xE6141419),
                cardTopHighlight = Color.White.copy(alpha = 0.16f),
                cardBottomBorder = Color.White.copy(alpha = 0.04f),
            )
        } else {
            val primary = basePrimary
            val primaryFg = Color.White
            val primaryFlat = if (mono) Color(0xFFEFECE5) else primary.copy(alpha = 0.11f)
            val secondary = if (mono) Color(0xFF2C2B28) else Color(0xFF7828C8)
            val secondaryFlat = if (mono) Color(0xFFEFECE5) else Color(0xFF7828C8).copy(alpha = 0.11f)
            HeroPalette(
                isDark = false,
                isMonochrome = mono,
                skin = skin,
                background = Color(0xFFF7F6F2),
                foreground = Color(0xFF141413),
                foregroundMuted = Color(0xFF5A5852),
                foregroundSubtle = Color(0xFF838078),
                content1 = Color(0xFFFFFFFF),
                content2 = Color(0xFFEFECE5),
                content3 = Color(0xFFE4E0D6),
                content4 = Color(0xFFD2CEC3),
                divider = Color(0xFFE6E2D8),
                dividerStrong = Color(0xFFD2CEC3),
                primary = primary,
                primaryForeground = primaryFg,
                primaryFlat = primaryFlat,
                secondary = secondary,
                secondaryForeground = Color.White,
                secondaryFlat = secondaryFlat,
                success = Color(0xFF15803D),
                successForeground = Color.White,
                successFlat = Color(0xFF16A34A).copy(alpha = 0.12f),
                warning = Color(0xFFB45309),
                warningForeground = Color.White,
                warningFlat = Color(0xFFD97706).copy(alpha = 0.13f),
                danger = Color(0xFFE11D48),
                dangerForeground = Color.White,
                dangerFlat = Color(0xFFE11D48).copy(alpha = 0.11f),
                default = Color(0xFFE4E0D6),
                defaultForeground = Color(0xFF141413),
                defaultFlat = Color(0xFFEFECE5),
                ambientGlow = if (mono) Color(0xFFD97706) else primary,
                ambientGlowSecondary = Color(0xFF16A34A),
                dotMatrixAlpha = 0f,
                dockBackground = Color(0xF2FFFFFF),
                cardTopHighlight = Color.Black.copy(alpha = 0.05f),
                cardBottomBorder = Color.Black.copy(alpha = 0.08f),
            )
        }

        AppSkin.NOTHING_MONO -> if (darkTheme) {
            val primary = if (mono) Color(0xFFFFFFFF) else basePrimary
            val primaryFg = if (mono) Color(0xFF050505) else Color.White
            val primaryFlat = if (mono) Color(0xFF202020) else primary.copy(alpha = 0.18f)
            HeroPalette(
                isDark = true,
                isMonochrome = mono,
                skin = skin,
                background = Color(0xFF050505),
                foreground = Color(0xFFFFFFFF),
                foregroundMuted = Color(0xFF9E9E9E),
                foregroundSubtle = Color(0xFF6B6B6B),
                content1 = Color(0xFF111111),
                content2 = Color(0xFF1A1A1A),
                content3 = Color(0xFF262626),
                content4 = Color(0xFF3A3A3A),
                divider = Color(0x26FFFFFF),
                dividerStrong = Color(0x42FFFFFF),
                primary = primary,
                primaryForeground = primaryFg,
                primaryFlat = primaryFlat,
                secondary = Color(0xFFEF4444),
                secondaryForeground = Color.White,
                secondaryFlat = Color(0xFFEF4444).copy(alpha = 0.16f),
                success = Color(0xFF4ADE80),
                successForeground = Color(0xFF052E16),
                successFlat = Color(0xFF4ADE80).copy(alpha = 0.14f),
                warning = Color(0xFFFBBF24),
                warningForeground = Color(0xFF2B1B04),
                warningFlat = Color(0xFFFBBF24).copy(alpha = 0.15f),
                danger = Color(0xFFEF4444),
                dangerForeground = Color.White,
                dangerFlat = Color(0xFFEF4444).copy(alpha = 0.17f),
                default = Color(0xFF242424),
                defaultForeground = Color(0xFFFFFFFF),
                defaultFlat = Color(0xFF1A1A1A),
                ambientGlow = Color(0xFFEF4444),
                ambientGlowSecondary = Color(0xFFFFFFFF),
                dotMatrixAlpha = 0.11f,
                dockBackground = Color(0xEB101010),
                cardTopHighlight = Color.White.copy(alpha = 0.22f),
                cardBottomBorder = Color.White.copy(alpha = 0.06f),
            )
        } else {
            val primary = if (mono) Color(0xFF0A0A0A) else basePrimary
            val primaryFg = Color.White
            val primaryFlat = if (mono) Color(0xFFE7E7E4) else primary.copy(alpha = 0.11f)
            HeroPalette(
                isDark = false,
                isMonochrome = mono,
                skin = skin,
                background = Color(0xFFF2F2F0),
                foreground = Color(0xFF0A0A0A),
                foregroundMuted = Color(0xFF555552),
                foregroundSubtle = Color(0xFF7D7D78),
                content1 = Color(0xFFFFFFFF),
                content2 = Color(0xFFE8E8E5),
                content3 = Color(0xFFDDDDD8),
                content4 = Color(0xFFC8C8C2),
                divider = Color(0xFFDFDFDA),
                dividerStrong = Color(0xFFC4C4BE),
                primary = primary,
                primaryForeground = primaryFg,
                primaryFlat = primaryFlat,
                secondary = Color(0xFFDC2626),
                secondaryForeground = Color.White,
                secondaryFlat = Color(0xFFDC2626).copy(alpha = 0.12f),
                success = Color(0xFF15803D),
                successForeground = Color.White,
                successFlat = Color(0xFF16A34A).copy(alpha = 0.12f),
                warning = Color(0xFFB45309),
                warningForeground = Color.White,
                warningFlat = Color(0xFFD97706).copy(alpha = 0.13f),
                danger = Color(0xFFDC2626),
                dangerForeground = Color.White,
                dangerFlat = Color(0xFFDC2626).copy(alpha = 0.12f),
                default = Color(0xFFDDDDD8),
                defaultForeground = Color(0xFF0A0A0A),
                defaultFlat = Color(0xFFE8E8E5),
                ambientGlow = Color(0xFFEF4444),
                ambientGlowSecondary = Color(0xFF18181B),
                dotMatrixAlpha = 0.08f,
                dockBackground = Color(0xF5FFFFFF),
                cardTopHighlight = Color.Black.copy(alpha = 0.07f),
                cardBottomBorder = Color.Black.copy(alpha = 0.10f),
            )
        }

        AppSkin.TITANIUM_BLUE -> if (darkTheme) {
            val primary = if (mono) Color(0xFFE8F0FF) else basePrimary
            val primaryFg = if (mono) Color(0xFF080C14) else Color.White
            val primaryFlat = if (mono) Color(0xFF1E293D) else primary.copy(alpha = 0.19f)
            HeroPalette(
                isDark = true,
                isMonochrome = mono,
                skin = skin,
                background = Color(0xFF080C14),
                foreground = Color(0xFFF0F5FF),
                foregroundMuted = Color(0xFF94A3B8),
                foregroundSubtle = Color(0xFF64748B),
                content1 = Color(0xFF111723),
                content2 = Color(0xFF1A2233),
                content3 = Color(0xFF242F45),
                content4 = Color(0xFF33415C),
                divider = Color(0x2493C5FD),
                dividerStrong = Color(0x4093C5FD),
                primary = primary,
                primaryForeground = primaryFg,
                primaryFlat = primaryFlat,
                secondary = Color(0xFF60A5FA),
                secondaryForeground = Color(0xFF080C14),
                secondaryFlat = Color(0xFF60A5FA).copy(alpha = 0.18f),
                success = Color(0xFF34D399),
                successForeground = Color(0xFF042F21),
                successFlat = Color(0xFF34D399).copy(alpha = 0.16f),
                warning = Color(0xFFFBBF24),
                warningForeground = Color(0xFF2B1B04),
                warningFlat = Color(0xFFFBBF24).copy(alpha = 0.16f),
                danger = Color(0xFFFB7185),
                dangerForeground = Color.White,
                dangerFlat = Color(0xFFFB7185).copy(alpha = 0.16f),
                default = Color(0xFF242F45),
                defaultForeground = Color(0xFFF0F5FF),
                defaultFlat = Color(0xFF1A2233),
                ambientGlow = Color(0xFF60A5FA),
                ambientGlowSecondary = Color(0xFF38BDF8),
                dotMatrixAlpha = 0f,
                dockBackground = Color(0xE8101725),
                cardTopHighlight = Color(0xFFBFDBFE).copy(alpha = 0.22f),
                cardBottomBorder = Color(0xFF60A5FA).copy(alpha = 0.06f),
            )
        } else {
            val primary = if (mono) Color(0xFF0F172A) else basePrimary
            val primaryFg = Color.White
            val primaryFlat = if (mono) Color(0xFFE2E8F0) else primary.copy(alpha = 0.12f)
            HeroPalette(
                isDark = false,
                isMonochrome = mono,
                skin = skin,
                background = Color(0xFFEEF2F8),
                foreground = Color(0xFF0F172A),
                foregroundMuted = Color(0xFF475569),
                foregroundSubtle = Color(0xFF64748B),
                content1 = Color(0xFFFFFFFF),
                content2 = Color(0xFFE3E9F4),
                content3 = Color(0xFFD5DFEE),
                content4 = Color(0xFFBCC9DF),
                divider = Color(0xFFD9E2F0),
                dividerStrong = Color(0xFFBAC8DF),
                primary = primary,
                primaryForeground = primaryFg,
                primaryFlat = primaryFlat,
                secondary = Color(0xFF2563EB),
                secondaryForeground = Color.White,
                secondaryFlat = Color(0xFF2563EB).copy(alpha = 0.12f),
                success = Color(0xFF15803D),
                successForeground = Color.White,
                successFlat = Color(0xFF16A34A).copy(alpha = 0.12f),
                warning = Color(0xFFB45309),
                warningForeground = Color.White,
                warningFlat = Color(0xFFD97706).copy(alpha = 0.13f),
                danger = Color(0xFFE11D48),
                dangerForeground = Color.White,
                dangerFlat = Color(0xFFE11D48).copy(alpha = 0.12f),
                default = Color(0xFFD5DFEE),
                defaultForeground = Color(0xFF0F172A),
                defaultFlat = Color(0xFFE3E9F4),
                ambientGlow = Color(0xFF3B82F6),
                ambientGlowSecondary = Color(0xFF0EA5E9),
                dotMatrixAlpha = 0f,
                dockBackground = Color(0xF5FFFFFF),
                cardTopHighlight = Color(0xFF1E3A8A).copy(alpha = 0.06f),
                cardBottomBorder = Color(0xFF1E3A8A).copy(alpha = 0.09f),
            )
        }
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
