package com.razdeli.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.data.AppSettings
import com.razdeli.app.data.AvatarEmojiOptions
import com.razdeli.app.data.AvatarSpec
import com.razdeli.app.data.LocalAvatarPhotoStore
import com.razdeli.app.data.LocalProfile
import com.razdeli.app.data.ThemeMode
import com.razdeli.app.ocr.LocalModelManager
import com.razdeli.app.ocr.LocalModelStatus
import com.razdeli.app.ocr.LocalModelUiState
import com.razdeli.app.sync.LanSyncState
import com.razdeli.app.sync.RelaySyncState
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.expressiveListItemShape
import com.razdeli.app.ui.components.parseHexColor
import com.razdeli.app.ui.theme.AvatarPaletteHex

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    profile: LocalProfile?,
    settings: AppSettings,
    localModelState: LocalModelUiState,
    relaySyncState: RelaySyncState = RelaySyncState(),
    lanSyncState: LanSyncState = LanSyncState(),
    onBack: () -> Unit,
    onUpdateProfile: (name: String, avatarSpecEncoded: String) -> Unit,
    onPickProfilePhoto: (Uri) -> Unit,
    onDeleteProfilePhoto: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetRoundTo10: (Boolean) -> Unit,
    onSetSmartHabits: (Boolean) -> Unit,
    onSetRelaySyncEnabled: (Boolean) -> Unit = {},
    onSetLanSyncEnabled: (Boolean) -> Unit = {},
    onUpdateRelayUrls: (List<String>) -> Unit = {},
    onResetRelayUrls: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    onOpenAiSheet: () -> Unit,
    onExportFile: () -> Unit,
    onImportFile: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showProfileEditor by remember { mutableStateOf(false) }
    var showRelaysDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = scheme.surface,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = "Настройки",
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = scheme.surface,
                    scrolledContainerColor = scheme.surfaceContainer,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Карточка профиля пользователя (как в Google Account / Android 16 Settings)
            if (profile != null) {
                item(key = "profile_card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                        onClick = { showProfileEditor = true },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                MemberAvatar(
                                    name = profile.displayName,
                                    colorHex = profile.avatarColorHex,
                                    size = 62.dp,
                                    memberId = profile.memberId,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = profile.displayName,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = scheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = "Изменить имя, фото или аватарку",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                                    )
                                }
                            }
                            FilledTonalIconButton(onClick = { showProfileEditor = true }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Редактировать профиль")
                            }
                        }
                    }
                }
            }

            // Секция «Внешний вид»
            item(key = "appearance_section") {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SettingsSectionHeader("Внешний вид")

                    // Выбор темы (Системная / Светлая / Тёмная)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = expressiveListItemShape(0, 2),
                        color = scheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Тема оформления",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                            )
                            val modes = listOf(
                                ThemeMode.SYSTEM to "Система",
                                ThemeMode.LIGHT to "Светлая",
                                ThemeMode.DARK to "Тёмная",
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                modes.forEachIndexed { idx, (mode, label) ->
                                    SegmentedButton(
                                        selected = settings.themeMode == mode,
                                        onClick = { onSetThemeMode(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                                        label = { Text(label, maxLines = 1) },
                                    )
                                }
                            }
                        }
                    }

                    // Dynamic Color Material You
                    SettingsToggleRow(
                        icon = Icons.Rounded.Palette,
                        title = "Цвета Material You",
                        subtitle = "Подстраивать палитру под обои телефона",
                        checked = settings.dynamicColor,
                        onCheckedChange = onSetDynamicColor,
                        shape = expressiveListItemShape(1, 2),
                    )
                }
            }

            // Секция «Умные функции и ИИ»
            item(key = "smart_section") {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SettingsSectionHeader("Распознавание и расчёты")

                    val aiSubtitle = when (localModelState.status) {
                        LocalModelStatus.READY -> if (localModelState.enabled) {
                            "${localModelState.modelName} активна (${LocalModelManager.formatGb(localModelState.installedSizeBytes)})"
                        } else {
                            "${localModelState.modelName} установлена, но выключена"
                        }
                        LocalModelStatus.DOWNLOADING -> "Загружается: ${(localModelState.progress * 100).toInt()}%"
                        else -> "Gemma 4 E2B не загружена, работает быстрый OCR"
                    }
                    SettingsActionRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Локальный ИИ для чеков",
                        subtitle = aiSubtitle,
                        shape = expressiveListItemShape(0, 3),
                        onClick = onOpenAiSheet,
                    )

                    SettingsToggleRow(
                        icon = Icons.Rounded.Psychology,
                        title = "Умная разметка по истории",
                        subtitle = "Предлагать, кто обычно берёт знакомые позиции",
                        checked = settings.smartHabitsEnabled,
                        onCheckedChange = onSetSmartHabits,
                        shape = expressiveListItemShape(1, 3),
                    )

                    SettingsToggleRow(
                        icon = Icons.Rounded.RoundedCorner,
                        title = "Округлять переводы до 10 ₽",
                        subtitle = "Включать округление по умолчанию при закрытии долгов",
                        checked = settings.roundTransfersTo10,
                        onCheckedChange = onSetRoundTo10,
                        shape = expressiveListItemShape(2, 3),
                    )
                }
            }

            // Секция «Децентрализованная синхронизация (как в Syncthing)»
            item(key = "sync_section") {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SettingsSectionHeader("Синхронизация (P2P и релеи)")

                    val relaySubtitle = when {
                        !settings.relaySyncEnabled -> "Выключено, обмен только рядом или файлом"
                        relaySyncState.syncing -> "Идёт синхронизация с релеями…"
                        relaySyncState.lastError != null -> relaySyncState.lastError
                        relaySyncState.reachableRelays > 0 -> "Подключено релеев: ${relaySyncState.reachableRelays} из ${relaySyncState.totalRelays} (AES-256-GCM)"
                        else -> "Асинхронный E2EE-обмен через открытые Nostr-релеи"
                    }
                    SettingsToggleRow(
                        icon = Icons.Rounded.CloudSync,
                        title = "Авто-синк через E2EE-релеи",
                        subtitle = relaySubtitle,
                        checked = settings.relaySyncEnabled,
                        onCheckedChange = onSetRelaySyncEnabled,
                        shape = expressiveListItemShape(0, 4),
                    )

                    val lanSubtitle = when {
                        !settings.lanSyncEnabled -> "Выключено"
                        lanSyncState.peers.isNotEmpty() -> "Найдено друзей в этом Wi-Fi: ${lanSyncState.peers.size}"
                        lanSyncState.running -> "Ищет друзей в локальной сети (mDNS)"
                        else -> "Прямой обмен в одном Wi-Fi без интернета"
                    }
                    SettingsToggleRow(
                        icon = Icons.Rounded.Wifi,
                        title = "Локальный Wi-Fi (mDNS)",
                        subtitle = lanSubtitle,
                        checked = settings.lanSyncEnabled,
                        onCheckedChange = onSetLanSyncEnabled,
                        shape = expressiveListItemShape(1, 4),
                    )

                    val relayCountLabel = when {
                        settings.relayUrls.size % 100 in 11..14 -> "${settings.relayUrls.size} адресов"
                        settings.relayUrls.size % 10 == 1 -> "${settings.relayUrls.size} адрес"
                        settings.relayUrls.size % 10 in 2..4 -> "${settings.relayUrls.size} адреса"
                        else -> "${settings.relayUrls.size} адресов"
                    }
                    SettingsActionRow(
                        icon = Icons.Rounded.Dns,
                        title = "Список Nostr-релеев",
                        subtitle = "$relayCountLabel (можно добавить свой релей)",
                        shape = expressiveListItemShape(2, 4),
                        onClick = { showRelaysDialog = true },
                    )

                    SettingsActionRow(
                        icon = Icons.Rounded.Sync,
                        title = "Синхронизировать сейчас",
                        subtitle = if (relaySyncState.syncing) "Обмен данными…" else "Проверить обновления по всем комнатам",
                        shape = expressiveListItemShape(3, 4),
                        onClick = onSyncNow,
                    )
                }
            }

            // Секция «Резервная копия»
            item(key = "backup_section") {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SettingsSectionHeader("Резервная копия и обмен")

                    SettingsActionRow(
                        icon = Icons.Rounded.Share,
                        title = "Экспорт комнаты в .razdeli",
                        subtitle = "Отправить историю текущей комнаты файлом в мессенджер",
                        shape = expressiveListItemShape(0, 2),
                        onClick = onExportFile,
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.FileDownload,
                        title = "Импорт файла .razdeli",
                        subtitle = "Открыть комнату или подгрузить новые чеки из файла",
                        shape = expressiveListItemShape(1, 2),
                        onClick = onImportFile,
                    )
                }
            }

            item(key = "about_footer") {
                Text(
                    text = "Весёлый перекус 1.0\n100% локально на устройстве, без серверов и подписок",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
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
private fun RelayListEditorDialog(
    relays: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
    onReset: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var items by remember(relays) { mutableStateOf(relays) }
    var newUrl by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nostr-релеи (E2EE)") },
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
                    color = scheme.onSurfaceVariant,
                )
                items.forEachIndexed { idx, url ->
                    Surface(
                        shape = expressiveListItemShape(idx, items.size),
                        color = scheme.surfaceContainerHigh,
                    ) {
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
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    if (items.size > 1) {
                                        items = items.filterNot { it == url }
                                    }
                                },
                                enabled = items.size > 1,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалить релей",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newUrl,
                        onValueChange = { newUrl = it },
                        placeholder = { Text("wss://relay.example.com") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalIconButton(
                        onClick = {
                            val clean = newUrl.trim().trimEnd('/')
                            if ((clean.startsWith("wss://") || clean.startsWith("ws://")) && clean !in items) {
                                items = items + clean
                                newUrl = ""
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Добавить релей")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(items) }) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onReset) {
                    Text("Сбросить")
                }
                TextButton(onClick = onDismiss) {
                    Text("Отмена")
                }
            }
        },
    )
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = scheme.surfaceContainerLow,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: RoundedCornerShape,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = scheme.surfaceContainerLow,
        onClick = { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

/**
 * Современная Material 3 Expressive шторка редактирования профиля/участника:
 * фото из галереи, весёлый эмодзи-персонаж, цвет палитры и имя.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvatarEditorSheet(
    title: String,
    memberId: String,
    initialName: String,
    initialAvatarEncoded: String,
    onDismiss: () -> Unit,
    onSave: (name: String, avatarEncoded: String) -> Unit,
    onPickPhoto: (Uri) -> Unit,
    onDeletePhoto: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val initialSpec = remember(initialAvatarEncoded) { AvatarSpec.parse(initialAvatarEncoded) }
    var name by remember(memberId, initialName) { mutableStateOf(initialName) }
    var colorHex by remember(memberId, initialAvatarEncoded) { mutableStateOf(initialSpec.colorHex) }
    var emoji by remember(memberId, initialAvatarEncoded) { mutableStateOf(initialSpec.emoji) }

    val photoStore = LocalAvatarPhotoStore.current
    val hasPhoto = photoStore?.hasPhoto(memberId) == true

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickPhoto(uri)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.surfaceContainerLow,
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
                Text(title, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                FilledTonalIconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", modifier = Modifier.size(18.dp))
                }
            }

            // Живое превью аватарки + кнопки фото
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MemberAvatar(
                    name = name.ifBlank { "?" },
                    colorHex = AvatarSpec(colorHex, emoji).encode(),
                    size = 76.dp,
                    memberId = memberId,
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    FilledTonalButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (hasPhoto) "Сменить фото" else "Выбрать фото", style = MaterialTheme.typography.labelLarge)
                    }
                    if (hasPhoto) {
                        OutlinedButton(
                            onClick = onDeletePhoto,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Убрать фото")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Имя") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Выбор эмодзи-персонажа
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Персонаж или инициалы", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Опция «Без эмодзи (инициалы)»
                    val noneSelected = emoji == null
                    Surface(
                        shape = CircleShape,
                        color = if (noneSelected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        onClick = { emoji = null },
                        modifier = Modifier.size(42.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "АБ",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (noneSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            )
                        }
                    }
                    AvatarEmojiOptions.forEach { em ->
                        val selected = emoji == em
                        Surface(
                            shape = CircleShape,
                            color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            onClick = { emoji = em },
                            modifier = Modifier.size(42.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = em, fontSize = 20.sp)
                            }
                        }
                    }
                }
            }

            // Выбор цвета фона
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Цвет фона", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AvatarPaletteHex.forEach { hex ->
                        val selected = hex.equals(colorHex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .then(
                                    if (selected) Modifier.border(3.dp, scheme.onSurface, CircleShape) else Modifier
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty()) {
                        onSave(clean, AvatarSpec(colorHex, emoji).encode())
                    }
                },
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("Сохранить", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
