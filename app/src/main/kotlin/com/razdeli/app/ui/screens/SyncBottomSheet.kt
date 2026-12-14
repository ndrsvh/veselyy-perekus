package com.razdeli.app.ui.screens

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.razdeli.app.sync.NearbyMode
import com.razdeli.app.sync.NearbyRoomManager
import com.razdeli.app.sync.NearbyRoomState
import com.razdeli.app.ui.SyncSheetRole
import com.razdeli.app.ui.SyncSheetState
import com.razdeli.app.ui.SyncSheetTab
import com.razdeli.app.ui.components.AppleSegmentedControl
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.NearbyOrbAnimation
import com.razdeli.app.ui.components.appleClickable
import com.razdeli.app.ui.components.glassBorder
import com.razdeli.app.ui.theme.LocalRazdeliColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncBottomSheet(
    sheetState: SyncSheetState,
    groupName: String,
    myDisplayName: String,
    nearbyState: NearbyRoomState,
    onDismiss: () -> Unit,
    onSelectTab: (SyncSheetTab) -> Unit,
    onSelectRole: (SyncSheetRole) -> Unit,
    onStartHost: () -> Unit,
    onStartDiscover: () -> Unit,
    onConnectRoom: (String) -> Unit,
    onStopNearby: () -> Unit,
    onExportFile: () -> Unit,
    onImportFileRequested: () -> Unit,
) {
    val colors = LocalRazdeliColors.current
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
        containerColor = colors.surface1,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Обмен с друзьями",
                    color = colors.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.surface2)
                        .appleClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = colors.text, modifier = Modifier.size(16.dp))
                }
            }

            AppleSegmentedControl(
                leftLabel = "Рядом",
                rightLabel = "Файл .razdeli",
                selectedRight = sheetState.tab == SyncSheetTab.FILE,
                onSelectRight = { onSelectTab(if (it) SyncSheetTab.FILE else SyncSheetTab.NEARBY) },
            )

            if (sheetState.tab == SyncSheetTab.NEARBY) {
                AppleSegmentedControl(
                    leftLabel = "Раздать (хост)",
                    rightLabel = "Подключиться",
                    selectedRight = sheetState.role == SyncSheetRole.GUEST,
                    onSelectRight = { onSelectRole(if (it) SyncSheetRole.GUEST else SyncSheetRole.HOST) },
                )

                if (sheetState.role == SyncSheetRole.HOST) {
                    val isHosting = nearbyState.mode == NearbyMode.HOSTING
                    val cardShape = RoundedCornerShape(22.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(colors.surface2)
                            .background(Brush.verticalGradient(listOf(colors.accentSoft, Color.Transparent)))
                            .glassBorder(cardShape)
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NearbyOrbAnimation(active = isHosting)
                        Text(
                            text = if (isHosting) "Комната открыта" else "Раздать чеки за столом",
                            color = colors.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (isHosting) {
                                "Телефон $myDisplayName принимает отметки друзей и синхронизирует их без интернета."
                            } else {
                                "Ваш телефон станет временным сервером рядом. Друзья найдут вас за секунду."
                            },
                            color = colors.text2,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp,
                        )
                    }

                    if (nearbyState.connectedPeers.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.surface2)
                                .glassBorder(RoundedCornerShape(20.dp)),
                        ) {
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
                                        MemberAvatar(peer.displayName, "#5E6AD2", size = 32.dp)
                                        Column {
                                            Text(peer.displayName, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                            Text(
                                                text = if (peer.syncedEventsCount > 0) {
                                                    "Синхронизировано событий: ${peer.syncedEventsCount}"
                                                } else {
                                                    "Подключён за столом"
                                                },
                                                color = colors.text2,
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }
                                    Text(
                                        text = "В комнате",
                                        color = colors.pos,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.posSoft)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                if (idx < nearbyState.connectedPeers.lastIndex) {
                                    HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isHosting) colors.surface2 else colors.ctaBg)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
                            .appleClickable(haptic = true) {
                                if (isHosting) onStopNearby() else runWithNearbyPermissions(onStartHost)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isHosting) "Закрыть комнату" else "Открыть комнату рядом",
                            color = if (isHosting) colors.neg else colors.ctaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    // ЭКРАН ГОСТЯ: подключение к комнате плательщика
                    val isSearching = nearbyState.mode == NearbyMode.DISCOVERING
                    val isConnecting = nearbyState.mode == NearbyMode.CONNECTING
                    val isConnected = nearbyState.mode == NearbyMode.CONNECTED_AS_GUEST
                    val hostPeer = nearbyState.connectedPeers.firstOrNull()
                    val cardShape = RoundedCornerShape(22.dp)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(colors.surface2)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        if (isConnected) colors.posSoft else colors.accentSoft,
                                        Color.Transparent,
                                    )
                                )
                            )
                            .glassBorder(cardShape, accentGlow = if (isConnected) colors.pos else null)
                            .padding(horizontal = 18.dp, vertical = 22.dp),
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
                                else -> "Войти в комнату плательщика"
                            },
                            color = colors.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = when {
                                isConnected -> "Группа и чеки синхронизируются автоматически. Можно свернуть окно и отмечать свои блюда."
                                isSearching -> "Попросите плательщика открыть вкладку «Раздать» на его телефоне."
                                else -> "Интернет и общий Wi-Fi не нужны. Просто найдите комнату друга за столом и нажмите «Войти»."
                            },
                            color = colors.text2,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp,
                        )
                    }

                    if (isConnected) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.ctaBg)
                                .appleClickable(haptic = true, onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Перейти к чекам",
                                color = colors.ctaText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    if (nearbyState.discoveredRooms.isNotEmpty() && !isConnected) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Найденные комнаты",
                                color = colors.text2,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(colors.surface2)
                                    .glassBorder(RoundedCornerShape(20.dp)),
                            ) {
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
                                            MemberAvatar(room.hostName, "#E67E35", size = 36.dp)
                                            Column {
                                                Text(room.groupName, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                                Text("Хост: ${room.hostName}", color = colors.text2, fontSize = 12.5.sp)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .height(36.dp)
                                                .clip(CircleShape)
                                                .background(colors.accent)
                                                .appleClickable(haptic = true) { onConnectRoom(room.endpointId) }
                                                .padding(horizontal = 16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isConnecting) {
                                                CircularProgressIndicator(
                                                    color = Color.White,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            } else {
                                                Text("Войти", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                    if (idx < nearbyState.discoveredRooms.lastIndex) {
                                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSearching || isConnecting || isConnected) colors.surface2 else colors.ctaBg)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
                            .appleClickable(haptic = true) {
                                if (isSearching || isConnecting || isConnected) {
                                    onStopNearby()
                                } else {
                                    runWithNearbyPermissions(onStartDiscover)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when {
                                isConnected -> "Выйти из комнаты"
                                isSearching || isConnecting -> "Остановить поиск"
                                else -> "Искать комнату рядом"
                            },
                            color = if (isSearching || isConnecting || isConnected) colors.neg else colors.ctaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (nearbyState.errorMessage != null) {
                    Text(
                        text = nearbyState.errorMessage,
                        color = colors.neg,
                        fontSize = 12.5.sp,
                    )
                }
            } else {
                Text(
                    text = "Резервный способ для тех, кто уже уехал домой: отправьте файл через Quick Share, Telegram или любой мессенджер.",
                    color = colors.text2,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surface2)
                        .glassBorder(RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(colors.accent.copy(alpha = 0.85f), colors.accent))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Column {
                        Text("${groupName.ifEmpty { "razdeli" }}.razdeli", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("Зашифрованный пакет истории группы", color = colors.text2, fontSize = 12.5.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.ctaBg)
                            .appleClickable(haptic = true, onClick = onExportFile),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.IosShare, contentDescription = null, tint = colors.ctaText, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Отправить", color = colors.ctaText, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface2)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
                            .appleClickable(haptic = true, onClick = onImportFileRequested),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = colors.text, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Открыть файл", color = colors.text, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
