package com.razdeli.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class RazdeliColors(
    val isDark: Boolean,
    val bg: Color,
    val surface1: Color,
    val surface2: Color,
    val surface3: Color,
    val glassPill: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val specular: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val ctaBg: Color,
    val ctaText: Color,
    val accent: Color,
    val accentOnContainer: Color,
    val accentSoft: Color,
    val accentRing: Color,
    val pos: Color,
    val posSoft: Color,
    val neg: Color,
    val negSoft: Color,
    val warn: Color,
    val warnSoft: Color,
)

/**
 * Material 3 Expressive Dark:
 * глубокий графитово-черничный фон, выразительные тональные контейнеры
 * и высококонтрастный лавандово-индиго акцент.
 */
val RazdeliDarkColors = RazdeliColors(
    isDark = true,
    bg = Color(0xFF0C0D11),
    surface1 = Color(0xFF15171F),
    surface2 = Color(0xFF1E212C),
    surface3 = Color(0xFF292D3C),
    glassPill = Color(0xF0191C26),
    hairline = Color(0x17FFFFFF),
    hairlineStrong = Color(0x2BFFFFFF),
    specular = Color(0x24FFFFFF),
    text = Color(0xFFF6F6FA),
    text2 = Color(0xFFA0A4B5),
    text3 = Color(0xFF686D7E),
    ctaBg = Color(0xFFBAC2FF),
    ctaText = Color(0xFF121636),
    accent = Color(0xFF8C96FF),
    accentOnContainer = Color(0xFFE4E6FF),
    accentSoft = Color(0x2E7B86FF),
    accentRing = Color(0x808C96FF),
    pos = Color(0xFF5EE896),
    posSoft = Color(0x245EE896),
    neg = Color(0xFFFF7575),
    negSoft = Color(0x24FF7575),
    warn = Color(0xFFFFC857),
    warnSoft = Color(0x26FFC857),
)

/**
 * Material 3 Expressive Light:
 * тёплая лавандово-фарфоровая основа, чистые белые карточки и сочный индиго.
 */
val RazdeliLightColors = RazdeliColors(
    isDark = false,
    bg = Color(0xFFF4F3FA),
    surface1 = Color(0xFFFFFFFF),
    surface2 = Color(0xFFECEAF6),
    surface3 = Color(0xFFE0DDF0),
    glassPill = Color(0xF5FFFFFF),
    hairline = Color(0x1417192E),
    hairlineStrong = Color(0x2617192E),
    specular = Color(0xF5FFFFFF),
    text = Color(0xFF141521),
    text2 = Color(0xFF5D6075),
    text3 = Color(0xFF9396AA),
    ctaBg = Color(0xFF4C57E5),
    ctaText = Color(0xFFFFFFFF),
    accent = Color(0xFF4C57E5),
    accentOnContainer = Color(0xFF1E2475),
    accentSoft = Color(0x1C4C57E5),
    accentRing = Color(0x664C57E5),
    pos = Color(0xFF139A4B),
    posSoft = Color(0x1A139A4B),
    neg = Color(0xFFDE3B40),
    negSoft = Color(0x17DE3B40),
    warn = Color(0xFFC97A00),
    warnSoft = Color(0x1EC97A00),
)

val LocalRazdeliColors = staticCompositionLocalOf { RazdeliDarkColors }

val AvatarPaletteHex = listOf(
    "#006FEE",
    "#7828C8",
    "#17C964",
    "#F5A524",
    "#F31260",
    "#06B6D4",
    "#6366F1",
    "#EC4899",
)
