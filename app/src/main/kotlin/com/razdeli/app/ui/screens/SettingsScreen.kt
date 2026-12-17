package com.razdeli.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.data.AppSettings
import com.razdeli.app.data.AppSkin
import com.razdeli.app.data.AvatarEmojiOptions
import com.razdeli.app.data.AvatarSpec
import com.razdeli.app.data.HomeHeroStyle
import com.razdeli.app.data.LocalAvatarPhotoStore
import com.razdeli.app.data.LocalProfile
import com.razdeli.app.data.SbpBankPresets
import com.razdeli.app.data.ThemeMode
import com.razdeli.app.ocr.LocalModelManager
import com.razdeli.app.ocr.LocalModelStatus
import com.razdeli.app.ocr.LocalModelUiState
import com.razdeli.app.sync.AppUpdateState
import com.razdeli.app.sync.LanSyncState
import com.razdeli.app.sync.RelaySyncState
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.parseHexColor
import com.razdeli.app.ui.heroui.HeroAccentPreset
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroChip
import com.razdeli.app.ui.heroui.HeroChipVariant
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroInput
import com.razdeli.app.ui.heroui.HeroRadius
import com.razdeli.app.ui.heroui.HeroSwitch
import com.razdeli.app.ui.heroui.HeroTabs
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.app.ui.theme.AvatarPaletteHex

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    profile: LocalProfile?,
    settings: AppSettings,
    localModelState: LocalModelUiState,
    relaySyncState: RelaySyncState = RelaySyncState(),
    lanSyncState: LanSyncState = LanSyncState(),
    appUpdateState: AppUpdateState = AppUpdateState(1, "1.0"),
    onBack: () -> Unit,
    onUpdateProfile: (name: String, avatarSpecEncoded: String) -> Unit,
    onUpdateSbp: (phone: String?, bank: String?) -> Unit = { _, _ -> },
    onCopyToast: (String) -> Unit = {},
    onPickProfilePhoto: (Uri) -> Unit,
    onDeleteProfilePhoto: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAppSkin: (AppSkin) -> Unit = {},
    onSetHomeHeroStyle: (HomeHeroStyle) -> Unit = {},
    onSetHeroAccent: (HeroAccentPreset) -> Unit = {},
    onSetRoundTo10: (Boolean) -> Unit,
    onSetSmartHabits: (Boolean) -> Unit,
    onSetRelaySyncEnabled: (Boolean) -> Unit = {},
    onSetLanSyncEnabled: (Boolean) -> Unit = {},
    onSetNotificationsEnabled: (Boolean) -> Unit = {},
    onUpdateRelayUrls: (List<String>) -> Unit = {},
    onResetRelayUrls: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onOpenAiSheet: () -> Unit,
    onExportFile: () -> Unit,
    onImportFile: () -> Unit,
) {
    val hero = HeroTheme.colors
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showProfileEditor by remember { mutableStateOf(false) }
    var showSbpEditor by remember { mutableStateOf(false) }
    var showRelaysDialog by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onSetNotificationsEnabled(granted)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = hero.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = "Настройки",
                        fontWeight = FontWeight.Bold,
                        color = hero.foreground,
                    )
                },
                navigationIcon = {
                    Box(modifier = Modifier.padding(start = 8.dp)) {
                        HeroIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Назад",
                            onClick = onBack,
                            variant = HeroButtonVariant.FLAT,
                            size = 38.dp,
                            shape = CircleShape,
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = hero.background,
                    scrolledContainerColor = hero.content1,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Профиль пользователя (HeroCard)
            if (profile != null) {
                item(key = "profile_card") {
                    HeroCard(
                        onClick = { showProfileEditor = true },
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                MemberAvatar(
                                    name = profile.displayName,
                                    colorHex = profile.avatarColorHex,
                                    size = 56.dp,
                                    memberId = profile.memberId,
                                    previewOnClick = true,
                                    onPreviewEditClick = { showProfileEditor = true },
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = profile.displayName,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = hero.foreground,
                                    )
                                    Text(
                                        text = "Изменить имя, фото, аватарку и СБП",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = hero.foregroundMuted,
                                    )
                                }
                            }
                            HeroIconButton(
                                icon = Icons.Rounded.Edit,
                                contentDescription = "Редактировать профиль",
                                onClick = { showProfileEditor = true },
                                color = HeroColor.PRIMARY,
                                variant = HeroButtonVariant.FLAT,
                                size = 38.dp,
                                iconSize = 18.dp,
                            )
                        }
                    }
                }

                // Отдельная заметная карточка реквизитов СБП прямо под профилем
                item(key = "sbp_card") {
                    val mySpec = remember(profile.avatarColorHex) { AvatarSpec.parse(profile.avatarColorHex) }
                    val sbpBadge = mySpec.formatSbpBadge()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroSectionLabel("Реквизиты для переводов (СБП)")
                        HeroCard(
                            onClick = { showSbpEditor = true },
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (sbpBadge != null) hero.successFlat else hero.content2),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AccountBalance,
                                            contentDescription = null,
                                            tint = if (sbpBadge != null) hero.success else hero.foregroundMuted,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = sbpBadge ?: "Реквизиты не указаны",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = hero.foreground,
                                        )
                                        Text(
                                            text = if (sbpBadge != null) {
                                                "Видны друзьям во «Взаиморасчётах» и на PNG-карточке"
                                            } else {
                                                "Укажите телефон и банк, чтобы друзья видели, куда переводить"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = hero.foregroundMuted,
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (sbpBadge != null) {
                                        HeroIconButton(
                                            icon = Icons.Rounded.ContentCopy,
                                            contentDescription = "Скопировать реквизиты",
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                val value = mySpec.sbpPhone?.ifBlank { null } ?: sbpBadge
                                                cm?.setPrimaryClip(ClipData.newPlainText("Мои СБП", value))
                                                onCopyToast("Скопировали ваши реквизиты СБП")
                                            },
                                            size = 36.dp,
                                            iconSize = 17.dp,
                                            variant = HeroButtonVariant.FLAT,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = hero.foregroundSubtle,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Внешний вид (Дизайнерские скины, стиль главного экрана, тема и акцент)
            item(key = "appearance_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroSectionLabel("Внешний вид")
                    HeroCard(contentPadding = PaddingValues(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            // 1. Скин оформления
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Скин интерфейса",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = hero.foreground,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AppSkin.entries.forEach { skinOption ->
                                        val selected = settings.appSkin == skinOption
                                        val previewBg = when (skinOption) {
                                            AppSkin.OBSIDIAN_PAPER -> if (hero.isDark) Color(0xFF000000) else Color(0xFFF7F6F2)
                                            AppSkin.NOTHING_MONO -> if (hero.isDark) Color(0xFF050505) else Color(0xFFF2F2F0)
                                            AppSkin.TITANIUM_BLUE -> if (hero.isDark) Color(0xFF080C14) else Color(0xFFEEF2F8)
                                        }
                                        val previewCard = when (skinOption) {
                                            AppSkin.OBSIDIAN_PAPER -> if (hero.isDark) Color(0xFF141418) else Color(0xFFFFFFFF)
                                            AppSkin.NOTHING_MONO -> if (hero.isDark) Color(0xFF141414) else Color(0xFFFFFFFF)
                                            AppSkin.TITANIUM_BLUE -> if (hero.isDark) Color(0xFF162033) else Color(0xFFFFFFFF)
                                        }
                                        val previewDot = when (skinOption) {
                                            AppSkin.OBSIDIAN_PAPER -> if (hero.isDark) Color(0xFF34D399) else Color(0xFFD97706)
                                            AppSkin.NOTHING_MONO -> Color(0xFFEF4444)
                                            AppSkin.TITANIUM_BLUE -> Color(0xFF60A5FA)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(HeroRadius.Medium),
                                            color = if (selected) hero.primaryFlat else hero.content2,
                                            border = BorderStroke(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) hero.primary else hero.divider,
                                            ),
                                            onClick = { onSetAppSkin(skinOption) },
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                // Мини-превью палитры скина
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(previewBg)
                                                        .border(1.dp, hero.dividerStrong, RoundedCornerShape(10.dp))
                                                        .padding(5.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(previewCard)
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(2.dp)
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(previewDot)
                                                    )
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                                ) {
                                                    Text(
                                                        text = skinOption.label,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = hero.foreground,
                                                    )
                                                    Text(
                                                        text = skinOption.subtitle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = hero.foregroundMuted,
                                                    )
                                                }
                                                if (selected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(hero.primary),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = hero.primaryForeground,
                                                            modifier = Modifier.size(14.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = hero.divider)

                            // 2. Режим главного экрана (Титановая карта / Чистая сцена)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Главный блок комнаты",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = hero.foreground,
                                )
                                val heroStyles = listOf(HomeHeroStyle.TITANIUM_CARD, HomeHeroStyle.EDITORIAL_GLOW)
                                HeroTabs(
                                    tabs = heroStyles.map { it.label },
                                    selectedIndex = heroStyles.indexOf(settings.homeHeroStyle).coerceAtLeast(0),
                                    onSelect = { onSetHomeHeroStyle(heroStyles[it]) },
                                )
                            }

                            HorizontalDivider(color = hero.divider)

                            // 3. Режим светлой/тёмной темы
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Тема оформления",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = hero.foreground,
                                )
                                val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
                                HeroTabs(
                                    tabs = listOf("Система", "Светлая", "Тёмная"),
                                    selectedIndex = modes.indexOf(settings.themeMode).coerceAtLeast(0),
                                    onSelect = { onSetThemeMode(modes[it]) },
                                )
                            }

                            HorizontalDivider(color = hero.divider)

                            // 4. Акцентный цвет
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Акцентный цвет",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = hero.foreground,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HeroAccentPreset.entries.forEach { preset ->
                                        val selected = settings.heroAccent == preset
                                        val swatchColor = Color(if (hero.isDark) preset.darkHex else preset.lightHex)
                                        Surface(
                                            shape = RoundedCornerShape(HeroRadius.Medium),
                                            color = if (selected) hero.primaryFlat else hero.content2,
                                            border = androidx.compose.foundation.BorderStroke(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) hero.primary else hero.divider,
                                            ),
                                            onClick = { onSetHeroAccent(preset) },
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .background(swatchColor)
                                                        .border(1.dp, hero.dividerStrong, CircleShape),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (selected) {
                                                        Icon(
                                                            Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = if (preset == HeroAccentPreset.ZINC && hero.isDark) Color.Black else Color.White,
                                                            modifier = Modifier.size(11.dp),
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (selected) hero.primary else hero.foreground,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Распознавание и расчёты
            item(key = "smart_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroSectionLabel("Распознавание и расчёты")
                    HeroCard(contentPadding = PaddingValues(0.dp)) {
                        val aiSubtitle = when (localModelState.status) {
                            LocalModelStatus.READY -> if (localModelState.enabled) {
                                "${localModelState.modelName} активна (${LocalModelManager.formatGb(localModelState.installedSizeBytes)})"
                            } else {
                                "${localModelState.modelName} установлена, но выключена"
                            }
                            LocalModelStatus.DOWNLOADING -> "Загружается: ${(localModelState.progress * 100).toInt()}%"
                            else -> "Gemma 4 E2B не загружена, работает быстрый OCR"
                        }
                        HeroSettingsActionRow(
                            icon = Icons.Rounded.AutoAwesome,
                            iconColor = hero.secondary,
                            iconBg = hero.secondaryFlat,
                            title = "Локальный ИИ для чеков",
                            subtitle = aiSubtitle,
                            onClick = onOpenAiSheet,
                        )
                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                        HeroSettingsToggleRow(
                            icon = Icons.Rounded.Psychology,
                            iconColor = hero.primary,
                            iconBg = hero.primaryFlat,
                            title = "Умная разметка по истории",
                            subtitle = "Предлагать, кто обычно берёт знакомые позиции",
                            checked = settings.smartHabitsEnabled,
                            onCheckedChange = onSetSmartHabits,
                        )
                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                        HeroSettingsToggleRow(
                            icon = Icons.Rounded.RoundedCorner,
                            iconColor = hero.success,
                            iconBg = hero.successFlat,
                            title = "Округлять переводы до 10 ₽",
                            subtitle = "Включать округление по умолчанию при закрытии долгов",
                            checked = settings.roundTransfersTo10,
                            onCheckedChange = onSetRoundTo10,
                            switchColor = HeroColor.SUCCESS,
                        )
                    }
                }
            }

            // Синхронизация (P2P и релеи)
            item(key = "sync_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroSectionLabel("Синхронизация (P2P и релеи)")
                    HeroCard(contentPadding = PaddingValues(0.dp)) {
                        val relaySubtitle = when {
                            !settings.relaySyncEnabled -> "Выключено, обмен только рядом или файлом"
                            relaySyncState.syncing -> "Идёт синхронизация с релеями…"
                            relaySyncState.lastError != null -> relaySyncState.lastError
                            relaySyncState.reachableRelays > 0 -> "Подключено релеев: ${relaySyncState.reachableRelays} из ${relaySyncState.totalRelays} (AES-256-GCM)"
                            else -> "Асинхронный E2EE-обмен через открытые Nostr-релеи"
                        }
                        HeroSettingsToggleRow(
                            icon = Icons.Rounded.CloudSync,
                            iconColor = hero.success,
                            iconBg = hero.successFlat,
                            title = "Авто-синк через E2EE-релеи",
                            subtitle = relaySubtitle,
                            checked = settings.relaySyncEnabled,
                            onCheckedChange = onSetRelaySyncEnabled,
                            switchColor = HeroColor.SUCCESS,
                        )
                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))

                        val lanSubtitle = when {
                            !settings.lanSyncEnabled -> "Выключено"
                            lanSyncState.peers.isNotEmpty() -> "Найдено друзей в этом Wi-Fi: ${lanSyncState.peers.size}"
                            lanSyncState.running -> "Ищет друзей в локальной сети (mDNS)"
                            else -> "Прямой обмен в одном Wi-Fi без интернета"
                        }
                        HeroSettingsToggleRow(
                            icon = Icons.Rounded.Wifi,
                            iconColor = hero.secondary,
                            iconBg = hero.secondaryFlat,
                            title = "Локальный Wi-Fi (mDNS)",
                            subtitle = lanSubtitle,
                            checked = settings.lanSyncEnabled,
                            onCheckedChange = onSetLanSyncEnabled,
                            switchColor = HeroColor.SECONDARY,
                        )
                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))

                        HeroSettingsToggleRow(
                            icon = Icons.Rounded.NotificationsActive,
                            iconColor = hero.primary,
                            iconBg = hero.primaryFlat,
                            title = "Уведомления о чеках и переводах",
                            subtitle = "Локальные пуши при фоновом синке от друзей",
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !com.razdeli.app.sync.SyncNotificationHelper.hasPermission(context)
                                ) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onSetNotificationsEnabled(enable)
                                }
                            },
                            switchColor = HeroColor.PRIMARY,
                        )
                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))

                        val relayCountLabel = when {
                            settings.relayUrls.size % 100 in 11..14 -> "${settings.relayUrls.size} адресов"
                            settings.relayUrls.size % 10 == 1 -> "${settings.relayUrls.size} адрес"
                            settings.relayUrls.size % 10 in 2..4 -> "${settings.relayUrls.size} адреса"
                            else -> "${settings.relayUrls.size} адресов"
                        }
                        HeroSettingsActionRow(
                            icon = Icons.Rounded.Dns,
                            iconColor = hero.primary,
                            iconBg = hero.primaryFlat,
                            title = "Список Nostr-релеев",
                            subtitle = "$relayCountLabel (можно добавить свой релей)",
                            onClick = { showRelaysDialog = true },
                        )
                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                        HeroSettingsActionRow(
                            icon = Icons.Rounded.Sync,
                            iconColor = hero.primary,
                            iconBg = hero.primaryFlat,
                            title = "Синхронизировать сейчас",
                            subtitle = if (relaySyncState.syncing) "Обмен данными…" else "Проверить обновления по всем комнатам",
                            onClick = onSyncNow,
                        )
                    }
                }
            }

            // Обновления приложения через Nostr-релей (OTA без бэкенда)
            item(key = "ota_updates_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroSectionLabel("Обновления через Nostr-релей")
                    HeroCard(contentPadding = PaddingValues(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (hero.isMonochrome) hero.content2 else hero.primaryFlat)
                                            .then(
                                                if (hero.isMonochrome) Modifier.border(1.dp, hero.divider, RoundedCornerShape(10.dp)) else Modifier
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            tint = if (hero.isMonochrome) hero.foreground else hero.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "Весёлый перекус v${appUpdateState.currentVersionName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = hero.foreground,
                                        )
                                        Text(
                                            text = appUpdateState.errorText
                                                ?: appUpdateState.statusText
                                                ?: "Проверка подписанных релизов без бэкенда",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (appUpdateState.errorText != null) hero.danger else hero.foregroundMuted,
                                        )
                                    }
                                }
                                HeroChip(
                                    text = if (appUpdateState.hasUpdate) "Новое" else "Актуально",
                                    color = if (appUpdateState.hasUpdate) HeroColor.PRIMARY else HeroColor.SUCCESS,
                                    variant = HeroChipVariant.FLAT,
                                )
                            }

                            val rel = appUpdateState.availableRelease
                            if (appUpdateState.hasUpdate && rel != null) {
                                Surface(
                                    shape = RoundedCornerShape(HeroRadius.Medium),
                                    color = hero.content2,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, hero.divider),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                Icons.Rounded.VerifiedUser,
                                                contentDescription = null,
                                                tint = hero.success,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = "Версия ${rel.versionName} (подпись BIP-340 подтверждена)",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = hero.foreground,
                                            )
                                        }
                                        if (rel.changelog.isNotBlank()) {
                                            Text(
                                                text = rel.changelog,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = hero.foregroundMuted,
                                            )
                                        }
                                    }
                                }
                            }

                            if (appUpdateState.downloading) {
                                LinearProgressIndicator(
                                    progress = { appUpdateState.downloadProgress },
                                    color = hero.primary,
                                    trackColor = hero.content2,
                                    strokeCap = StrokeCap.Round,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {},
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HeroButton(
                                    onClick = onCheckForUpdates,
                                    loading = appUpdateState.checking,
                                    enabled = !appUpdateState.downloading,
                                    color = HeroColor.DEFAULT,
                                    variant = HeroButtonVariant.FLAT,
                                    height = 42.dp,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Проверить обновления", style = MaterialTheme.typography.labelLarge)
                                }
                                if (appUpdateState.hasUpdate) {
                                    HeroButton(
                                        onClick = onInstallUpdate,
                                        loading = appUpdateState.downloading,
                                        color = HeroColor.PRIMARY,
                                        variant = HeroButtonVariant.SHADOW,
                                        height = 42.dp,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Установить", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Резервная копия
            item(key = "backup_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroSectionLabel("Резервная копия и обмен")
                    HeroCard(contentPadding = PaddingValues(0.dp)) {
                        HeroSettingsActionRow(
                            icon = Icons.Rounded.Share,
                            iconColor = hero.primary,
                            iconBg = hero.primaryFlat,
                            title = "Экспорт комнаты в .razdeli",
                            subtitle = "Отправить историю текущей комнаты файлом в мессенджер",
                            onClick = onExportFile,
                        )
                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                        HeroSettingsActionRow(
                            icon = Icons.Rounded.FileDownload,
                            iconColor = hero.success,
                            iconBg = hero.successFlat,
                            title = "Импорт файла .razdeli",
                            subtitle = "Открыть комнату или подгрузить новые чеки из файла",
                            onClick = onImportFile,
                        )
                    }
                }
            }

            item(key = "about_footer") {
                Text(
                    text = "Весёлый перекус ${appUpdateState.currentVersionName}\n100% локально и децентрализованно, без серверов и подписок",
                    style = MaterialTheme.typography.bodySmall,
                    color = hero.foregroundSubtle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                )
            }
        }
    }

    if (showProfileEditor && profile != null) {
        AvatarEditorSheet(
            title = "Мой профиль",
            memberId = profile.memberId,
            initialName = profile.displayName,
            initialAvatarEncoded = profile.avatarColorHex,
            onDismiss = { showProfileEditor = false },
            onSave = { name, encoded ->
                onUpdateProfile(name, encoded)
                showProfileEditor = false
            },
            onPickPhoto = onPickProfilePhoto,
            onDeletePhoto = onDeleteProfilePhoto,
        )
    }

    if (showSbpEditor && profile != null) {
        val mySpec = remember(profile.avatarColorHex) { AvatarSpec.parse(profile.avatarColorHex) }
        SbpEditorSheet(
            title = "Мои реквизиты СБП",
            subtitle = "Синхронизируются во всех комнатах и показываются друзьям на экране «Взаиморасчёты».",
            initialPhone = mySpec.sbpPhone.orEmpty(),
            initialBank = mySpec.sbpBank.orEmpty(),
            onDismiss = { showSbpEditor = false },
            onSave = { phone, bank ->
                onUpdateSbp(phone, bank)
                showSbpEditor = false
            },
        )
    }

    if (showRelaysDialog) {
        RelayListEditorDialog(
            relays = settings.relayUrls,
            onDismiss = { showRelaysDialog = false },
            onSave = { updated ->
                onUpdateRelayUrls(updated)
                showRelaysDialog = false
            },
            onReset = {
                onResetRelayUrls()
                showRelaysDialog = false
            },
        )
    }
}

@Composable
private fun HeroSectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = HeroTheme.colors.foregroundMuted,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun HeroSettingsActionRow(
    icon: ImageVector,
    iconColor: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val hero = HeroTheme.colors
    val resolvedBg = if (hero.isMonochrome) hero.content2 else iconBg
    val resolvedTint = if (hero.isMonochrome) hero.foreground else iconColor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(resolvedBg)
                .then(
                    if (hero.isMonochrome) Modifier.border(1.dp, hero.divider, RoundedCornerShape(10.dp)) else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = hero.foregroundMuted)
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = hero.foregroundSubtle,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun HeroSettingsToggleRow(
    icon: ImageVector,
    iconColor: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchColor: HeroColor = HeroColor.PRIMARY,
) {
    val hero = HeroTheme.colors
    val resolvedBg = if (hero.isMonochrome) hero.content2 else iconBg
    val resolvedTint = if (hero.isMonochrome) hero.foreground else iconColor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(resolvedBg)
                .then(
                    if (hero.isMonochrome) Modifier.border(1.dp, hero.divider, RoundedCornerShape(10.dp)) else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = hero.foregroundMuted)
        }
        HeroSwitch(checked = checked, onCheckedChange = onCheckedChange, color = switchColor)
    }
}

@Composable
private fun RelayListEditorDialog(
    relays: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
    onReset: () -> Unit,
) {
    val hero = HeroTheme.colors
    var items by remember(relays) { mutableStateOf(relays) }
    var newUrl by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hero.content1,
        title = { Text("Nostr-релеи (E2EE)", color = hero.foreground) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Релеи хранят только зашифрованные пакеты. Можно добавить свой релей (например, домашний сервер).",
                    style = MaterialTheme.typography.bodySmall,
                    color = hero.foregroundMuted,
                )
                HeroCard(
                    backgroundColor = hero.content2,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    items.forEachIndexed { idx, url ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = url,
                                style = MaterialTheme.typography.bodySmall,
                                color = hero.foreground,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    if (items.size > 1) items = items.filterNot { it == url }
                                },
                                enabled = items.size > 1,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалить релей",
                                    tint = if (items.size > 1) hero.danger else hero.foregroundSubtle,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (idx < items.lastIndex) {
                            HorizontalDivider(color = hero.divider)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HeroInput(
                        value = newUrl,
                        onValueChange = { newUrl = it },
                        placeholder = "wss://relay.example.com",
                        modifier = Modifier.weight(1f),
                    )
                    HeroIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Добавить релей",
                        onClick = {
                            val clean = newUrl.trim().trimEnd('/')
                            if ((clean.startsWith("wss://") || clean.startsWith("ws://")) && clean !in items) {
                                items = items + clean
                                newUrl = ""
                            }
                        },
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.FLAT,
                        size = 42.dp,
                    )
                }
            }
        },
        confirmButton = {
            HeroButton(onClick = { onSave(items) }, height = 38.dp) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onReset) { Text("Сбросить") }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

/**
 * Шторка редактирования профиля/участника в стиле HeroUI:
 * фото из галереи, эмодзи-персонаж, цвет палитры и имя.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvatarEditorSheet(
    title: String,
    memberId: String,
    initialName: String,
    initialAvatarEncoded: String,
    mergeTargets: List<com.razdeli.domain.crdt.MemberState> = emptyList(),
    onMergeInto: (targetMemberId: String) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (name: String, avatarEncoded: String) -> Unit,
    onPickPhoto: (Uri) -> Unit,
    onDeletePhoto: () -> Unit,
) {
    val hero = HeroTheme.colors
    val initialSpec = remember(initialAvatarEncoded) { AvatarSpec.parse(initialAvatarEncoded) }
    var name by remember(memberId, initialName) { mutableStateOf(initialName) }
    var colorHex by remember(memberId, initialAvatarEncoded) { mutableStateOf(initialSpec.colorHex) }
    var emoji by remember(memberId, initialAvatarEncoded) { mutableStateOf(initialSpec.emoji) }
    var sbpPhone by remember(memberId, initialAvatarEncoded) { mutableStateOf(initialSpec.sbpPhone.orEmpty()) }
    var sbpBank by remember(memberId, initialAvatarEncoded) { mutableStateOf(initialSpec.sbpBank.orEmpty()) }

    val photoStore = LocalAvatarPhotoStore.current
    val photoRev = photoStore?.revision?.collectAsState()?.value ?: 0
    var photoRemoved by remember(memberId, initialAvatarEncoded) { mutableStateOf(false) }
    val currentPhotoBase64 = remember(memberId, initialSpec.photoBase64, photoRev, photoRemoved) {
        when {
            photoRemoved -> null
            photoStore != null && photoStore.hasPhoto(memberId) -> photoStore.loadSyncThumbnailBase64(memberId) ?: initialSpec.photoBase64
            else -> initialSpec.photoBase64
        }
    }
    val hasPhoto = !currentPhotoBase64.isNullOrBlank()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoRemoved = false
            onPickPhoto(uri)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = hero.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = hero.foreground)
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            }

            // Живое превью аватарки + загрузка фото
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MemberAvatar(
                    name = name.ifBlank { "?" },
                    colorHex = AvatarSpec(
                        colorHex = colorHex,
                        emoji = emoji,
                        photoBase64 = currentPhotoBase64,
                    ).encode(),
                    size = 72.dp,
                    memberId = memberId,
                    previewOnClick = true,
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    HeroButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.FLAT,
                        height = 40.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (hasPhoto) "Заменить фото" else "Выбрать фото")
                    }
                    if (hasPhoto) {
                        HeroButton(
                            onClick = {
                                photoRemoved = true
                                onDeletePhoto()
                            },
                            color = HeroColor.DANGER,
                            variant = HeroButtonVariant.BORDERED,
                            height = 38.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Убрать фото")
                        }
                    }
                }
            }

            HeroInput(
                value = name,
                onValueChange = { name = it },
                label = "Имя",
                placeholder = "Введите имя",
            )

            // Реквизиты СБП (синхронизируются с друзьями в комнате для быстрого перевода)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Реквизиты для СБП (видны друзьям в расчётах)",
                    style = MaterialTheme.typography.labelLarge,
                    color = hero.foregroundMuted,
                )
                HeroInput(
                    value = sbpPhone,
                    onValueChange = { sbpPhone = it },
                    label = "Телефон для перевода",
                    placeholder = "+7 999 123-45-67",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SbpBankPresets.forEach { bank ->
                        val picked = sbpBank.equals(bank, ignoreCase = true)
                        Surface(
                            shape = CircleShape,
                            color = if (picked) hero.primary else hero.content2,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (picked) hero.primary else hero.divider,
                            ),
                            onClick = { sbpBank = if (picked) "" else bank },
                        ) {
                            Text(
                                text = bank,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (picked) hero.primaryForeground else hero.foreground,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                HeroInput(
                    value = sbpBank,
                    onValueChange = { sbpBank = it },
                    label = "Банк (или введите свой)",
                    placeholder = "Например, Т-Банк или Сбер",
                )
            }

            // Эмодзи-персонажи
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Персонаж на аватарке",
                    style = MaterialTheme.typography.labelLarge,
                    color = hero.foregroundMuted,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val noEmojiSelected = emoji == null
                    Surface(
                        shape = RoundedCornerShape(HeroRadius.Medium),
                        color = if (noEmojiSelected) hero.primaryFlat else hero.content2,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (noEmojiSelected) hero.primary else hero.divider,
                        ),
                        onClick = { emoji = null },
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "АБ",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (noEmojiSelected) hero.primary else hero.foregroundMuted,
                            )
                        }
                    }
                    AvatarEmojiOptions.forEach { em ->
                        val picked = emoji == em
                        Surface(
                            shape = RoundedCornerShape(HeroRadius.Medium),
                            color = if (picked) hero.primaryFlat else hero.content2,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (picked) hero.primary else hero.divider,
                            ),
                            onClick = { emoji = em },
                        ) {
                            Box(
                                modifier = Modifier.size(44.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = em, fontSize = 22.sp)
                            }
                        }
                    }
                }
            }

            // Цвет фона
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Цвет фона",
                    style = MaterialTheme.typography.labelLarge,
                    color = hero.foregroundMuted,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AvatarPaletteHex.forEach { hex ->
                        val picked = hex.equals(colorHex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .then(if (picked) Modifier.border(2.5.dp, hero.foreground, CircleShape) else Modifier)
                                .clickable { colorHex = hex },
                        )
                    }
                }
            }

            HeroButton(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isNotEmpty()) {
                        val encoded = AvatarSpec(
                            colorHex = colorHex,
                            emoji = emoji,
                            sbpPhone = sbpPhone.trim().ifEmpty { null },
                            sbpBank = sbpBank.trim().ifEmpty { null },
                            photoBase64 = currentPhotoBase64,
                        ).encode()
                        onSave(cleanName, encoded)
                    }
                },
                enabled = name.isNotBlank(),
                color = HeroColor.PRIMARY,
                variant = HeroButtonVariant.SHADOW,
                height = 48.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Сохранить", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }

            if (mergeTargets.isNotEmpty()) {
                var showMergePicker by remember { mutableStateOf(false) }
                HorizontalDivider(color = hero.divider)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroButton(
                        onClick = { showMergePicker = !showMergePicker },
                        color = HeroColor.WARNING,
                        variant = HeroButtonVariant.FLAT,
                        height = 42.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (showMergePicker) "Скрыть выбор дубля" else "Объединить дубликат с другим участником",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (showMergePicker) {
                        Text(
                            text = "Все чеки, доли и переводы «${name.ifBlank { initialName }}» перейдут выбранному участнику, а эта карточка скроется:",
                            style = MaterialTheme.typography.bodySmall,
                            color = hero.foregroundMuted,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            mergeTargets.forEach { target ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = hero.content2,
                                    border = BorderStroke(1.dp, hero.divider),
                                    onClick = { onMergeInto(target.memberId) },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            MemberAvatar(
                                                name = target.displayName,
                                                colorHex = target.avatarColorHex,
                                                size = 30.dp,
                                                memberId = target.memberId,
                                            )
                                            Text(
                                                text = target.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = hero.foreground,
                                            )
                                        }
                                        Text(
                                            text = "Объединить",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = hero.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Отдельная лёгкая шторка для быстрого ввода/редактирования реквизитов СБП
 * (используется и в Настройках, и прямо на экране «Взаиморасчёты»).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SbpEditorSheet(
    title: String,
    subtitle: String,
    initialPhone: String,
    initialBank: String,
    onDismiss: () -> Unit,
    onSave: (phone: String?, bank: String?) -> Unit,
) {
    val hero = HeroTheme.colors
    var phone by remember(initialPhone) { mutableStateOf(initialPhone) }
    var bank by remember(initialBank) { mutableStateOf(initialBank) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = hero.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = hero.foreground)
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = hero.foregroundMuted,
            )

            HeroInput(
                value = phone,
                onValueChange = { phone = it },
                label = "Телефон для СБП",
                placeholder = "+7 999 123-45-67",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Банк",
                    style = MaterialTheme.typography.labelLarge,
                    color = hero.foregroundMuted,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SbpBankPresets.forEach { preset ->
                        val picked = bank.equals(preset, ignoreCase = true)
                        Surface(
                            shape = CircleShape,
                            color = if (picked) hero.primary else hero.content2,
                            border = BorderStroke(
                                1.dp,
                                if (picked) hero.primary else hero.divider,
                            ),
                            onClick = { bank = if (picked) "" else preset },
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (picked) hero.primaryForeground else hero.foreground,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                HeroInput(
                    value = bank,
                    onValueChange = { bank = it },
                    label = "Другой банк",
                    placeholder = "Например, Т-Банк или Сбер",
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (initialPhone.isNotBlank() || initialBank.isNotBlank()) {
                    HeroButton(
                        onClick = { onSave(null, null) },
                        color = HeroColor.DANGER,
                        variant = HeroButtonVariant.BORDERED,
                        height = 48.dp,
                    ) {
                        Text("Очистить")
                    }
                }
                HeroButton(
                    onClick = { onSave(phone.trim().ifEmpty { null }, bank.trim().ifEmpty { null }) },
                    color = HeroColor.PRIMARY,
                    variant = HeroButtonVariant.SOLID,
                    height = 48.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Сохранить", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
