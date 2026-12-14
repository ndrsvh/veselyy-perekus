package com.razdeli.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.razdeli.app.sync.LanSyncState
import com.razdeli.app.sync.NearbyMode
import com.razdeli.app.sync.NearbyRoomManager
import com.razdeli.app.sync.NearbyRoomState
import com.razdeli.app.sync.RelaySyncState
import com.razdeli.app.ui.SyncSheetRole
import com.razdeli.app.ui.SyncSheetState
import com.razdeli.app.ui.SyncSheetTab
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.NearbyOrbAnimation
import com.razdeli.app.ui.components.RoomInviteQrCode
import com.razdeli.app.ui.components.scanQrTextFromImageUri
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
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SYNC_TIME_FMT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("HH:mm", Locale.forLanguageTag("ru"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncBottomSheet(
    sheetState: SyncSheetState,
    groupName: String,
    myDisplayName: String,
    inviteLink: String? = null,
    nearbyState: NearbyRoomState,
    relaySyncState: RelaySyncState,
    lanSyncState: LanSyncState,
    onDismiss: () -> Unit,
    onSelectTab: (SyncSheetTab) -> Unit,
    onSelectRole: (SyncSheetRole) -> Unit,
    onStartHost: () -> Unit,
    onStartDiscover: () -> Unit,
    onConnectRoom: (String) -> Unit,
    onStopNearby: () -> Unit,
    onToggleRelaySync: (Boolean) -> Unit,
    onToggleLanSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onJoinByInviteCode: (String) -> Boolean = { false },
    onShowToast: (String) -> Unit = {},
    onExportFile: () -> Unit,
    onImportFileRequested: () -> Unit,
) {
    val hero = HeroTheme.colors
    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val permissions = remember { NearbyRoomManager.requiredPermissions() }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            pendingAction?.invoke()
        }
        pendingAction = null
    }

    fun runWithNearbyPermissions(action: () -> Unit) {
        val allGranted = permissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            action()
        } else {
            pendingAction = action
            permLauncher.launch(permissions)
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
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Синхронизация",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = hero.foreground,
                    )
                    if (groupName.isNotBlank()) {
                        Text(
                            text = groupName,
                            style = MaterialTheme.typography.bodySmall,
                            color = hero.foregroundMuted,
                        )
                    }
                }
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            }

            val tabs = listOf(SyncSheetTab.AUTO, SyncSheetTab.NEARBY, SyncSheetTab.FILE)
            HeroTabs(
                tabs = listOf("Авто", "Рядом", "Файл"),
                selectedIndex = tabs.indexOf(sheetState.tab).coerceAtLeast(0),
                onSelect = { onSelectTab(tabs[it]) },
            )

            when (sheetState.tab) {
                SyncSheetTab.AUTO -> {
                    HeroAutoSyncTab(
                        groupName = groupName,
                        inviteLink = inviteLink,
                        relaySyncState = relaySyncState,
                        lanSyncState = lanSyncState,
                        onToggleRelaySync = onToggleRelaySync,
                        onToggleLanSync = onToggleLanSync,
                        onSyncNow = onSyncNow,
                        onJoinByInviteCode = onJoinByInviteCode,
                        onShowToast = onShowToast,
                    )
                }

                SyncSheetTab.NEARBY -> {
                    HeroNearbyTab(
                        myDisplayName = myDisplayName,
                        role = sheetState.role,
                        nearbyState = nearbyState,
                        onSelectRole = onSelectRole,
                        onStartHost = { runWithNearbyPermissions(onStartHost) },
                        onStartDiscover = { runWithNearbyPermissions(onStartDiscover) },
                        onConnectRoom = onConnectRoom,
                        onStopNearby = onStopNearby,
                        onDismiss = onDismiss,
                    )
                }

                SyncSheetTab.FILE -> {
                    HeroFileTab(
                        onExportFile = onExportFile,
                        onImportFileRequested = onImportFileRequested,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun HeroAutoSyncTab(
    groupName: String,
    inviteLink: String?,
    relaySyncState: RelaySyncState,
    lanSyncState: LanSyncState,
    onToggleRelaySync: (Boolean) -> Unit,
    onToggleLanSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onJoinByInviteCode: (String) -> Boolean,
    onShowToast: (String) -> Unit,
) {
    val hero = HeroTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showQr by remember { mutableStateOf(false) }
    var joinInput by remember { mutableStateOf("") }
    var qrCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val qrCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = qrCaptureUri
        if (ok && uri != null) {
            scope.launch {
                val scanned = scanQrTextFromImageUri(context, uri)
                if (scanned != null) onJoinByInviteCode(scanned) else onShowToast("QR-код не найден на снимке")
            }
        }
    }
    val qrGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val scanned = scanQrTextFromImageUri(context, uri)
                if (scanned != null) onJoinByInviteCode(scanned) else onShowToast("QR-код не найден на картинке")
            }
        }
    }

    // 1. Удалённый вход по коду / ссылке / QR
    HeroCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(hero.primaryFlat),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, tint = hero.primary, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Удалённый вход по коду или QR",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = hero.foreground,
                    )
                    Text(
                        text = "Без файлов и Bluetooth — работает из любого города",
                        style = MaterialTheme.typography.bodySmall,
                        color = hero.foregroundMuted,
                    )
                }
            }

            if (inviteLink != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HeroButton(
                        onClick = {
                            val shareText = "Присоединяйся к комнате «${groupName.ifBlank { "Весёлый перекус" }}»:\n$inviteLink"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Пригласить в комнату"))
                        },
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.SHADOW,
                        height = 42.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ссылка", style = MaterialTheme.typography.labelLarge)
                    }
                    HeroIconButton(
                        icon = Icons.Rounded.ContentCopy,
                        contentDescription = "Скопировать",
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Приглашение", inviteLink))
                            onShowToast("Код приглашения скопирован")
                        },
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.FLAT,
                        size = 42.dp,
                        iconSize = 18.dp,
                    )
                    HeroIconButton(
                        icon = Icons.Rounded.QrCode2,
                        contentDescription = "Показать QR",
                        onClick = { showQr = !showQr },
                        color = if (showQr) HeroColor.SECONDARY else HeroColor.PRIMARY,
                        variant = HeroButtonVariant.FLAT,
                        size = 42.dp,
                        iconSize = 20.dp,
                    )
                }

                AnimatedVisibility(visible = showQr) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        RoomInviteQrCode(content = inviteLink, size = 188.dp)
                        Text(
                            text = "Покажите этот QR другу — чеки загрузятся сами",
                            style = MaterialTheme.typography.bodySmall,
                            color = hero.foregroundMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            HorizontalDivider(color = hero.divider)

            HeroInput(
                value = joinInput,
                onValueChange = { joinInput = it },
                placeholder = "Вставьте код или ссылку perekus://…",
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroButton(
                    onClick = {
                        if (onJoinByInviteCode(joinInput)) {
                            joinInput = ""
                        }
                    },
                    enabled = joinInput.isNotBlank(),
                    color = HeroColor.PRIMARY,
                    variant = HeroButtonVariant.SOLID,
                    height = 42.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Войти по коду", style = MaterialTheme.typography.labelLarge)
                }
                HeroButton(
                    onClick = {
                        runCatching {
                            val dir = File(context.cacheDir, "qr_scans").apply { mkdirs() }
                            val file = File(dir, "qr_${System.currentTimeMillis()}.jpg")
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            qrCaptureUri = uri
                            qrCameraLauncher.launch(uri)
                        }.onFailure {
                            qrGalleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    color = HeroColor.DEFAULT,
                    variant = HeroButtonVariant.FLAT,
                    height = 42.dp,
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("QR", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    // 2. E2EE Nostr-релеи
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
                            .background(if (relaySyncState.enabled) hero.successFlat else hero.content2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (relaySyncState.enabled) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = if (relaySyncState.enabled) hero.success else hero.foregroundMuted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "E2EE-релеи (Nostr)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = hero.foreground,
                        )
                        val statusText = when {
                            !relaySyncState.enabled -> "Выключено"
                            relaySyncState.syncing -> "Синхронизация…"
                            relaySyncState.lastError != null -> relaySyncState.lastError
                            relaySyncState.lastSyncAtMs > 0L -> {
                                val t = SYNC_TIME_FMT.get()?.format(Date(relaySyncState.lastSyncAtMs)).orEmpty()
                                "Релеев: ${relaySyncState.reachableRelays} из ${relaySyncState.totalRelays}, в $t"
                            }
                            else -> "Готово (${relaySyncState.totalRelays} релея)"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (relaySyncState.lastError != null) hero.danger else hero.foregroundMuted,
                        )
                    }
                }
                HeroSwitch(
                    checked = relaySyncState.enabled,
                    onCheckedChange = onToggleRelaySync,
                )
            }

            Text(
                text = "Отложенные отметки и новые чеки улетают через открытые релеи и подтягиваются у друзей, даже если они были офлайн.",
                style = MaterialTheme.typography.bodySmall,
                color = hero.foregroundMuted,
            )

            Surface(
                shape = RoundedCornerShape(HeroRadius.Small),
                color = hero.content2,
                border = androidx.compose.foundation.BorderStroke(1.dp, hero.divider),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = hero.success, modifier = Modifier.size(15.dp))
                    Text(
                        text = "Сквозное шифрование AES-256-GCM ключом комнаты",
                        style = MaterialTheme.typography.labelSmall,
                        color = hero.foreground,
                    )
                }
            }

            HeroButton(
                onClick = onSyncNow,
                enabled = relaySyncState.enabled && !relaySyncState.syncing,
                loading = relaySyncState.syncing,
                color = HeroColor.PRIMARY,
                variant = HeroButtonVariant.FLAT,
                height = 44.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (relaySyncState.syncing) "Синхронизируем…" else "Синхронизировать сейчас",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }

    // 3. Локальный Wi-Fi (mDNS)
    HeroCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            .background(if (lanSyncState.running) hero.secondaryFlat else hero.content2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = if (lanSyncState.running) hero.secondary else hero.foregroundMuted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Локальный Wi-Fi (mDNS)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = hero.foreground,
                        )
                        val lanStatus = when {
                            !lanSyncState.enabled -> "Выключено"
                            lanSyncState.peers.isNotEmpty() -> "Найдено рядом в Wi-Fi: ${lanSyncState.peers.size}"
                            lanSyncState.running -> "Ищет друзей в этой сети Wi-Fi"
                            else -> "Ожидает подключения к Wi-Fi"
                        }
                        Text(
                            text = lanStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = hero.foregroundMuted,
                        )
                    }
                }
                HeroSwitch(
                    checked = lanSyncState.enabled,
                    onCheckedChange = onToggleLanSync,
                    color = HeroColor.SECONDARY,
                )
            }

            if (lanSyncState.peers.isNotEmpty()) {
                HorizontalDivider(color = hero.divider)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    lanSyncState.peers.forEach { peer ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                MemberAvatar(peer.displayName, "#17C964", size = 32.dp)
                                Column {
                                    Text(peer.displayName, style = MaterialTheme.typography.titleSmall, color = hero.foreground)
                                    Text(peer.host, style = MaterialTheme.typography.bodySmall, color = hero.foregroundMuted)
                                }
                            }
                            HeroChip(text = "В сети", color = HeroColor.SUCCESS, variant = HeroChipVariant.DOT)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroNearbyTab(
    myDisplayName: String,
    role: SyncSheetRole,
    nearbyState: NearbyRoomState,
    onSelectRole: (SyncSheetRole) -> Unit,
    onStartHost: () -> Unit,
    onStartDiscover: () -> Unit,
    onConnectRoom: (String) -> Unit,
    onStopNearby: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hero = HeroTheme.colors
    HeroTabs(
        tabs = listOf("Раздать (хост)", "Подключиться"),
        selectedIndex = if (role == SyncSheetRole.HOST) 0 else 1,
        onSelect = { onSelectRole(if (it == 0) SyncSheetRole.HOST else SyncSheetRole.GUEST) },
    )

    if (role == SyncSheetRole.HOST) {
        val isHosting = nearbyState.mode == NearbyMode.HOSTING
        HeroCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 22.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NearbyOrbAnimation(active = isHosting)
                Text(
                    text = if (isHosting) "Комната открыта" else "Пригласить друзей за столом",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = hero.foreground,
                )
                Text(
                    text = if (isHosting) {
                        "Телефон $myDisplayName передаёт ключ комнаты и синхронизирует чеки без интернета."
                    } else {
                        "Подключите нового друга один раз через Bluetooth и Wi-Fi Direct, а дальше все чеки будут синкаться сами."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = hero.foregroundMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (nearbyState.connectedPeers.isNotEmpty()) {
            HeroCard(contentPadding = PaddingValues(0.dp)) {
                nearbyState.connectedPeers.forEachIndexed { idx, peer ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MemberAvatar(peer.displayName, "#006FEE", size = 34.dp)
                            Column {
                                Text(peer.displayName, style = MaterialTheme.typography.titleSmall, color = hero.foreground)
                                Text(
                                    text = if (peer.syncedEventsCount > 0) "Событий: ${peer.syncedEventsCount}" else "За столом",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = hero.foregroundMuted,
                                )
                            }
                        }
                        HeroChip(text = "В комнате", color = HeroColor.SUCCESS, variant = HeroChipVariant.FLAT)
                    }
                    if (idx < nearbyState.connectedPeers.lastIndex) {
                        HorizontalDivider(color = hero.divider)
                    }
                }
            }
        }

        HeroButton(
            onClick = if (isHosting) onStopNearby else onStartHost,
            color = if (isHosting) HeroColor.DANGER else HeroColor.PRIMARY,
            variant = if (isHosting) HeroButtonVariant.FLAT else HeroButtonVariant.SHADOW,
            height = 48.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (isHosting) "Закрыть комнату" else "Открыть комнату рядом",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    } else {
        val isSearching = nearbyState.mode == NearbyMode.DISCOVERING
        val isConnecting = nearbyState.mode == NearbyMode.CONNECTING
        val isConnected = nearbyState.mode == NearbyMode.CONNECTED_AS_GUEST
        val hostPeer = nearbyState.connectedPeers.firstOrNull()

        HeroCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 22.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NearbyOrbAnimation(
                    active = isSearching || isConnecting,
                    connectedSuccess = isConnected,
                )
                Text(
                    text = when {
                        isConnected -> "Вы в комнате${hostPeer?.let { " (${it.displayName})" }.orEmpty()}"
                        isConnecting -> "Подключаемся к комнате…"
                        isSearching -> "Ищем комнаты рядом…"
                        else -> "Войти в комнату друга"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = hero.foreground,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = when {
                        isConnected -> "Ключ комнаты получен, чеки и отметки синхронизируются автоматически."
                        isSearching -> "Попросите друга открыть вкладку «Раздать» на его телефоне."
                        else -> "Интернет не нужен: подключитесь к другу за столом по Bluetooth и Wi-Fi Direct."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = hero.foregroundMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (isConnected) {
            HeroButton(
                onClick = onDismiss,
                color = HeroColor.PRIMARY,
                variant = HeroButtonVariant.SHADOW,
                height = 48.dp,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Перейти к чекам") }
        }

        if (nearbyState.discoveredRooms.isNotEmpty() && !isConnected) {
            HeroCard(contentPadding = PaddingValues(0.dp)) {
                nearbyState.discoveredRooms.forEachIndexed { idx, room ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            MemberAvatar(room.hostName, "#F5A524", size = 36.dp)
                            Column {
                                Text(room.groupName, style = MaterialTheme.typography.titleSmall, color = hero.foreground)
                                Text("Хост: ${room.hostName}", style = MaterialTheme.typography.bodySmall, color = hero.foregroundMuted)
                            }
                        }
                        HeroButton(
                            onClick = { onConnectRoom(room.endpointId) },
                            loading = isConnecting,
                            height = 36.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp),
                        ) { Text("Войти") }
                    }
                    if (idx < nearbyState.discoveredRooms.lastIndex) {
                        HorizontalDivider(color = hero.divider)
                    }
                }
            }
        }

        val active = isSearching || isConnecting || isConnected
        HeroButton(
            onClick = if (active) onStopNearby else onStartDiscover,
            color = if (active) HeroColor.DANGER else HeroColor.PRIMARY,
            variant = if (active) HeroButtonVariant.FLAT else HeroButtonVariant.SHADOW,
            height = 48.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = when {
                    isConnected -> "Выйти из комнаты"
                    isSearching || isConnecting -> "Остановить поиск"
                    else -> "Искать комнату рядом"
                },
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }

    if (nearbyState.errorMessage != null) {
        Text(
            text = nearbyState.errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = hero.danger,
        )
    }
}

@Composable
private fun HeroFileTab(
    onExportFile: () -> Unit,
    onImportFileRequested: () -> Unit,
) {
    val hero = HeroTheme.colors
    HeroCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(hero.primaryFlat),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = hero.primary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Резервный файл .razdeli", style = MaterialTheme.typography.titleMedium, color = hero.foreground)
                    Text(
                        text = "Полная зашифрованная копия комнаты и всех чеков для отправки в мессенджер",
                        style = MaterialTheme.typography.bodySmall,
                        color = hero.foregroundMuted,
                    )
                }
            }

            HeroButton(
                onClick = onExportFile,
                color = HeroColor.PRIMARY,
                variant = HeroButtonVariant.SHADOW,
                height = 46.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Отправить файл .razdeli")
            }

            HeroButton(
                onClick = onImportFileRequested,
                color = HeroColor.DEFAULT,
                variant = HeroButtonVariant.FLAT,
                height = 44.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Открыть полученный .razdeli")
            }
        }
    }
}
