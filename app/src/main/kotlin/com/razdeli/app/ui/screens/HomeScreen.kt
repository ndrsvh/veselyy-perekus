package com.razdeli.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Unarchive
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.data.AppSkin
import com.razdeli.app.data.AvatarSpec
import com.razdeli.app.data.GroupListItem
import com.razdeli.app.data.HomeHeroStyle
import com.razdeli.app.data.LocalProfile
import com.razdeli.app.sync.AppUpdateState
import com.razdeli.app.sync.BankAppLauncher
import com.razdeli.app.sync.RelaySyncState
import com.razdeli.app.ui.components.AmbientBackdropCanvas
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.RollingMoneyText
import com.razdeli.app.ui.components.parseHexColor
import com.razdeli.app.ui.components.rememberTiltSensorState
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroInput
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.app.ui.theme.AvatarPaletteHex
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.balance.MemberBreakdownCalculator
import com.razdeli.domain.balance.OptimalSettlementSolver
import com.razdeli.domain.balance.ReceiptCategorizer
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.MemberState
import com.razdeli.domain.crdt.ReceiptState
import com.razdeli.domain.money.MoneyMath
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private val ROOM_EMOJI_OPTIONS = listOf("🍕", "✈️", "🏕️", "🍺", "🍔", "☕", "🚗", "🎉", "🏠", "🎳")

private val TIME_FMT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("HH:mm", Locale.forLanguageTag("ru"))
}
private val DAY_FMT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("d MMM", Locale.forLanguageTag("ru"))
}
private val SECTION_DAY_FMT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("d MMMM", Locale.forLanguageTag("ru"))
}

private fun formatReceiptDayHeader(epochMs: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = epochMs }
    val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    val dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Сегодня"
        sameYear && dayDiff == 1 -> "Вчера"
        else -> SECTION_DAY_FMT.get()?.format(Date(epochMs)).orEmpty()
    }
}

private fun applyRoomEmojiPrefix(currentName: String, emoji: String): String {
    val trimmed = currentName.trim()
    val stripped = ROOM_EMOJI_OPTIONS.firstOrNull { trimmed.startsWith(it) }
        ?.let { trimmed.removePrefix(it).trim() }
        ?: trimmed
    return if (emoji.isBlank()) stripped else "$emoji $stripped"
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalSharedTransitionApi::class,
)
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
    homeHeroStyle: HomeHeroStyle = HomeHeroStyle.TITANIUM_CARD,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onOpenSettings: () -> Unit,
    onOpenAiSheet: () -> Unit,
    onTogglePresence: (String) -> Unit,
    onSelectGroup: (String) -> Unit,
    onCreateGroup: (String) -> Unit,
    onRenameGroup: (groupId: String, newName: String) -> Unit = { _, _ -> },
    onDeleteGroup: (groupId: String) -> Unit = {},
    archivedGroupIds: Set<String> = emptySet(),
    onToggleGroupArchived: (groupId: String, archived: Boolean) -> Unit = { _, _ -> },
    onSyncNow: () -> Unit = {},
    onJoinFriendRoom: () -> Unit,
    onOpenReceipt: (String) -> Unit,
    onQuickScanCamera: () -> Unit,
    onQuickPickGallery: () -> Unit,
    onOpenManualReceipt: () -> Unit,
    onOpenManualReceiptForPayer: (payerMemberId: String) -> Unit = { _ -> },
    onOpenSettle: () -> Unit,
    onOpenSync: () -> Unit,
    onAddMember: (name: String, colorHex: String) -> Unit,
    onUpdateMember: (memberId: String, name: String, colorHex: String) -> Unit = { _, _, _ -> },
    onMergeMembers: (sourceId: String, targetId: String) -> Unit = { _, _ -> },
    onUpdateMemberSbp: (memberId: String, phone: String?, bank: String?) -> Unit = { _, _, _ -> },
    onCopyToast: (String) -> Unit = {},
    onPickMemberPhoto: (memberId: String, uri: Uri) -> Unit = { _, _ -> },
    onDeleteMemberPhoto: (memberId: String) -> Unit = {},
) {
    val hero = HeroTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var manualRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(relaySyncState.syncing) {
        if (!relaySyncState.syncing) {
            manualRefreshing = false
        }
    }
    val isTopBarScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 28
        }
    }
    val topBarContainerColor by animateColorAsState(
        targetValue = if (isTopBarScrolled) hero.content1 else hero.background.copy(alpha = 0f),
        animationSpec = tween(220),
        label = "homeTopBarBg",
    )

    var showAddMemberDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<MemberState?>(null) }
    var showGroupsSheet by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var renamingGroup by remember { mutableStateOf<GroupListItem?>(null) }
    var deletingGroup by remember { mutableStateOf<GroupListItem?>(null) }
    var showAnalyticsSheet by remember { mutableStateOf(false) }
    var showRouletteSheet by remember { mutableStateOf(false) }
    var breakdownMemberId by remember { mutableStateOf<String?>(null) }
    var sbpEditingMemberId by remember { mutableStateOf<String?>(null) }
    var showReceiptSearch by remember { mutableStateOf(false) }
    var receiptSearchQuery by remember { mutableStateOf("") }
    var onlyUnassignedReceipts by remember { mutableStateOf(false) }

    val state = groupState ?: return
    val summary = balanceSummary ?: return

    val duplicateCandidates = remember(state.members) {
        MemberBreakdownCalculator.findDuplicateMembers(state)
    }
    val myPreferredBank = remember(state.members, profile?.memberId) {
        profile?.memberId?.let { state.members[it]?.avatarColorHex }?.let { AvatarSpec.parse(it).sbpBank }
    }

    val suggestedMember = remember(state.members, summary.suggestedPayerId) {
        summary.suggestedPayerId?.let { state.members[it] }
    }
    val suggestedBalance = remember(summary) {
        summary.suggestedPayerId?.let { summary.memberBalancesMinor[it] ?: 0L } ?: 0L
    }
    val sortedMembers = remember(state.members, summary.memberBalancesMinor, presentMemberIds) {
        state.members.values.sortedWith(
            compareByDescending<MemberState> { it.memberId in presentMemberIds }
                .thenBy { summary.memberBalancesMinor[it.memberId] ?: 0L }
        )
    }
    val sortedReceipts = remember(state.receipts) {
        state.receipts.values.sortedByDescending { it.purchasedAtMs }
    }
    val unassignedReceiptsCount = remember(sortedReceipts, summary) {
        sortedReceipts.count { r ->
            val bd = summary.receiptBreakdowns[r.receiptId]
            bd != null && !bd.isFullyAssigned
        }
    }
    val filteredReceipts = remember(sortedReceipts, receiptSearchQuery, onlyUnassignedReceipts, summary) {
        val q = receiptSearchQuery.trim().lowercase()
        sortedReceipts.filter { r ->
            val passFilter = if (onlyUnassignedReceipts) {
                val bd = summary.receiptBreakdowns[r.receiptId]
                bd != null && !bd.isFullyAssigned
            } else true
            val passQuery = if (q.isEmpty()) true else {
                r.merchantName.lowercase().contains(q) ||
                    r.items.any { it.name.lowercase().contains(q) }
            }
            passFilter && passQuery
        }
    }
    val totalSpentMinor = remember(sortedReceipts) {
        sortedReceipts.sumOf { it.totalMinor }
    }
    val optimalTransferCount = remember(summary.memberBalancesMinor) {
        OptimalSettlementSolver.solve(summary.memberBalancesMinor).size
    }
    val presentCount = state.members.keys.count { it in presentMemberIds }

    val isRoomBalanced = optimalTransferCount == 0 && suggestedBalance == 0L

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(hero.background)
    ) {
        AmbientBackdropCanvas(
            primaryGlow = when {
                hero.skin == AppSkin.NOTHING_MONO -> hero.ambientGlow
                isRoomBalanced -> hero.success
                suggestedBalance < 0L -> hero.ambientGlow
                else -> hero.ambientGlow
            },
            secondaryGlow = if (isRoomBalanced) hero.ambientGlow else hero.ambientGlowSecondary,
            intensity = if (homeHeroStyle == HomeHeroStyle.EDITORIAL_GLOW) 1.2f else 0.92f,
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = topBarContainerColor,
                        scrolledContainerColor = topBarContainerColor,
                    ),
                title = {
                    Surface(
                        shape = CircleShape,
                        color = hero.content1,
                        border = BorderStroke(1.dp, hero.divider),
                        onClick = { showGroupsSheet = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = state.name.ifEmpty { "Весёлый перекус" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Мои комнаты",
                                tint = hero.foregroundMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                actions = {
                    val syncOnline = nearbyPeersCount > 0 || lanPeersCount > 0 ||
                        (relaySyncState.enabled && relaySyncState.reachableRelays > 0)

                    Surface(
                        shape = CircleShape,
                        color = hero.content1,
                        border = BorderStroke(1.dp, hero.divider),
                        onClick = onOpenSync,
                        modifier = Modifier.height(34.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (manualRefreshing && relaySyncState.syncing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = hero.primary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                } else if (syncOnline) {
                                    PulsingStatusDot(color = hero.success)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = null,
                                        tint = hero.foregroundMuted,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            val syncLabel = when {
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
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    HeroIconButton(
                        icon = Icons.Rounded.QrCode2,
                        contentDescription = "QR комнаты",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSync()
                        },
                        size = 34.dp,
                        iconSize = 18.dp,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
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
                .padding(innerPadding)
                .clipToBounds()
        ) {
            PullToRefreshBox(
                isRefreshing = manualRefreshing && relaySyncState.syncing,
                onRefresh = {
                    manualRefreshing = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSyncNow()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = 116.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Баннер доступного OTA-обновления
                if (appUpdateState.hasUpdate && appUpdateState.availableRelease != null) {
                    item(key = "ota_update_banner") {
                        val rel = appUpdateState.availableRelease
                        HeroCard(
                            borderColor = hero.primary.copy(alpha = 0.45f),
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
                                            .clip(CircleShape)
                                            .background(hero.content2),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            tint = hero.foreground,
                                            modifier = Modifier.size(18.dp),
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
                                            text = rel.changelog.ifBlank { "Проверено подписью BIP-340" },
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
                                    variant = HeroButtonVariant.SOLID,
                                    shape = CircleShape,
                                    height = 34.dp,
                                    loading = appUpdateState.downloading,
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                ) {
                                    Text("Обновить", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // 1. ГЛАВНЫЙ БЛОК КОМНАТЫ: Титановая карта (гироскоп + блик) или Чистая сцена с Ambient Glow
                item(key = "home_hero_stage") {
                    when (homeHeroStyle) {
                        HomeHeroStyle.TITANIUM_CARD -> TitaniumRoomPassCard(
                            roomName = state.name.ifEmpty { "Весёлый перекус" },
                            members = sortedMembers,
                            suggestedMember = suggestedMember,
                            suggestedBalance = suggestedBalance,
                            totalSpentMinor = totalSpentMinor,
                            receiptCount = sortedReceipts.size,
                            transferCount = optimalTransferCount,
                            onOpenSettle = onOpenSettle,
                            onOpenSync = onOpenSync,
                        )
                        HomeHeroStyle.EDITORIAL_GLOW -> EditorialHeroStage(
                            suggestedMember = suggestedMember,
                            suggestedBalance = suggestedBalance,
                            totalSpentMinor = totalSpentMinor,
                            receiptCount = sortedReceipts.size,
                            transferCount = optimalTransferCount,
                            onOpenSettle = onOpenSettle,
                            onOpenSync = onOpenSync,
                        )
                    }
                }

                // 2. ЕДИНАЯ ИНТЕРАКТИВНАЯ ЛЕНТА УЧАСТНИКОВ «ЗА СТОЛОМ» (заменяет кружки + дублирующую таблицу)
                item(key = "table_strip") {
                    UnifiedTableParticipantsStrip(
                        members = sortedMembers,
                        balances = summary.memberBalancesMinor,
                        presentMemberIds = presentMemberIds,
                        presentCount = presentCount,
                        suggestedPayerId = summary.suggestedPayerId,
                        myMemberId = profile?.memberId,
                        onTogglePresence = { id ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePresence(id)
                        },
                        onEditMember = { editingMember = it },
                        onOpenRoulette = { showRouletteSheet = true },
                        onAddMemberClick = { showAddMemberDialog = true },
                    )
                }

                // Авто-подсказка при обнаружении дублей участников (например, ручной «Петя» + зашедший друг)
                if (duplicateCandidates.isNotEmpty()) {
                    val dup = duplicateCandidates.first()
                    item(key = "duplicate_member_banner") {
                        HeroCard(
                            backgroundColor = hero.warningFlat,
                            borderColor = hero.warning.copy(alpha = 0.45f),
                            elevation = 0.dp,
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Merge,
                                    contentDescription = null,
                                    tint = hero.warning,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Два участника «${dup.targetMember.displayName}»",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = hero.foreground,
                                    )
                                    Text(
                                        text = "Можно склеить чеки и доли в одну карточку",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = hero.foregroundMuted,
                                    )
                                }
                                HeroButton(
                                    onClick = { onMergeMembers(dup.sourceMember.memberId, dup.targetMember.memberId) },
                                    color = HeroColor.WARNING,
                                    variant = HeroButtonVariant.SOLID,
                                    shape = CircleShape,
                                    height = 34.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                ) {
                                    Text("Склеить", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // 3. ЧЕКИ ВЕЧЕРА + ПОИСК, ФИЛЬТР «НЕРАЗОБРАННЫЕ» И ИТОГИ КОМПАНИИ
                item(key = "receipts_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, start = 2.dp, end = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Чеки вечера",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foregroundMuted,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (sortedReceipts.isNotEmpty()) {
                                    HeroIconButton(
                                        icon = Icons.Rounded.BarChart,
                                        contentDescription = "Итоги компании",
                                        onClick = { showAnalyticsSheet = true },
                                        size = 32.dp,
                                        iconSize = 17.dp,
                                        variant = HeroButtonVariant.FLAT,
                                        shape = CircleShape,
                                    )
                                }
                                if (sortedReceipts.size >= 2) {
                                    HeroIconButton(
                                        icon = if (showReceiptSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = "Поиск по чекам",
                                        onClick = {
                                            showReceiptSearch = !showReceiptSearch
                                            if (!showReceiptSearch) receiptSearchQuery = ""
                                        },
                                        size = 32.dp,
                                        iconSize = 17.dp,
                                        variant = if (showReceiptSearch) HeroButtonVariant.SOLID else HeroButtonVariant.FLAT,
                                        color = if (showReceiptSearch) HeroColor.PRIMARY else HeroColor.DEFAULT,
                                        shape = CircleShape,
                                    )
                                }
                                Text(
                                    text = "+ Вручную",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = hero.foreground,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(onClick = onOpenManualReceipt)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        if (showReceiptSearch) {
                            HeroInput(
                                value = receiptSearchQuery,
                                onValueChange = { receiptSearchQuery = it },
                                placeholder = "Поиск по заведению или блюду…",
                            )
                        }

                        if (unassignedReceiptsCount in 1 until sortedReceipts.size) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (!onlyUnassignedReceipts) hero.primary else hero.content1,
                                    border = BorderStroke(1.dp, if (!onlyUnassignedReceipts) hero.primary else hero.divider),
                                    onClick = { onlyUnassignedReceipts = false },
                                ) {
                                    Text(
                                        text = "Все (${sortedReceipts.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (!onlyUnassignedReceipts) hero.primaryForeground else hero.foreground,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (onlyUnassignedReceipts) hero.primary else hero.content1,
                                    border = BorderStroke(1.dp, if (onlyUnassignedReceipts) hero.primary else hero.divider),
                                    onClick = { onlyUnassignedReceipts = true },
                                ) {
                                    Text(
                                        text = "Неразобранные ($unassignedReceiptsCount)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (onlyUnassignedReceipts) hero.primaryForeground else hero.foreground,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (sortedReceipts.isEmpty()) {
                    item(key = "receipts_empty") {
                        HeroCard(
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(26.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Чеков пока нет",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = hero.foreground,
                                )
                                Text(
                                    text = "Нажмите на камеру справа внизу, чтобы сфотографировать первый чек.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = hero.foregroundMuted,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else if (filteredReceipts.isEmpty()) {
                    item(key = "receipts_search_empty") {
                        HeroCard(
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(20.dp),
                        ) {
                            Text(
                                text = "По запросу «${receiptSearchQuery.trim()}» ничего не найдено.",
                                style = MaterialTheme.typography.bodySmall,
                                color = hero.foregroundMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    val showDayHeaders = filteredReceipts.size > 1
                    filteredReceipts.forEachIndexed { idx, receipt ->
                        val dayLabel = formatReceiptDayHeader(receipt.purchasedAtMs)
                        val prevLabel = filteredReceipts.getOrNull(idx - 1)?.let { formatReceiptDayHeader(it.purchasedAtMs) }
                        if (showDayHeaders && dayLabel != prevLabel) {
                            item(key = "day_header_${dayLabel}_$idx") {
                                Text(
                                    text = dayLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = hero.foregroundSubtle,
                                    modifier = Modifier.padding(start = 4.dp, top = if (idx == 0) 0.dp else 4.dp),
                                )
                            }
                        }
                        item(key = receipt.receiptId) {
                            EditorialReceiptCard(
                                receipt = receipt,
                                members = state.members,
                                summary = summary,
                                myMemberId = profile?.memberId,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                                onClick = { onOpenReceipt(receipt.receiptId) },
                            )
                        }
                    }
                }

                // 4. Компактная плашка локальной Gemma 4 (только если ещё не установлена)
                if (!localAiReady) {
                    item(key = "ai_banner") {
                        HeroCard(
                            onClick = onOpenAiSheet,
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(hero.content2)
                                        .border(1.dp, hero.divider, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = hero.foreground,
                                        modifier = Modifier.size(18.dp),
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
                                    tint = hero.foregroundSubtle,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
            }

            // Мягкая подложка снизу под iOS-панелью
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, hero.background.copy(alpha = 0.90f), hero.background)
                        )
                    )
            )

            // Liquid Glass парящий остров навигации + отдельная круглая кнопка-затвор камеры
            val islandBorderBrush = if (hero.isDark) {
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f))
                )
            } else {
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.04f))
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Стеклянная пилюля навигации с верхним зеркальным бликом
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .shadow(
                            elevation = if (hero.isDark) 24.dp else 16.dp,
                            shape = CircleShape,
                            ambientColor = Color.Black.copy(alpha = if (hero.isDark) 0.72f else 0.14f),
                            spotColor = Color.Black.copy(alpha = if (hero.isDark) 0.82f else 0.16f),
                        )
                        .clip(CircleShape)
                        .background(hero.dockBackground)
                        .border(1.dp, islandBorderBrush, CircleShape),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DockPillTab(
                            label = "Чеки",
                            active = true,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { listState.animateScrollToItem(0) }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DockPillTab(
                            label = "Расчёт",
                            active = false,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenSettle()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DockPillTab(
                            label = "Галерея",
                            active = false,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onQuickPickGallery()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Отдельная контрастная кнопка-затвор камеры
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickScanCamera()
                    },
                    shape = CircleShape,
                    color = hero.primary,
                    contentColor = hero.primaryForeground,
                    modifier = Modifier
                        .size(56.dp)
                        .shadow(
                            elevation = if (hero.isDark) 20.dp else 14.dp,
                            shape = CircleShape,
                            ambientColor = Color.Black.copy(alpha = if (hero.isDark) 0.70f else 0.20f),
                            spotColor = Color.Black.copy(alpha = if (hero.isDark) 0.80f else 0.22f),
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = "Снять чек",
                            modifier = Modifier.size(23.dp),
                        )
                    }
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
                        shape = CircleShape,
                    )
                }

                val activeGroups = groups.filter { it.groupId !in archivedGroupIds || it.groupId == state.groupId }
                val archivedGroups = groups.filter { it.groupId in archivedGroupIds && it.groupId != state.groupId }
                var showArchivedSection by remember { mutableStateOf(false) }

                HeroCard(
                    backgroundColor = hero.content2,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    activeGroups.forEachIndexed { idx, item ->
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
                                if (activeGroups.size > 1) {
                                    IconButton(
                                        onClick = { onToggleGroupArchived(item.groupId, true) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Archive,
                                            contentDescription = "В архив",
                                            tint = hero.foregroundMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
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
                        if (idx < activeGroups.lastIndex) {
                            HorizontalDivider(color = hero.divider)
                        }
                    }
                }

                if (archivedGroups.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = hero.content2,
                            onClick = { showArchivedSection = !showArchivedSection },
                        ) {
                            Text(
                                text = if (showArchivedSection) "Скрыть архив (${archivedGroups.size})" else "Архив (${archivedGroups.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foregroundMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                        if (showArchivedSection) {
                            HeroCard(
                                backgroundColor = hero.content2,
                                contentPadding = PaddingValues(0.dp),
                            ) {
                                archivedGroups.forEachIndexed { idx, item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onToggleGroupArchived(item.groupId, false)
                                                onSelectGroup(item.groupId)
                                                showGroupsSheet = false
                                            }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = hero.foregroundMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "Чеков: ${item.receiptCount}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = hero.foregroundSubtle,
                                            )
                                        }
                                        IconButton(
                                            onClick = { onToggleGroupArchived(item.groupId, false) },
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Unarchive,
                                                contentDescription = "Вернуть из архива",
                                                tint = hero.foreground,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    if (idx < archivedGroups.lastIndex) {
                                        HorizontalDivider(color = hero.divider)
                                    }
                                }
                            }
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
                        variant = HeroButtonVariant.SOLID,
                        shape = CircleShape,
                        height = 46.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Новая", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }

                    HeroButton(
                        onClick = {
                            showGroupsSheet = false
                            onJoinFriendRoom()
                        },
                        color = HeroColor.DEFAULT,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                        height = 46.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Войти", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeroInput(
                        value = editedName,
                        onValueChange = { editedName = it },
                        placeholder = "Название комнаты",
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ROOM_EMOJI_OPTIONS.forEach { em ->
                            Surface(
                                shape = CircleShape,
                                color = if (editedName.trim().startsWith(em)) hero.primaryFlat else hero.content2,
                                border = BorderStroke(1.dp, if (editedName.trim().startsWith(em)) hero.primary else hero.divider),
                                onClick = { editedName = applyRoomEmojiPrefix(editedName, em) },
                            ) {
                                Text(text = em, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                HeroButton(
                    onClick = {
                        if (editedName.isNotBlank()) {
                            onRenameGroup(groupToRename.groupId, editedName)
                            renamingGroup = null
                        }
                    },
                    shape = CircleShape,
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
                    shape = CircleShape,
                    height = 38.dp,
                ) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { deletingGroup = null }) { Text("Отмена") }
            },
        )
    }

    val memberToEdit = editingMember?.let { snap -> state.members[snap.memberId] ?: snap }
    if (memberToEdit != null) {
        val mergeCandidates = remember(state.members, memberToEdit.memberId, profile?.memberId) {
            if (memberToEdit.memberId == profile?.memberId) {
                emptyList()
            } else {
                state.members.values
                    .filter { it.memberId != memberToEdit.memberId }
                    .sortedWith(
                        compareByDescending<MemberState> { it.displayName.equals(memberToEdit.displayName, ignoreCase = true) }
                            .thenByDescending { it.publicKeyDer.isNotEmpty() }
                            .thenBy { it.displayName.lowercase() }
                    )
            }
        }
        AvatarEditorSheet(
            title = if (memberToEdit.memberId == profile?.memberId) "Мой профиль" else "Участник",
            memberId = memberToEdit.memberId,
            initialName = memberToEdit.displayName,
            initialAvatarEncoded = memberToEdit.avatarColorHex,
            mergeTargets = mergeCandidates,
            onMergeInto = { targetId ->
                onMergeMembers(memberToEdit.memberId, targetId)
                editingMember = null
            },
            onDismiss = { editingMember = null },
            onSave = { name, encoded ->
                onUpdateMember(memberToEdit.memberId, name, encoded)
                editingMember = null
            },
            onPickPhoto = { uri -> onPickMemberPhoto(memberToEdit.memberId, uri) },
            onDeletePhoto = { onDeleteMemberPhoto(memberToEdit.memberId) },
        )
    }

    if (showRouletteSheet) {
        PayerRouletteSheet(
            allMembers = sortedMembers,
            initialSelectedIds = presentMemberIds,
            onDismiss = { showRouletteSheet = false },
            onCreateReceiptForWinner = { winnerId ->
                showRouletteSheet = false
                onOpenManualReceiptForPayer(winnerId)
            },
        )
    }

    if (showAnalyticsSheet) {
        GroupAnalyticsSheet(
            state = state,
            summary = summary,
            myMemberId = profile?.memberId,
            onDismiss = { showAnalyticsSheet = false },
            onSelectMember = { mid ->
                showAnalyticsSheet = false
                breakdownMemberId = mid
            },
            onSelectReceipt = onOpenReceipt,
        )
    }

    val detailMemberId = breakdownMemberId
    if (detailMemberId != null) {
        MemberBreakdownSheet(
            state = state,
            summary = summary,
            memberId = detailMemberId,
            isMe = detailMemberId == profile?.memberId,
            onDismiss = { breakdownMemberId = null },
            onCopySbp = { phoneVal, name ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("СБП $name", phoneVal))
                onCopyToast("Скопировали СБП ($name)")
            },
            onOpenBank = { phoneVal, name, bank ->
                val res = BankAppLauncher.copyAndOpenBank(
                    context = context,
                    phoneOrBadge = phoneVal,
                    recipientName = name,
                    preferredSenderBank = myPreferredBank,
                    recipientBank = bank,
                )
                onCopyToast(
                    if (res.launched && res.bankName != null) "Номер скопирован, открываем ${res.bankName}"
                    else "Номер СБП скопирован, вставьте в банке"
                )
            },
            onEditSbp = {
                breakdownMemberId = null
                sbpEditingMemberId = detailMemberId
            },
        )
    }

    val sbpEditId = sbpEditingMemberId
    val sbpEditMember = sbpEditId?.let { state.members[it] }
    if (sbpEditId != null && sbpEditMember != null) {
        val spec = remember(sbpEditMember.avatarColorHex) { AvatarSpec.parse(sbpEditMember.avatarColorHex) }
        val isMe = sbpEditId == profile?.memberId
        SbpEditorSheet(
            title = if (isMe) "Мои реквизиты СБП" else "СБП: ${sbpEditMember.displayName}",
            subtitle = if (isMe) "Синхронизируются во всех комнатах." else "Сохранятся для всех участников этой комнаты.",
            initialPhone = spec.sbpPhone.orEmpty(),
            initialBank = spec.sbpBank.orEmpty(),
            onDismiss = { sbpEditingMemberId = null },
            onSave = { phone, bank ->
                onUpdateMemberSbp(sbpEditId, phone, bank)
                sbpEditingMemberId = null
            },
        )
    }

    if (showCreateGroupDialog) {
        var newGroupName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            containerColor = hero.content1,
            title = { Text("Новая комната", color = hero.foreground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeroInput(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        placeholder = "Например, Поездка в горы",
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ROOM_EMOJI_OPTIONS.forEach { em ->
                            Surface(
                                shape = CircleShape,
                                color = if (newGroupName.trim().startsWith(em)) hero.primaryFlat else hero.content2,
                                border = BorderStroke(1.dp, if (newGroupName.trim().startsWith(em)) hero.primary else hero.divider),
                                onClick = { newGroupName = applyRoomEmojiPrefix(newGroupName, em) },
                            ) {
                                Text(text = em, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                HeroButton(
                    onClick = {
                        if (newGroupName.isNotBlank()) {
                            onCreateGroup(newGroupName)
                            showCreateGroupDialog = false
                        }
                    },
                    shape = CircleShape,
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
                    shape = CircleShape,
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
 * Титановая карта-пропуск комнаты в стиле Apple Card × Revolut Metal:
 * живой 3D-наклон от гироскопа, подвижный металлический specular-блик,
 * стек аватарок компании, Rolling Odometer баланс и 2 контрастные кнопки.
 */
@Composable
private fun TitaniumRoomPassCard(
    roomName: String,
    members: List<MemberState>,
    suggestedMember: MemberState?,
    suggestedBalance: Long,
    totalSpentMinor: Long,
    receiptCount: Int,
    transferCount: Int,
    onOpenSettle: () -> Unit,
    onOpenSync: () -> Unit,
) {
    val hero = HeroTheme.colors
    val density = LocalDensity.current.density
    val rawTiltState = rememberTiltSensorState(enabled = true)
    val tiltXState = animateFloatAsState(
        targetValue = rawTiltState.value.x,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "titaniumTiltX",
    )
    val tiltYState = animateFloatAsState(
        targetValue = rawTiltState.value.y,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "titaniumTiltY",
    )

    val isAllBalanced = transferCount == 0 && suggestedBalance == 0L
    val cardShape = RoundedCornerShape(28.dp)

    val cardGradient = when (hero.skin) {
        AppSkin.TITANIUM_BLUE -> listOf(
            Color(0xFF1D2C49),
            Color(0xFF111A2D),
            Color(0xFF0A101D),
        )
        AppSkin.NOTHING_MONO -> listOf(
            Color(0xFF191919),
            Color(0xFF0F0F0F),
            Color(0xFF070707),
        )
        AppSkin.OBSIDIAN_PAPER -> if (hero.isDark) {
            listOf(
                Color(0xFF1F2028),
                Color(0xFF131319),
                Color(0xFF0B0B0F),
            )
        } else {
            // Тёмный тёплый титан на светлой бумаге даёт максимальный флагманский контраст
            listOf(
                Color(0xFF232220),
                Color(0xFF161513),
                Color(0xFF0F0E0D),
            )
        }
    }

    val glareColor = when (hero.skin) {
        AppSkin.TITANIUM_BLUE -> Color(0xFF93C5FD)
        AppSkin.NOTHING_MONO -> Color(0xFFFFFFFF)
        AppSkin.OBSIDIAN_PAPER -> Color(0xFFFFFFFF)
    }

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            glareColor.copy(alpha = 0.34f),
            glareColor.copy(alpha = 0.10f),
            glareColor.copy(alpha = 0.04f),
            glareColor.copy(alpha = 0.18f),
        )
    )

    val statusDotColor = when {
        hero.skin == AppSkin.NOTHING_MONO && !isAllBalanced -> Color(0xFFEF4444)
        isAllBalanced || suggestedMember == null -> Color(0xFF34D399)
        else -> Color(0xFFFB7185)
    }

    val cardNumberColor = when {
        isAllBalanced -> Color(0xFFFAFAFC)
        suggestedBalance < 0L -> Color(0xFFFB7185)
        suggestedBalance > 0L -> Color(0xFF34D399)
        else -> Color(0xFFFAFAFC)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp)
            .graphicsLayer {
                rotationY = tiltXState.value * 5.0f
                rotationX = -tiltYState.value * 3.8f
                cameraDistance = 14f * density
            }
            .shadow(
                elevation = if (hero.isDark) 24.dp else 18.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = if (hero.isDark) 0.78f else 0.28f),
                spotColor = Color.Black.copy(alpha = if (hero.isDark) 0.85f else 0.34f),
            )
            .clip(cardShape)
            .background(Brush.linearGradient(cardGradient))
            .border(1.dp, rimBrush, cardShape)
    ) {
        // Живой металлический specular-блик, реагирующий на гироскоп
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val cx = w * (0.28f + tiltXState.value * 0.32f)
            val cy = h * (0.18f + tiltYState.value * 0.28f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glareColor.copy(alpha = 0.17f),
                        glareColor.copy(alpha = 0.06f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = w * 0.72f,
                ),
                radius = w * 0.72f,
                center = Offset(cx, cy),
            )
            // Вторичное нижнее отражение металла
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        statusDotColor.copy(alpha = 0.11f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.88f, h * 0.92f),
                    radius = w * 0.52f,
                ),
                radius = w * 0.52f,
                center = Offset(w * 0.88f, h * 0.92f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Верхняя строка: бейдж очереди и стек аватарок компании
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        if (isAllBalanced || suggestedMember == null) {
                            Text(
                                text = "ВСЕ В РАСЧЁТЕ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp,
                                color = Color(0xFFFAFAFC),
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                text = "ОЧЕРЕДЬ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp,
                                color = Color(0xFFA1A1AA),
                                maxLines = 1,
                            )
                            Text(
                                text = suggestedMember.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFAFAFC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Стек аватарок компании на карте
                Row(
                    horizontalArrangement = Arrangement.spacedBy((-7).dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    members.take(3).forEach { m ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF141419))
                                .padding(1.5.dp),
                        ) {
                            MemberAvatar(
                                name = m.displayName,
                                colorHex = m.avatarColorHex,
                                size = 24.dp,
                                memberId = m.memberId,
                            )
                        }
                    }
                    if (members.size > 3) {
                        Box(
                            modifier = Modifier
                                .size(27.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(1.5.dp, Color(0xFF141419), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "+${members.size - 3}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFAFAFC),
                            )
                        }
                    }
                }
            }

            // Главная сумма (Rolling Odometer) и сводка
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                RollingMoneyText(
                    minor = if (isAllBalanced) totalSpentMinor else suggestedBalance,
                    withSign = !isAllBalanced && suggestedBalance != 0L,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = cardNumberColor,
                )
                Text(
                    text = if (receiptCount > 0) {
                        "$roomName, всего ${MoneyMath.formatRubles(totalSpentMinor)} за ${formatReceiptsCountRu(receiptCount)}"
                    } else {
                        "$roomName — добавьте первый чек"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFA1A1AA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 2 контрастные пилюли действий прямо на карте
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onOpenSettle,
                    shape = CircleShape,
                    color = Color(0xFFFAFAFC),
                    contentColor = Color(0xFF09090B),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (transferCount > 0) "Закрыть ${formatTransfersCountRu(transferCount)}" else "Взаиморасчёты",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
                Surface(
                    onClick = onOpenSync,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.09f),
                    contentColor = Color(0xFFFAFAFC),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                    modifier = Modifier.height(42.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Пригласить",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Бескарточная типографическая сцена Apple Wallet × Revolut Ultra:
 * гигантская сумма и кто платит прямо на чистом OLED/светлом холсте + ровно 2 чёткие кнопки.
 */
@Composable
private fun EditorialHeroStage(
    suggestedMember: MemberState?,
    suggestedBalance: Long,
    totalSpentMinor: Long,
    receiptCount: Int,
    transferCount: Int,
    onOpenSettle: () -> Unit,
    onOpenSync: () -> Unit,
) {
    val hero = HeroTheme.colors
    val animatedBalance by animateFloatAsState(
        targetValue = suggestedBalance.toFloat(),
        animationSpec = tween(420),
        label = "editorialHeroBalance",
    )
    val isAllBalanced = transferCount == 0 && suggestedBalance == 0L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Компактный трекинговый бейдж статуса очереди
        Surface(
            shape = CircleShape,
            color = hero.content1,
            border = BorderStroke(1.dp, hero.divider),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isAllBalanced || suggestedMember == null) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(hero.success)
                    )
                    Text(
                        text = "ВСЕ В РАСЧЁТЕ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        color = hero.foreground,
                    )
                } else {
                    Text(
                        text = "ОЧЕРЕДЬ ПЛАТИТЬ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        color = hero.foregroundMuted,
                    )
                    Text(
                        text = suggestedMember.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = hero.foreground,
                    )
                }
            }
        }

        // Гигантская табличная сумма прямо на холсте с эффектом Rolling Odometer
        val heroNumberColor = when {
            isAllBalanced -> hero.foreground
            suggestedBalance < 0L -> hero.danger
            suggestedBalance > 0L -> hero.success
            else -> hero.foreground
        }
        RollingMoneyText(
            minor = if (isAllBalanced) totalSpentMinor else suggestedBalance,
            withSign = !isAllBalanced && suggestedBalance != 0L,
            fontSize = 42.sp,
            fontWeight = FontWeight.ExtraBold,
            color = heroNumberColor,
        )

        // Тихая подпись сводки
        Text(
            text = if (receiptCount > 0) {
                "Всего ${MoneyMath.formatRubles(totalSpentMinor)} за ${formatReceiptsCountRu(receiptCount)}"
            } else {
                "Комната готова — добавьте первый чек"
            },
            style = MaterialTheme.typography.bodySmall,
            color = hero.foregroundMuted,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Ровно 2 чистые пилюли действий (без дублирования)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeroButton(
                onClick = onOpenSettle,
                color = HeroColor.PRIMARY,
                variant = HeroButtonVariant.SOLID,
                shape = CircleShape,
                height = 42.dp,
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                Text(
                    text = if (transferCount > 0) "Закрыть ${formatTransfersCountRu(transferCount)}" else "Взаиморасчёты",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            HeroButton(
                onClick = onOpenSync,
                color = HeroColor.DEFAULT,
                variant = HeroButtonVariant.BORDERED,
                shape = CircleShape,
                height = 42.dp,
                contentPadding = PaddingValues(horizontal = 18.dp),
            ) {
                Text(
                    text = "Пригласить",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Единая интерактивная лента участников:
 * аватар + имя + живой баланс прямо под ним.
 * Тап — за столом / не за столом, удержание — редактирование профиля.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UnifiedTableParticipantsStrip(
    members: List<MemberState>,
    balances: Map<String, Long>,
    presentMemberIds: Set<String>,
    presentCount: Int,
    suggestedPayerId: String?,
    myMemberId: String?,
    onTogglePresence: (String) -> Unit,
    onEditMember: (MemberState) -> Unit,
    onOpenRoulette: () -> Unit = {},
    onAddMemberClick: () -> Unit,
) {
    val hero = HeroTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "За столом ($presentCount из ${members.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = hero.foregroundMuted,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (members.size >= 2) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(hero.content1)
                            .border(1.dp, hero.divider, CircleShape)
                            .clickable(onClick = onOpenRoulette)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Casino,
                            contentDescription = "Рулетка кто платит",
                            tint = hero.foreground,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Рулетка",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = hero.foreground,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onAddMemberClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PersonAdd,
                        contentDescription = "Добавить друга",
                        tint = hero.foreground,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Друг",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = hero.foreground,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            members.forEach { member ->
                val isPresent = member.memberId in presentMemberIds
                val bal = balances[member.memberId] ?: 0L
                val isSuggested = member.memberId == suggestedPayerId && bal < 0L
                val isMe = member.memberId == myMemberId
                val tileAlpha by animateFloatAsState(
                    targetValue = if (isPresent) 1f else 0.42f,
                    animationSpec = tween(200),
                    label = "memberTileAlpha",
                )
                val balColor = when {
                    bal > 0L -> hero.success
                    bal < 0L -> hero.danger
                    else -> hero.foregroundMuted
                }

                val shape = RoundedCornerShape(20.dp)
                val borderColor = when {
                    !isPresent -> Color.Transparent
                    isSuggested -> hero.danger.copy(alpha = 0.55f)
                    else -> hero.divider
                }

                Column(
                    modifier = Modifier
                        .width(86.dp)
                        .graphicsLayer { alpha = tileAlpha }
                        .clip(shape)
                        .background(if (isPresent) hero.content1 else Color.Transparent)
                        .border(1.dp, borderColor, shape)
                        .combinedClickable(
                            onClick = { onTogglePresence(member.memberId) },
                            onLongClick = { onEditMember(member) },
                        )
                        .padding(horizontal = 6.dp, vertical = 11.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    MemberAvatar(
                        name = member.displayName,
                        colorHex = member.avatarColorHex,
                        size = 42.dp,
                        memberId = member.memberId,
                        bordered = isSuggested || isMe,
                        ringColor = if (isSuggested) hero.danger else hero.primary,
                        ringGapColor = hero.content1,
                        previewOnClick = true,
                        onPreviewEditClick = { onEditMember(member) },
                        onLongClick = { onEditMember(member) },
                    )
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = hero.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatCompactRubles(bal),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = balColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Карточка чека v2.0:
 * иконка авто-категории, чёткая сумма и «твоя доля», перекрывающийся стек аватарок,
 * плавный прогресс-бар разметки и Shared-Element переход в экран чека.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun EditorialReceiptCard(
    receipt: ReceiptState,
    members: Map<String, MemberState>,
    summary: BalanceSummary,
    myMemberId: String?,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit,
) {
    val hero = HeroTheme.colors
    val bd = summary.receiptBreakdowns[receipt.receiptId]
    val payerName = members[receipt.paidByMemberId]?.displayName ?: "Участник"
    val totalItems = receipt.items.size
    val unassigned = bd?.unassignedItemIds?.size ?: 0
    val doneCount = (totalItems - unassigned).coerceAtLeast(0)
    val progress = if (totalItems > 0) doneCount.toFloat() / totalItems.toFloat() else 1f
    val isComplete = unassigned == 0 && totalItems > 0
    val myShare = myMemberId?.let { bd?.memberConsumedMinor?.get(it) ?: 0L } ?: 0L
    val dateText = remember(receipt.purchasedAtMs) { formatReceiptDateFast(receipt.purchasedAtMs) }
    val category = remember(receipt.receiptId, receipt.merchantName, receipt.items) {
        ReceiptCategorizer.categorize(receipt)
    }

    // Участники, которые уже отметились в этом чеке (или плательщик, если пока пусто)
    val participantMembers = remember(bd, members, receipt.paidByMemberId) {
        val ids = bd?.memberConsumedMinor
            ?.filterValues { it > 0L }
            ?.keys
            ?.toList()
            .orEmpty()
        val resolved = ids.mapNotNull { members[it] }
        if (resolved.isNotEmpty()) resolved else listOfNotNull(members[receipt.paidByMemberId])
    }

    val sharedMod = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = "receipt_card_${receipt.receiptId}"),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = { _, _ -> spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow) },
            )
        }
    } else {
        Modifier
    }

    HeroCard(
        modifier = sharedMod,
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(15.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(hero.content2)
                            .border(1.dp, hero.divider, RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = category.emoji,
                            fontSize = 18.sp,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = receipt.merchantName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = hero.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Платил $payerName, $dateText",
                            style = MaterialTheme.typography.bodySmall,
                            color = hero.foregroundMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    FormattedMoneyText(
                        minor = receipt.totalMinor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = hero.foreground,
                    )
                    val statusText = when {
                        unassigned > 0 -> "Осталось $unassigned"
                        myShare > 0L -> "твоя доля ${MoneyMath.formatRubles(myShare)}"
                        else -> "Разобран"
                    }
                    val statusColor = if (unassigned > 0) hero.warning else hero.success
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Перекрывающийся стек аватарок участников чека
                Row(
                    horizontalArrangement = Arrangement.spacedBy((-6).dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    participantMembers.take(4).forEach { m ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(hero.content1)
                                .padding(1.5.dp),
                        ) {
                            MemberAvatar(
                                name = m.displayName,
                                colorHex = m.avatarColorHex,
                                size = 24.dp,
                                memberId = m.memberId,
                            )
                        }
                    }
                    if (participantMembers.size > 4) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(hero.content2)
                                .border(1.5.dp, hero.content1, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "+${participantMembers.size - 4}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = hero.foregroundMuted,
                            )
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    color = if (isComplete) hero.success else hero.primary,
                    trackColor = hero.content2,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(CircleShape),
                )

                Text(
                    text = "$doneCount/$totalItems",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = hero.foregroundMuted,
                )
            }
        }
    }
}

@Composable
private fun PulsingStatusDot(color: Color) {
    val transition = rememberInfiniteTransition(label = "statusDotPulse")
    val dotAlpha = transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "statusDotAlpha",
    )
    Box(
        modifier = Modifier
            .size(7.dp)
            .graphicsLayer { alpha = dotAlpha.value }
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
private fun DockPillTab(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hero = HeroTheme.colors
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(if (active) hero.content2 else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) hero.foreground else hero.foregroundMuted,
            maxLines = 1,
        )
    }
}

private fun formatCompactRubles(minor: Long): String {
    if (minor == 0L) return "0 ₽"
    val sign = if (minor < 0L) "−" else "+"
    val roundedRub = ((abs(minor) + 50L) / 100L)
    val grouped = roundedRub.toString().reversed().chunked(3).joinToString("\u00A0").reversed()
    return "$sign$grouped\u00A0₽"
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
