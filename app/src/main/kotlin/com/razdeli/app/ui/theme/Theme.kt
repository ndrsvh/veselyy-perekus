package com.razdeli.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private val DarkMaterialScheme = darkColorScheme(
    primary = RazdeliDarkColors.accent,
    onPrimary = RazdeliDarkColors.text,
    background = RazdeliDarkColors.bg,
    onBackground = RazdeliDarkColors.text,
    surface = RazdeliDarkColors.surface1,
    onSurface = RazdeliDarkColors.text,
    surfaceVariant = RazdeliDarkColors.surface2,
    onSurfaceVariant = RazdeliDarkColors.text2,
    outline = RazdeliDarkColors.hairlineStrong,
    error = RazdeliDarkColors.neg,
)

private val LightMaterialScheme = lightColorScheme(
    primary = RazdeliLightColors.accent,
    onPrimary = RazdeliLightColors.surface1,
    background = RazdeliLightColors.bg,
    onBackground = RazdeliLightColors.text,
    surface = RazdeliLightColors.surface1,
    onSurface = RazdeliLightColors.text,
    surfaceVariant = RazdeliLightColors.surface2,
    onSurfaceVariant = RazdeliLightColors.text2,
    outline = RazdeliLightColors.hairlineStrong,
    error = RazdeliLightColors.neg,
)

@Composable
fun RazdeliTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val razdeliColors = if (darkTheme) RazdeliDarkColors else RazdeliLightColors
    val materialScheme = if (darkTheme) DarkMaterialScheme else LightMaterialScheme

    CompositionLocalProvider(LocalRazdeliColors provides razdeliColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = Typography,
            content = content,
        )
    }
}
