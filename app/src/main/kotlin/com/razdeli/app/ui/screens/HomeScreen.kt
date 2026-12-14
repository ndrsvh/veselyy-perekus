package com.razdeli.app.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.data.GroupListItem
import com.razdeli.app.data.LocalProfile
import com.razdeli.app.sync.AppUpdateState
import com.razdeli.app.sync.RelaySyncState
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.StatusRingIcon
import com.razdeli.app.ui.components.parseHexColor
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroChip
import com.razdeli.app.ui.heroui.HeroChipVariant
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroInput
import com.razdeli.app.ui.heroui.HeroRadius
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.app.ui.theme.AvatarPaletteHex
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.balance.OptimalSettlementSolver
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.MemberState
import com.razdeli.domain.crdt.ReceiptState
import com.razdeli.domain.money.MoneyMath
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val TIME_FMT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("HH:mm", Locale.forLanguageTag("ru"))
}
private val DAY_FMT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("d MMM", Locale.forLanguageTag("ru"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    profile: LocalProfile?,
    groups: List<GroupListItem>,
    groupState: GroupState?,
    balanceSummary: BalanceSummary?,
    presentMemberIds: Set<String>,
    nearbyPeersCount: Int,
    relaySyncState: RelaySyncState = RelaySyncState(),
    lanPeersCount: Int = 0,
    appUpdateState: AppUpdateState = AppUpdateState(1, "1.0"),
    onInstallUpdate: () -> Unit = {},
    localAiReady: Boolean,
    onOpenSettings: () -> Unit,
    onOpenAiSheet: () -> Unit,
    onTogglePresence: (String) -> Unit,
    onSelectGroup: (String) -> Unit,
    onCreateGroup: (String) -> Unit,
    onRenameGroup: (groupId: String, newName: String) -> Unit = { _, _ -> },
    onDeleteGroup: (groupId: String) -> Unit = {},
    onJoinFriendRoom: () -> Unit,
    onOpenReceipt: (String) -> Unit,
    onQuickScanCamera: () -> Unit,
    onQuickPickGallery: () -> Unit,
    onOpenManualReceipt: () -> Unit,
    onOpenSettle: () -> Unit,
    onOpenSync: () -> Unit,
    onAddMember: (name: String, colorHex: String) -> Unit,
    onUpdateMember: (memberId: String, name: String, colorHex: String) -> Unit = { _, _, _ -> },
    onPickMemberPhoto: (memberId: String, uri: Uri) -> Unit = { _, _ -> },
    onDeleteMemberPhoto: (memberId: String) -> Unit = {},
) {
    val hero = HeroTheme.colors
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var showAddMemberDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<MemberState?>(null) }
    var showGroupsSheet by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var renamingGroup by remember { mutableStateOf<GroupListItem?>(null) }
    var deletingGroup by remember { mutableStateOf<GroupListItem?>(null) }

    val state = groupState ?: return
    val summary = balanceSummary ?: return

    val suggestedMember = remember(state.members, summary.suggestedPayerId) {
        summary.suggestedPayerId?.let { state.members[it] }
    }
    val suggestedBalance = remember(summary) {
        summary.suggestedPayerId?.let { summary.memberBalancesMinor[it] ?: 0L } ?: 0L
    }
    val sortedMembers = remember(state.members, summary.memberBalancesMinor) {
        state.members.values.sortedByDescending { summary.memberBalancesMinor[it.memberId] ?: 0L }
    }
    val maxAbsBalance = remember(summary.memberBalancesMinor) {
        maxOf(1L, summary.memberBalancesMinor.values.maxOfOrNull { abs(it) } ?: 1L)
    }
    val sortedReceipts = remember(state.receipts) {
        state.receipts.values.sortedByDescending { it.purchasedAtMs }
    }
    val totalSpentMinor = remember(sortedReceipts) {
        sortedReceipts.sumOf { it.totalMinor }
    }
    val optimalTransferCount = remember(summary.memberBalancesMinor) {
        OptimalSettlementSolver.solve(summary.memberBalancesMinor).size
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = hero.background,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = hero.content1.copy(alpha = 0.94f),
                ),
                title = {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showGroupsSheet = true }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = state.name.ifEmpty { "Весёлый перекус" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            color = hero.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Мои комнаты",
                            tint = hero.foregroundMuted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
                actions = {
                    val syncOnline = nearbyPeersCount > 0 || lanPeersCount > 0 ||
                        (relaySyncState.enabled && relaySyncState.reachableRelays > 0)
                    val syncPulseTransition = rememberInfiniteTransition(label = "heroSyncPulse")
                    val syncPulseAlpha by syncPulseTransition.animateFloat(
                        initialValue = 0.40f,
                        targetValue = 1.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1500, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "syncDotAlpha",
                    )

                    Surface(
                        shape = CircleShape,
                        color = if (hero.isDark) hero.content1.copy(alpha = 0.85f) else hero.content1,
                        border = androidx.compose.foundation.BorderStroke(1.dp, hero.dividerStrong),
                        onClick = onOpenSync,
                        modifier = Modifier
                            .height(34.dp)
                            .animateContentSize(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (relaySyncState.syncing) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = hero.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                            } else if (syncOnline) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .graphicsLayer { alpha = syncPulseAlpha }
                                        .clip(CircleShape)
                                        .background(hero.success)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    tint = hero.foregroundMuted,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            val syncLabel = when {
                                relaySyncState.syncing -> "Синк"
                                nearbyPeersCount > 0 -> "Рядом ($nearbyPeersCount)"
                                lanPeersCount > 0 -> "Wi-Fi ($lanPeersCount)"
                                syncOnline -> "В сети"
                                else -> "Синк"
                            }
                            Text(
                                text = syncLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foreground,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    if (profile != null) {
                        MemberAvatar(
                            name = profile.displayName,
                            colorHex = profile.avatarColorHex,
                            size = 36.dp,
                            memberId = profile.memberId,
                            bordered = true,
                            ringColor = hero.dividerStrong,
                            ringGapColor = hero.background,
                            modifier = Modifier
                                .padding(end = 14.dp)
                                .clickable(onClick = onOpenSettings),
                        )
                    } else {
                        HeroIconButton(
                            icon = Icons.Rounded.Settings,
                            contentDescription = "Настройки",
                            onClick = onOpenSettings,
                            size = 36.dp,
                            shape = CircleShape,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                // В монохромном HeroUI — чистый контрастный холст без цветного тумана;
                // при выборе цветного акцента — деликатный aurora-ореол
                .then(
                    if (!hero.isMonochrome) {
                        Modifier.background(
                            Brush.radialGradient(
                                colors = listOf(
                                    hero.primary.copy(alpha = if (hero.isDark) 0.14f else 0.07f),
                                    Color.Transparent,
                                ),
                                center = Offset(940f, 180f),
                                radius = 780f,
                            )
                        )
                    } else Modifier
                )
                .padding(innerPadding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = 118.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (appUpdateState.hasUpdate && appUpdateState.availableRelease != null) {
                    item(key = "ota_update_banner") {
                        val rel = appUpdateState.availableRelease
                        HeroCard(
                            borderColor = hero.primary.copy(alpha = 0.5f),
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(hero.primaryFlat),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            tint = hero.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "Доступна версия ${rel.versionName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = hero.foreground,
                                        )
                                        Text(
                                            text = rel.changelog.ifBlank { "Проверено подписью BIP-340 и SHA-256" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = hero.foregroundMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                HeroButton(
                                    onClick = onInstallUpdate,
                                    color = HeroColor.PRIMARY,
                                    variant = HeroButtonVariant.FLAT,
                                    height = 36.dp,
                                    loading = appUpdateState.downloading,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                ) {
                                    Text("Обновить", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                if (suggestedMember != null) {
                    item(key = "turn_card") {
                        HeroTurnCard(
                            suggestedMember = suggestedMember,
                            suggestedBalance = suggestedBalance,
                            members = state.members.values.toList(),
                            presentMemberIds = presentMemberIds,
                            onTogglePresence = onTogglePresence,
                            onOpenSettle = onOpenSettle,
                        )
                    }
                }

                item(key = "bento_stats") {
                    HeroBentoStatsRow(
                        receiptCount = sortedReceipts.size,
                        totalSpentMinor = totalSpentMinor,
                        transferCount = optimalTransferCount,
                        onOpenSettle = onOpenSettle,
                    )
                }

                item(key = "balances") {
                    HeroBalancesSection(
                        members = sortedMembers,
                        balances = summary.memberBalancesMinor,
                        maxAbsBalance = maxAbsBalance,
                        myMemberId = profile?.memberId,
                        onAddMemberClick = { showAddMemberDialog = true },
                        onEditMemberClick = { editingMember = it },
                        onOpenSettle = onOpenSettle,
                    )
                }

                item(key = "receipts") {
                    HeroReceiptsSection(
                        receipts = sortedReceipts,
                        members = state.members,
                        summary = summary,
                        myMemberId = profile?.memberId,
                        onOpenReceipt = onOpenReceipt,
                    )
                }

                if (!localAiReady) {
                    item(key = "ai_banner") {
                        HeroCard(
                            onClick = onOpenAiSheet,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(hero.secondaryFlat),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = hero.secondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Локальный ИИ Gemma 4",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = hero.foreground,
                                    )
                                    Text(
                                        text = "Офлайн-модель для сложных и помятых чеков",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = hero.foregroundMuted,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = hero.foregroundMuted,
                                )
                            }
                        }
                    }
                }
            }

            // Мягкая подложка снизу под HeroUI доком
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(98.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, hero.background.copy(alpha = 0.92f), hero.background)
                        )
                    )
            )

            // Фирменная левитирующая пилюля HeroUI (glass pill + specular top border + shadow CTA)
            val dockBorderBrush = if (hero.isDark) {
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))
                )
            } else {
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.04f))
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .shadow(
                        elevation = if (hero.isDark) 24.dp else 18.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = if (hero.isDark) 0.70f else 0.14f),
                        spotColor = Color.Black.copy(alpha = if (hero.isDark) 0.80f else 0.16f),
                    )
                    .clip(CircleShape)
                    .background(if (hero.isDark) Color(0xEC141418) else Color(0xF5FFFFFF))
                    .border(1.dp, dockBorderBrush, CircleShape)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeroIconButton(
                        icon = Icons.Rounded.PhotoLibrary,
                        contentDescription = "Скриншот из галереи",
                        onClick = onQuickPickGallery,
                        variant = HeroButtonVariant.LIGHT,
                        shape = CircleShape,
                        size = 44.dp,
                    )
                    HeroIconButton(
                        icon = Icons.Rounded.EditNote,
                        contentDescription = "Ввести вручную",
                        onClick = onOpenManualReceipt,
                        variant = HeroButtonVariant.LIGHT,
                        shape = CircleShape,
                        size = 44.dp,
                    )
                    HeroIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Настройки",
                        onClick = onOpenSettings,
                        variant = HeroButtonVariant.LIGHT,
                        shape = CircleShape,
                        size = 44.dp,
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    HeroButton(
                        onClick = onQuickScanCamera,
                        color = HeroColor.PRIMARY,
                        variant = if (hero.isMonochrome) HeroButtonVariant.SOLID else HeroButtonVariant.SHADOW,
                        shape = CircleShape,
                        height = 44.dp,
                        contentPadding = PaddingValues(horizontal = 20.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Снять чек",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    // Шторка управления комнатами в стиле HeroUI
    if (showGroupsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showGroupsSheet = false },
            containerColor = hero.content1,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Мои комнаты",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = hero.foreground,
                        )
                        Text(
                            text = "Переключайте, переименовывайте или создавайте новые",
                            style = MaterialTheme.typography.bodySmall,
                            color = hero.foregroundMuted,
                        )
                    }
                    HeroIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        onClick = { showGroupsSheet = false },
                        size = 36.dp,
                        iconSize = 18.dp,
                    )
                }

                HeroCard(
                    backgroundColor = hero.content2,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    groups.forEachIndexed { idx, item ->
                        val active = item.groupId == state.groupId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (active) hero.primaryFlat else Color.Transparent)
                                .clickable {
                                    onSelectGroup(item.groupId)
                                    showGroupsSheet = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                MemberAvatar(
                                    name = item.name,
                                    colorHex = AvatarPaletteHex[idx % AvatarPaletteHex.size],
                                    size = 38.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (active) hero.primary else hero.foreground,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Участников: ${item.memberCount}, чеков: ${item.receiptCount}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = hero.foregroundMuted,
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { renamingGroup = item },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Переименовать",
                                        tint = hero.foregroundMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { deletingGroup = item },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Удалить",
                                        tint = hero.danger,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        if (idx < groups.lastIndex) {
                            HorizontalDivider(color = hero.divider)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HeroButton(
                        onClick = {
                            showGroupsSheet = false
                            showCreateGroupDialog = true
                        },
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.SHADOW,
                        height = 46.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Новая", style = MaterialTheme.typography.labelLarge)
                    }

                    HeroButton(
                        onClick = {
                            showGroupsSheet = false
                            onJoinFriendRoom()
                        },
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.FLAT,
                        height = 46.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Войти", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    val groupToRename = renamingGroup
    if (groupToRename != null) {
        var editedName by remember(groupToRename.groupId) { mutableStateOf(groupToRename.name) }
        AlertDialog(
            onDismissRequest = { renamingGroup = null },
            containerColor = hero.content1,
            title = { Text("Переименовать комнату", color = hero.foreground) },
            text = {
                HeroInput(
                    value = editedName,
                    onValueChange = { editedName = it },
                    placeholder = "Название комнаты",
                )
            },
            confirmButton = {
                HeroButton(
                    onClick = {
                        if (editedName.isNotBlank()) {
                            onRenameGroup(groupToRename.groupId, editedName)
                            renamingGroup = null
                        }
                    },
                    height = 38.dp,
                ) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { renamingGroup = null }) { Text("Отмена") }
            },
        )
    }

    val groupToDelete = deletingGroup
    if (groupToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            containerColor = hero.content1,
            title = { Text("Удалить комнату?", color = hero.foreground) },
            text = {
                Text(
                    text = "Комната «${groupToDelete.name}» и все её чеки (${groupToDelete.receiptCount}) будут удалены с этого устройства.",
                    color = hero.foregroundMuted,
                )
            },
            confirmButton = {
                HeroButton(
                    onClick = {
                        onDeleteGroup(groupToDelete.groupId)
                        deletingGroup = null
                        showGroupsSheet = false
                    },
                    color = HeroColor.DANGER,
                    variant = HeroButtonVariant.FLAT,
                    height = 38.dp,
                ) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { deletingGroup = null }) { Text("Отмена") }
            },
        )
    }

    val memberToEdit = editingMember
    if (memberToEdit != null) {
        AvatarEditorSheet(
            title = if (memberToEdit.memberId == profile?.memberId) "Мой профиль" else "Участник",
            memberId = memberToEdit.memberId,
            initialName = memberToEdit.displayName,
            initialAvatarEncoded = memberToEdit.avatarColorHex,
            onDismiss = { editingMember = null },
            onSave = { name, encoded ->
                onUpdateMember(memberToEdit.memberId, name, encoded)
                editingMember = null
            },
            onPickPhoto = { uri -> onPickMemberPhoto(memberToEdit.memberId, uri) },
            onDeletePhoto = { onDeleteMemberPhoto(memberToEdit.memberId) },
        )
    }

    if (showCreateGroupDialog) {
        var newGroupName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            containerColor = hero.content1,
            title = { Text("Новая комната", color = hero.foreground) },
            text = {
                HeroInput(
                    value = newGroupName,
                    onValueChange = { newGroupName = it },
                    placeholder = "Например, Поездка в горы",
                )
            },
            confirmButton = {
                HeroButton(
                    onClick = {
                        if (newGroupName.isNotBlank()) {
                            onCreateGroup(newGroupName)
                            showCreateGroupDialog = false
                        }
                    },
                    height = 38.dp,
                ) { Text("Создать") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) { Text("Отмена") }
            },
        )
    }

    if (showAddMemberDialog) {
        var newName by remember { mutableStateOf("") }
        var pickedHex by remember { mutableStateOf(AvatarPaletteHex[(state.members.size) % AvatarPaletteHex.size]) }
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            containerColor = hero.content1,
            title = { Text("Добавить друга", color = hero.foreground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HeroInput(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = "Имя участника",
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AvatarPaletteHex.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .then(if (hex == pickedHex) Modifier.border(2.5.dp, hero.foreground, CircleShape) else Modifier)
                                    .clickable { pickedHex = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                HeroButton(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onAddMember(newName, pickedHex)
                            showAddMemberDialog = false
                        }
                    },
                    height = 38.dp,
                ) { Text("Добавить") }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) { Text("Отмена") }
            },
        )
    }
}

/**
 * Флагманская HeroUI Pro карточка в духе официальных примеров heroui.com:
 * - чистый воздух и смелая типографика без «коробок внутри коробок»;
 * - мягкий внутренний градиент-ореол;
 * - фирменный матовый футер (`isFooterBlurred`) с интерактивными круглыми аватарами `<Avatar isBordered />`
 *   для выбора присутствующих за столом.
 */
@Composable
private fun HeroTurnCard(
    suggestedMember: MemberState,
    suggestedBalance: Long,
    members: List<MemberState>,
    presentMemberIds: Set<String>,
    onTogglePresence: (String) -> Unit,
    onOpenSettle: () -> Unit,
) {
    val hero = HeroTheme.colors
    val haptic = LocalHapticFeedback.current

    val animatedHeroBalance by animateFloatAsState(
        targetValue = suggestedBalance.toFloat(),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "heroBalanceRoll",
    )
    val amountColor by animateColorAsState(
        targetValue = when {
            suggestedBalance < 0L -> hero.danger
            suggestedBalance > 0L -> hero.success
            else -> hero.foreground
        },
        animationSpec = tween(220),
        label = "heroAmountColor",
    )

    HeroCard(
        shape = RoundedCornerShape(22.dp),
        backgroundColor = hero.content1,
        borderColor = hero.dividerStrong,
        contentPadding = PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!hero.isMonochrome) {
                        Modifier.background(
                            Brush.radialGradient(
                                colors = listOf(
                                    hero.primary.copy(alpha = if (hero.isDark) 0.14f else 0.07f),
                                    Color.Transparent,
                                ),
                                center = Offset(920f, 40f),
                                radius = 640f,
                            )
                        )
                    } else Modifier
                )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Верхний воздушный блок без лишних рамок
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "ОЧЕРЕДЬ ПЛАТИТЬ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = hero.foregroundMuted,
                        )
                        HeroChip(
                            text = "${presentMemberIds.size} из ${members.size} за столом",
                            color = HeroColor.SUCCESS,
                            variant = HeroChipVariant.DOT,
                        )
                    }

                    AnimatedContent(
                        targetState = suggestedMember,
                        transitionSpec = {
                            (fadeIn(tween(220)) + scaleIn(initialScale = 0.96f)) togetherWith
                                (fadeOut(tween(140)) + scaleOut(targetScale = 0.97f))
                        },
                        label = "heroMemberSwap",
                    ) { member ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            MemberAvatar(
                                name = member.displayName,
                                colorHex = member.avatarColorHex,
                                size = 56.dp,
                                memberId = member.memberId,
                                bordered = true,
                                ringColor = hero.primary,
                                ringGapColor = hero.content1,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = member.displayName,
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.6).sp,
                                    color = hero.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (suggestedBalance < 0L) "Наибольший минус в компании" else "Все сейчас в расчёте",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = hero.foregroundMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Чистый открытый блок суммы + компактная пилюля «Закрыть» (без вложенной коробки)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Текущий баланс",
                                style = MaterialTheme.typography.labelSmall,
                                color = hero.foregroundMuted,
                            )
                            FormattedMoneyText(
                                minor = animatedHeroBalance.toLong(),
                                withSign = true,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = amountColor,
                            )
                        }
                        HeroButton(
                            onClick = onOpenSettle,
                            color = HeroColor.PRIMARY,
                            variant = if (hero.isMonochrome) HeroButtonVariant.BORDERED else HeroButtonVariant.FLAT,
                            shape = CircleShape,
                            height = 38.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp),
                        ) {
                            Text("Закрыть", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Фирменный контрастный футер HeroUI: интерактивный ряд аватаров «За столом»
                HorizontalDivider(color = hero.divider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(hero.content2)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    members.forEach { member ->
                        val on = member.memberId in presentMemberIds
                        val avatarAlpha by animateFloatAsState(
                            targetValue = if (on) 1f else 0.36f,
                            animationSpec = tween(200),
                            label = "presAlpha_${member.memberId}",
                        )
                        val avatarScale by animateFloatAsState(
                            targetValue = if (on) 1f else 0.90f,
                            animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium),
                            label = "presScale_${member.memberId}",
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .graphicsLayer {
                                    alpha = avatarAlpha
                                    scaleX = avatarScale
                                    scaleY = avatarScale
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTogglePresence(member.memberId)
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            MemberAvatar(
                                name = member.displayName,
                                colorHex = member.avatarColorHex,
                                size = 40.dp,
                                memberId = member.memberId,
                                bordered = on,
                                ringColor = hero.primary,
                                ringGapColor = if (hero.isDark) Color(0xFF1E1E24) else hero.content2,
                            )
                            Text(
                                text = member.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (on) hero.foreground else hero.foregroundMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBentoStatsRow(
    receiptCount: Int,
    totalSpentMinor: Long,
    transferCount: Int,
    onOpenSettle: () -> Unit,
) {
    val hero = HeroTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HeroCard(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(hero.primaryFlat),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                        contentDescription = null,
                        tint = hero.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = MoneyMath.formatRubles(totalSpentMinor),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = hero.foreground,
                        maxLines = 1,
                    )
                    Text(
                        text = formatReceiptsCountRu(receiptCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = hero.foregroundMuted,
                        maxLines = 1,
                    )
                }
            }
        }

        HeroCard(
            modifier = Modifier.weight(1f),
            onClick = onOpenSettle,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(hero.secondaryFlat),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = hero.secondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (transferCount == 0) "Всё закрыто" else formatTransfersCountRu(transferCount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = hero.foreground,
                        maxLines = 1,
                    )
                    Text(
                        text = if (transferCount == 0) "Долгов нет" else "Оптимум расчёта",
                        style = MaterialTheme.typography.bodySmall,
                        color = hero.foregroundMuted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroBalancesSection(
    members: List<MemberState>,
    balances: Map<String, Long>,
    maxAbsBalance: Long,
    myMemberId: String?,
    onAddMemberClick: () -> Unit,
    onEditMemberClick: (MemberState) -> Unit,
    onOpenSettle: () -> Unit,
) {
    val hero = HeroTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Баланс группы",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = hero.foregroundMuted,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroIconButton(
                    icon = Icons.Rounded.PersonAdd,
                    contentDescription = "Добавить друга",
                    onClick = onAddMemberClick,
                    size = 32.dp,
                    iconSize = 17.dp,
                    shape = RoundedCornerShape(HeroRadius.Small),
                )
                HeroButton(
                    onClick = onOpenSettle,
                    color = HeroColor.PRIMARY,
                    variant = HeroButtonVariant.LIGHT,
                    height = 32.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text("Закрыть долги", style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }

        HeroCard(contentPadding = PaddingValues(0.dp)) {
            members.forEachIndexed { idx, member ->
                val bal = balances[member.memberId] ?: 0L
                val balColor = when {
                    bal > 0L -> hero.success
                    bal < 0L -> hero.danger
                    else -> hero.foregroundMuted
                }
                val balPillBg = when {
                    bal > 0L -> hero.successFlat
                    bal < 0L -> hero.dangerFlat
                    else -> hero.content2
                }
                val barFraction = (abs(bal).toFloat() / maxAbsBalance.toFloat()).coerceIn(0f, 1f)
                val animatedBar by animateFloatAsState(
                    targetValue = if (bal == 0L) 0f else barFraction,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                    label = "heroBar_${member.memberId}",
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditMemberClick(member) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        MemberAvatar(
                            name = member.displayName,
                            colorHex = member.avatarColorHex,
                            size = 40.dp,
                            memberId = member.memberId,
                            bordered = member.memberId == myMemberId,
                            ringColor = hero.primary,
                            ringGapColor = hero.content1,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = member.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = hero.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (member.memberId == myMemberId) {
                                    Surface(
                                        shape = CircleShape,
                                        color = hero.primaryFlat,
                                    ) {
                                        Text(
                                            text = "вы",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = hero.primary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                            LinearProgressIndicator(
                                progress = { animatedBar },
                                color = balColor,
                                trackColor = hero.content2,
                                strokeCap = StrokeCap.Round,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(4.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(HeroRadius.Small),
                        color = balPillBg,
                    ) {
                        FormattedMoneyText(
                            minor = bal,
                            withSign = true,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = balColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                }

                if (idx < members.lastIndex) {
                    HorizontalDivider(
                        color = hero.divider,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroReceiptsSection(
    receipts: List<ReceiptState>,
    members: Map<String, MemberState>,
    summary: BalanceSummary,
    myMemberId: String?,
    onOpenReceipt: (String) -> Unit,
) {
    val hero = HeroTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Недавние чеки",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = hero.foregroundMuted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        if (receipts.isEmpty()) {
            HeroCard(contentPadding = PaddingValues(24.dp)) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Чеков пока нет. Нажмите «Снять чек» внизу.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = hero.foregroundMuted,
                    )
                }
            }
        } else {
            HeroCard(contentPadding = PaddingValues(0.dp)) {
                receipts.forEachIndexed { idx, receipt ->
                    val bd = summary.receiptBreakdowns[receipt.receiptId]
                    val payerName = members[receipt.paidByMemberId]?.displayName ?: "Участник"
                    val unassigned = bd?.unassignedItemIds?.size ?: 0
                    val doneCount = receipt.items.size - unassigned
                    val myShare = myMemberId?.let { bd?.memberConsumedMinor?.get(it) ?: 0L } ?: 0L
                    val dateText = remember(receipt.purchasedAtMs) { formatReceiptDateFast(receipt.purchasedAtMs) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenReceipt(receipt.receiptId) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            StatusRingIcon(doneCount = doneCount, totalCount = receipt.items.size)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = receipt.merchantName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = hero.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "$payerName, $dateText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = hero.foregroundMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                FormattedMoneyText(
                                    minor = receipt.totalMinor,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = hero.foreground,
                                )
                                if (unassigned > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = hero.warningFlat,
                                    ) {
                                        Text(
                                            text = "Осталось $unassigned",
                                            color = hero.warning,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                } else if (myShare > 0L) {
                                    Surface(
                                        shape = CircleShape,
                                        color = hero.successFlat,
                                    ) {
                                        Text(
                                            text = "вы ${MoneyMath.formatRubles(myShare)}",
                                            color = hero.success,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = hero.foregroundSubtle,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (idx < receipts.lastIndex) {
                        HorizontalDivider(
                            color = hero.divider,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatReceiptsCountRu(n: Int): String {
    val mod100 = n % 100
    val mod10 = n % 10
    val word = when {
        mod100 in 11..14 -> "чеков"
        mod10 == 1 -> "чек"
        mod10 in 2..4 -> "чека"
        else -> "чеков"
    }
    return "$n $word"
}

private fun formatTransfersCountRu(n: Int): String {
    val mod100 = n % 100
    val mod10 = n % 10
    val word = when {
        mod100 in 11..14 -> "переводов"
        mod10 == 1 -> "перевод"
        mod10 in 2..4 -> "перевода"
        else -> "переводов"
    }
    return "$n $word"
}

private fun formatReceiptDateFast(epochMs: Long): String {
    val diffHours = (System.currentTimeMillis() - epochMs) / (1000L * 60 * 60)
    return if (diffHours < 24) {
        TIME_FMT.get()!!.format(Date(epochMs))
    } else {
        DAY_FMT.get()!!.format(Date(epochMs))
    }
}
