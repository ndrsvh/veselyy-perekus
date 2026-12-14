package com.razdeli.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val roundTransfersTo10: Boolean = false,
    val smartHabitsEnabled: Boolean = true,
)

class AppPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("razdeli_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings {
        val themeStr = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name)
        val theme = runCatching { ThemeMode.valueOf(themeStr ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
        return AppSettings(
            themeMode = theme,
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
            roundTransfersTo10 = prefs.getBoolean(KEY_ROUND_10, false),
            smartHabitsEnabled = prefs.getBoolean(KEY_SMART_HABITS, true),
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _settings.value = _settings.value.copy(dynamicColor = enabled)
    }

    fun setRoundTransfersTo10(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ROUND_10, enabled).apply()
        _settings.value = _settings.value.copy(roundTransfersTo10 = enabled)
    }

    fun setSmartHabitsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SMART_HABITS, enabled).apply()
        _settings.value = _settings.value.copy(smartHabitsEnabled = enabled)
    }

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_ROUND_10 = "round_10"
        private const val KEY_SMART_HABITS = "smart_habits"
    }
}
