package com.razdeli.app.data

import android.content.Context
import com.razdeli.app.ui.heroui.HeroAccentPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class AppSkin(val label: String, val subtitle: String) {
    OBSIDIAN_PAPER("Obsidian и Бумага", "OLED ночью и тёплая бумага днём"),
    NOTHING_MONO("Nothing Mono", "Чистый монохром, сетка точек, алый акцент"),
    TITANIUM_BLUE("Titanium Blue", "Глубокий графит и холодный титановый блик"),
}

enum class HomeHeroStyle(val label: String) {
    TITANIUM_CARD("Титановая карта"),
    EDITORIAL_GLOW("Чистая сцена"),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appSkin: AppSkin = AppSkin.OBSIDIAN_PAPER,
    val homeHeroStyle: HomeHeroStyle = HomeHeroStyle.TITANIUM_CARD,
    val dynamicColor: Boolean = false,
    val heroAccent: HeroAccentPreset = HeroAccentPreset.ZINC,
    val roundTransfersTo10: Boolean = false,
    val smartHabitsEnabled: Boolean = true,
    val relaySyncEnabled: Boolean = true,
    val lanSyncEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val archivedGroupIds: Set<String> = emptySet(),
    val relayUrls: List<String> = AppPreferences.DEFAULT_RELAYS,
)

class AppPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("razdeli_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings {
        val themeStr = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name)
        val theme = runCatching { ThemeMode.valueOf(themeStr ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
        val rawRelays = prefs.getString(KEY_RELAY_URLS, null)
        val relays = if (rawRelays.isNullOrBlank()) {
            DEFAULT_RELAYS
        } else {
            rawRelays.split("\n")
                .map { it.trim() }
                .filter { it.startsWith("wss://") || it.startsWith("ws://") }
                .distinct()
                .ifEmpty { DEFAULT_RELAYS }
        }
        val accentStr = prefs.getString(KEY_HERO_ACCENT, HeroAccentPreset.ZINC.name)
        val accent = runCatching { HeroAccentPreset.valueOf(accentStr ?: HeroAccentPreset.ZINC.name) }
            .getOrDefault(HeroAccentPreset.ZINC)
        val skinStr = prefs.getString(KEY_APP_SKIN, AppSkin.OBSIDIAN_PAPER.name)
        val skin = runCatching { AppSkin.valueOf(skinStr ?: AppSkin.OBSIDIAN_PAPER.name) }
            .getOrDefault(AppSkin.OBSIDIAN_PAPER)
        val heroStyleStr = prefs.getString(KEY_HOME_HERO_STYLE, HomeHeroStyle.TITANIUM_CARD.name)
        val heroStyle = runCatching { HomeHeroStyle.valueOf(heroStyleStr ?: HomeHeroStyle.TITANIUM_CARD.name) }
            .getOrDefault(HomeHeroStyle.TITANIUM_CARD)
        return AppSettings(
            themeMode = theme,
            appSkin = skin,
            homeHeroStyle = heroStyle,
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
            heroAccent = accent,
            roundTransfersTo10 = prefs.getBoolean(KEY_ROUND_10, false),
            smartHabitsEnabled = prefs.getBoolean(KEY_SMART_HABITS, true),
            relaySyncEnabled = prefs.getBoolean(KEY_RELAY_SYNC_ENABLED, true),
            lanSyncEnabled = prefs.getBoolean(KEY_LAN_SYNC_ENABLED, true),
            notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true),
            archivedGroupIds = prefs.getStringSet(KEY_ARCHIVED_GROUPS, emptySet()).orEmpty().toSet(),
            relayUrls = relays,
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setAppSkin(skin: AppSkin) {
        prefs.edit().putString(KEY_APP_SKIN, skin.name).apply()
        _settings.value = _settings.value.copy(appSkin = skin)
    }

    fun setHomeHeroStyle(style: HomeHeroStyle) {
        prefs.edit().putString(KEY_HOME_HERO_STYLE, style.name).apply()
        _settings.value = _settings.value.copy(homeHeroStyle = style)
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _settings.value = _settings.value.copy(dynamicColor = enabled)
    }

    fun setHeroAccent(accent: HeroAccentPreset) {
        prefs.edit().putString(KEY_HERO_ACCENT, accent.name).apply()
        _settings.value = _settings.value.copy(heroAccent = accent)
    }

    fun setRoundTransfersTo10(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ROUND_10, enabled).apply()
        _settings.value = _settings.value.copy(roundTransfersTo10 = enabled)
    }

    fun setSmartHabitsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SMART_HABITS, enabled).apply()
        _settings.value = _settings.value.copy(smartHabitsEnabled = enabled)
    }

    fun setRelaySyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RELAY_SYNC_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(relaySyncEnabled = enabled)
    }

    fun setLanSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LAN_SYNC_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(lanSyncEnabled = enabled)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(notificationsEnabled = enabled)
    }

    fun toggleGroupArchived(groupId: String, archived: Boolean) {
        val next = LinkedHashSet(_settings.value.archivedGroupIds)
        if (archived) next.add(groupId) else next.remove(groupId)
        prefs.edit().putStringSet(KEY_ARCHIVED_GROUPS, next).apply()
        _settings.value = _settings.value.copy(archivedGroupIds = next)
    }

    fun setRelayUrls(urls: List<String>) {
        val cleaned = urls.map { it.trim().trimEnd('/') }
            .filter { it.startsWith("wss://") || it.startsWith("ws://") }
            .distinct()
        val finalUrls = cleaned.ifEmpty { DEFAULT_RELAYS }
        prefs.edit().putString(KEY_RELAY_URLS, finalUrls.joinToString("\n")).apply()
        _settings.value = _settings.value.copy(relayUrls = finalUrls)
    }

    fun resetRelayUrls() = setRelayUrls(DEFAULT_RELAYS)

    fun getLastRelaySyncAtMs(): Long = prefs.getLong(KEY_LAST_RELAY_SYNC_MS, 0L)

    fun setLastRelaySyncAtMs(tsMs: Long) {
        prefs.edit().putLong(KEY_LAST_RELAY_SYNC_MS, tsMs).apply()
    }

    /** Метка времени последнего полученного события с релеев для группы (в секундах Unix). */
    fun getRelayCursorSec(groupId: String): Long =
        prefs.getLong(KEY_RELAY_CURSOR_PREFIX + groupId, 0L)

    fun setRelayCursorSec(groupId: String, epochSec: Long) {
        val current = getRelayCursorSec(groupId)
        if (epochSec > current) {
            prefs.edit().putLong(KEY_RELAY_CURSOR_PREFIX + groupId, epochSec).apply()
        }
    }

    /** Префиксы eventId (16 hex), уже успешно отправленные в Nostr-релеи для группы. */
    fun getPushedRelayEventPrefixes(groupId: String): Set<String> =
        prefs.getStringSet(KEY_PUSHED_PREFIXES_PREFIX + groupId, emptySet()).orEmpty().toSet()

    fun addPushedRelayEventPrefixes(groupId: String, prefixes: Collection<String>) {
        if (prefixes.isEmpty()) return
        val merged = LinkedHashSet(getPushedRelayEventPrefixes(groupId))
        merged.addAll(prefixes)
        prefs.edit().putStringSet(KEY_PUSHED_PREFIXES_PREFIX + groupId, merged).apply()
    }

    fun clearGroupSyncMetadata(groupId: String) {
        prefs.edit()
            .remove(KEY_RELAY_CURSOR_PREFIX + groupId)
            .remove(KEY_PUSHED_PREFIXES_PREFIX + groupId)
            .apply()
    }

    companion object {
        val DEFAULT_RELAYS = listOf(
            "wss://relay.damus.io",
            "wss://nos.lol",
            "wss://relay.primal.net",
        )

        private const val KEY_THEME = "theme_mode"
        private const val KEY_APP_SKIN = "app_skin"
        private const val KEY_HOME_HERO_STYLE = "home_hero_style"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_HERO_ACCENT = "hero_accent"
        private const val KEY_ROUND_10 = "round_10"
        private const val KEY_SMART_HABITS = "smart_habits"
        private const val KEY_RELAY_SYNC_ENABLED = "relay_sync_enabled"
        private const val KEY_LAN_SYNC_ENABLED = "lan_sync_enabled"
        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_ARCHIVED_GROUPS = "archived_groups"
        private const val KEY_RELAY_URLS = "relay_urls"
        private const val KEY_LAST_RELAY_SYNC_MS = "last_relay_sync_ms"
        private const val KEY_RELAY_CURSOR_PREFIX = "relay_cursor_"
        private const val KEY_PUSHED_PREFIXES_PREFIX = "relay_pushed_"
    }
}
