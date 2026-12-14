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
import androidx.core.content.FileProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.razdeli.app.ui.components.expressiveListItemShape
import com.razdeli.app.ui.components.scanQrTextFromImageUri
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
    val scheme = MaterialTheme.colorScheme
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
        containerColor = scheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                        color = scheme.onSurface,
                    )
                    if (groupName.isNotBlank()) {
                        Text(
                            text = groupName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                FilledTonalIconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            val tabs = listOf(
                SyncSheetTab.AUTO to "Авто",
                SyncSheetTab.NEARBY to "Рядом",
                SyncSheetTab.FILE to "Файл",
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { idx, (tab, label) ->
                    SegmentedButton(
                        selected = sheetState.tab == tab,
                        onClick = { onSelectTab(tab) },
                        shape = SegmentedButtonDefaults.itemShape(idx, tabs.size),
                        label = { Text(label, maxLines = 1) },
                    )
                }
            }

            when (sheetState.tab) {
                SyncSheetTab.AUTO -> {
                    AutoSyncTabContent(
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
                    NearbyTabContent(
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
                    FileTabContent(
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
private fun AutoSyncTabContent(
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
    val scheme = MaterialTheme.colorScheme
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
                if (scanned != null) {
                    onJoinByInviteCode(scanned)
                } else {
                    onShowToast("QR-код не найден на снимке")
                }
            }
        }
    }
    val qrGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val scanned = scanQrTextFromImageUri(context, uri)
                if (scanned != null) {
                    onJoinByInviteCode(scanned)
                } else {
                    onShowToast("QR-код не найден на картинке")
                }
            }
        }
    }

    // Карточка удалённого приглашения и входа по коду / ссылке / QR
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Удалённый вход по коду или QR",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "Без файлов и Bluetooth — работает из любого города",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            if (inviteLink != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            val shareText = "Присоединяйся к комнате «${groupName.ifBlank { "Весёлый перекус" }}»:\n$inviteLink"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Пригласить в комнату"))
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ссылка", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Приглашение", inviteLink))
                            onShowToast("Код приглашения скопирован")
                        },
                        shape = CircleShape,
                        modifier = Modifier.height(44.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать", modifier = Modifier.size(17.dp))
                    }
                    FilledTonalButton(
                        onClick = { showQr = !showQr },
                        shape = CircleShape,
                        modifier = Modifier.height(44.dp),
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = "Показать QR", modifier = Modifier.size(19.dp))
                    }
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
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))

            OutlinedTextField(
                value = joinInput,
                onValueChange = { joinInput = it },
                placeholder = { Text("Вставьте код или ссылку perekus://…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        if (onJoinByInviteCode(joinInput)) {
                            joinInput = ""
                        }
                    },
                    enabled = joinInput.isNotBlank(),
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                ) {
                    Text("Войти по коду")
                }
                FilledTonalButton(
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
                    shape = CircleShape,
                    modifier = Modifier.height(44.dp),
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("QR")
                }
            }
        }
    }

    // Карточка E2EE-релеев (асинхронный децентрализованный синк через интернет)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (relaySyncState.enabled) scheme.primaryContainer else scheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (relaySyncState.enabled) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = if (relaySyncState.enabled) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        )
                    }
                    Column {
                        Text(
                            text = "E2EE-релеи (Nostr)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        val statusText = when {
                            !relaySyncState.enabled -> "Выключено"
                            relaySyncState.syncing -> "Синхронизация…"
                            relaySyncState.lastError != null -> relaySyncState.lastError
                            relaySyncState.lastSyncAtMs > 0L -> {
                                val t = SYNC_TIME_FMT.get()?.format(Date(relaySyncState.lastSyncAtMs)).orEmpty()
                                "Релеев: ${relaySyncState.reachableRelays} из ${relaySyncState.totalRelays}, обновлено в $t"
                            }
                            else -> "Готово (${relaySyncState.totalRelays} релея)"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (relaySyncState.lastError != null) scheme.error else scheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = relaySyncState.enabled,
                    onCheckedChange = onToggleRelaySync,
                )
            }

            Text(
                text = "Если друг доотметит блюда дома через пару дней, зашифрованная дельта улетит через открытые релеи и сама прилетит остальным без серверов и аккаунтов.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = scheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Сквозное шифрование AES-256-GCM ключом комнаты",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurface,
                    )
                }
            }

            Button(
                onClick = onSyncNow,
                enabled = relaySyncState.enabled && !relaySyncState.syncing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
            ) {
                if (relaySyncState.syncing) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                        color = scheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Синхронизируем…")
                } else {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Синхронизировать сейчас")
                }
            }
        }
    }

    // Карточка локального Wi-Fi (Syncthing Local Discovery via mDNS)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (lanSyncState.running) scheme.secondaryContainer else scheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = if (lanSyncState.running) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                        )
                    }
                    Column {
                        Text(
                            text = "Локальный Wi-Fi (mDNS)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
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
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = lanSyncState.enabled,
                    onCheckedChange = onToggleLanSync,
                )
            }

            Text(
                text = "Как Local Discovery в Syncthing: когда вы с друзьями в одном Wi-Fi, телефоны сами находят друг друга и обмениваются чеками напрямую без интернета.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            if (lanSyncState.peers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lanSyncState.peers.forEachIndexed { idx, peer ->
                        Surface(
                            shape = expressiveListItemShape(idx, lanSyncState.peers.size),
                            color = scheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MemberAvatar(peer.displayName, "#27AE8B", size = 32.dp)
                                    Column {
                                        Text(peer.displayName, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                        Text(peer.host, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                    }
                                }
                                Text(
                                    text = "В сети",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyTabContent(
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
    val scheme = MaterialTheme.colorScheme
    val roles = listOf(
        SyncSheetRole.HOST to "Раздать (хост)",
        SyncSheetRole.GUEST to "Подключиться",
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        roles.forEachIndexed { idx, (r, label) ->
            SegmentedButton(
                selected = role == r,
                onClick = { onSelectRole(r) },
                shape = SegmentedButtonDefaults.itemShape(idx, roles.size),
                label = { Text(label, maxLines = 1) },
            )
        }
    }

    if (role == SyncSheetRole.HOST) {
        val isHosting = nearbyState.mode == NearbyMode.HOSTING
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NearbyOrbAnimation(active = isHosting)
                Text(
                    text = if (isHosting) "Комната открыта" else "Пригласить друзей за столом",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = if (isHosting) {
                        "Телефон $myDisplayName передаёт ключ комнаты и синхронизирует чеки без интернета."
                    } else {
                        "Подключите нового друга один раз через Bluetooth и Wi-Fi Direct, а дальше все чеки будут синкаться автоматически."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (nearbyState.connectedPeers.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = scheme.surfaceContainerHigh,
            ) {
                Column {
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
                                MemberAvatar(peer.displayName, "#5E6AD2", size = 34.dp)
                                Column {
                                    Text(peer.displayName, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                    Text(
                                        text = if (peer.syncedEventsCount > 0) {
                                            "Синхронизировано событий: ${peer.syncedEventsCount}"
                                        } else {
                                            "Подключён за столом"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = scheme.primaryContainer,
                            ) {
                                Text(
                                    text = "В комнате",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                        if (idx < nearbyState.connectedPeers.lastIndex) {
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        if (isHosting) {
            FilledTonalButton(
                onClick = onStopNearby,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                ),
            ) {
                Text("Закрыть комнату")
            }
        } else {
            Button(
                onClick = onStartHost,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = CircleShape,
            ) {
                Text("Открыть комнату рядом")
            }
        }
    } else {
        val isSearching = nearbyState.mode == NearbyMode.DISCOVERING
        val isConnecting = nearbyState.mode == NearbyMode.CONNECTING
        val isConnected = nearbyState.mode == NearbyMode.CONNECTED_AS_GUEST
        val hostPeer = nearbyState.connectedPeers.firstOrNull()

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = if (isConnected) scheme.primaryContainer.copy(alpha = 0.45f) else scheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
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
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = when {
                        isConnected -> "Ключ комнаты получен, чеки и отметки синхронизируются автоматически."
                        isSearching -> "Попросите друга открыть вкладку «Раздать» на его телефоне."
                        else -> "Интернет не нужен: подключитесь к другу за столом один раз, дальше синк будет идти сам."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (isConnected) {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = CircleShape,
            ) {
                Text("Перейти к чекам")
            }
        }

        if (nearbyState.discoveredRooms.isNotEmpty() && !isConnected) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Найденные комнаты",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                nearbyState.discoveredRooms.forEachIndexed { idx, room ->
                    Surface(
                        shape = expressiveListItemShape(idx, nearbyState.discoveredRooms.size),
                        color = scheme.surfaceContainerHigh,
                    ) {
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
                                MemberAvatar(room.hostName, "#E67E35", size = 36.dp)
                                Column {
                                    Text(room.groupName, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                    Text("Хост: ${room.hostName}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                }
                            }
                            Button(
                                onClick = { onConnectRoom(room.endpointId) },
                                enabled = !isConnecting,
                                shape = CircleShape,
                            ) {
                                if (isConnecting) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Text("Войти")
                                }
                            }
                        }
                    }
                }
            }
        }

        val active = isSearching || isConnecting || isConnected
        if (active) {
            FilledTonalButton(
                onClick = onStopNearby,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                ),
            ) {
                Text(if (isConnected) "Выйти из комнаты" else "Остановить поиск")
            }
        } else {
            Button(
                onClick = onStartDiscover,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
            ) {
                Text("Искать комнату рядом")
            }
        }
    }

    if (nearbyState.errorMessage != null) {
        Text(
            text = nearbyState.errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.error,
        )
    }
}

@Composable
private fun FileTabContent(
    onExportFile: () -> Unit,
    onImportFileRequested: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text = "Резервный способ для тех, кто далеко: отправьте зашифрованный файл комнаты в Telegram, Quick Share или любой мессенджер. После импорта у друга включится авто-синк.",
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, tint = scheme.onPrimaryContainer)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Файл комнаты .razdeli", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text("Содержит ключ комнаты и всю историю чеков", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }

    Button(
        onClick = onExportFile,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = CircleShape,
    ) {
        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Отправить файл .razdeli")
    }

    FilledTonalButton(
        onClick = onImportFileRequested,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = CircleShape,
    ) {
        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Открыть полученный .razdeli")
    }
}
