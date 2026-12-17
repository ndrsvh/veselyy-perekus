package com.razdeli.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.components.CelebrationPulseOverlay
import com.razdeli.app.ui.components.DigitalReceiptPerforation
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.ReceiptPhotoViewerDialog
import com.razdeli.app.ui.components.RollingMoneyText
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroChip
import com.razdeli.app.ui.heroui.HeroChipVariant
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroInput
import com.razdeli.app.ui.heroui.HeroRadius
import com.razdeli.app.ui.heroui.HeroTabs
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.balance.HabitPredictor
import com.razdeli.domain.crdt.AdjustmentKind
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.MemberState
import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.SplitMode
import com.razdeli.domain.money.MoneyMath
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalSharedTransitionApi::class,
)
@Composable
fun ReceiptDetailScreen(
    receiptId: String,
    myMemberId: String?,
    myDisplayName: String,
    groupState: GroupState?,
    balanceSummary: BalanceSummary?,
    presentMemberIds: Set<String> = emptySet(),
    smartHabitsEnabled: Boolean = true,
    hasSavedPhoto: Boolean = false,
    onLoadPhoto: () -> Bitmap? = { null },
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onBack: () -> Unit,
    onEditReceipt: () -> Unit = {},
    onDeleteReceipt: () -> Unit = {},
    onApplySmartHabits: () -> Unit = {},
    onToggleShareForMember: (itemId: String, memberId: String) -> Unit,
    onSplitSingleItemEvenly: (itemId: String) -> Unit,
    onClearItemShares: (itemId: String) -> Unit = {},
    onAdjustShare: (itemId: String, memberId: String, delta: Int) -> Unit,
    onSplitUnassigned: () -> Unit,
    onUpdateReceiptMeta: (merchantName: String, paidByMemberId: String) -> Unit = { _, _ -> },
    onUpsertItem: (itemId: String?, name: String, quantityMillis: Int, totalMinor: Long) -> Unit = { _, _, _, _ -> },
    onDeleteItem: (itemId: String) -> Unit = {},
    onExplodeItem: (itemId: String) -> Unit = {},
    onUpsertAdjustment: (adjustmentId: String?, title: String, kind: AdjustmentKind, amountMinor: Long) -> Unit = { _, _, _, _ -> },
    onDeleteAdjustment: (adjustmentId: String) -> Unit = {},
    onToggleAdjustmentMode: (adjustmentId: String) -> Unit,
    onOpenSyncHost: () -> Unit,
    onOpenSyncGuest: () -> Unit,
    onOpenSettle: () -> Unit = {},
) {
    val hero = HeroTheme.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = LocalHapticFeedback.current
    val state = groupState ?: return
    val receipt = state.receipts[receiptId] ?: return
    val bd = balanceSummary?.receiptBreakdowns?.get(receiptId)
    val payerName = state.members[receipt.paidByMemberId]?.displayName ?: "Участник"
    val itemsSubtotalMinor = remember(receipt.items) { receipt.items.sumOf { it.totalMinor } }

    val membersList = remember(state.members, myMemberId) {
        state.members.values.sortedWith(
            compareByDescending<MemberState> { it.memberId == myMemberId }.thenBy { it.displayName }
        )
    }

    var activeMarkerId by remember(receiptId, myMemberId, membersList) {
        mutableStateOf(
            if (myMemberId != null && state.members.containsKey(myMemberId)) myMemberId
            else membersList.firstOrNull()?.memberId.orEmpty()
        )
    }
    val activeMarker = state.members[activeMarkerId]

    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showReceiptMetaSheet by remember { mutableStateOf(false) }
    var showAddItemSheet by remember { mutableStateOf(false) }
    var editingAdjustment by remember { mutableStateOf<ReceiptAdjustmentData?>(null) }
    var showAddAdjustmentSheet by remember { mutableStateOf(false) }
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Универсальная шторка позиции: (itemId, начальная вкладка: 0 = Кто ел, 1 = Позиция)
    var manageItemId by remember { mutableStateOf<String?>(null) }
    var manageItemInitialTab by remember { mutableIntStateOf(0) }
    var onlyUnassignedFilter by remember(receiptId) { mutableStateOf(false) }

    val activeTotalMinor = bd?.memberConsumedMinor?.get(activeMarkerId) ?: 0L
    val unassignedCount = bd?.unassignedItemIds?.size ?: 0
    val unassignedSet = remember(bd?.unassignedItemIds) { bd?.unassignedItemIds.orEmpty().toSet() }
    val doneCount = (receipt.items.size - unassignedCount).coerceAtLeast(0)
    val targetProgress = if (receipt.items.isNotEmpty()) doneCount.toFloat() / receipt.items.size else 1f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "receiptProgress",
    )

    // Микро-празднование в момент, когда чек дошёл до 100% разбора
    var prevUnassigned by remember(receiptId) { mutableIntStateOf(unassignedCount) }
    var celebrationCounter by remember(receiptId) { mutableIntStateOf(0) }
    LaunchedEffect(unassignedCount) {
        if (prevUnassigned > 0 && unassignedCount == 0 && receipt.items.isNotEmpty()) {
            celebrationCounter++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onlyUnassignedFilter = false
        }
        prevUnassigned = unassignedCount
    }

    val displayedItems = remember(receipt.items, onlyUnassignedFilter, unassignedSet) {
        if (onlyUnassignedFilter && unassignedSet.isNotEmpty()) {
            receipt.items.filter { it.itemId in unassignedSet }
        } else {
            receipt.items
        }
    }

    val habitPredictions = remember(state, receipt, presentMemberIds, smartHabitsEnabled) {
        if (smartHabitsEnabled) {
            HabitPredictor.predictForReceipt(state, receipt, presentMemberIds)
        } else {
            emptyList()
        }
    }

    val sharedMod = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = "receipt_card_$receiptId"),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = { _, _ -> spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow) },
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = sharedMod
            .fillMaxSize()
            .background(hero.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showReceiptMetaSheet = true }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = receipt.merchantName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = hero.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = "Настройки чека",
                                    tint = hero.foregroundMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = "${MoneyMath.formatRubles(receipt.totalMinor)}, платил $payerName",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = hero.foregroundMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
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
                actions = {
                    Surface(
                        shape = CircleShape,
                        color = if (unassignedCount == 0 && receipt.items.isNotEmpty()) hero.successFlat else hero.content1,
                        border = BorderStroke(
                            1.dp,
                            if (unassignedCount == 0 && receipt.items.isNotEmpty()) hero.success.copy(alpha = 0.35f) else hero.divider,
                        ),
                    ) {
                        Text(
                            text = if (unassignedCount == 0 && receipt.items.isNotEmpty()) "Готово" else "$doneCount/${receipt.items.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = if (unassignedCount == 0 && receipt.items.isNotEmpty()) hero.success else hero.foreground,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    if (hasSavedPhoto) {
                        Spacer(modifier = Modifier.width(6.dp))
                        HeroIconButton(
                            icon = Icons.Rounded.Image,
                            contentDescription = "Фото чека",
                            onClick = { photoBitmap = onLoadPhoto() },
                            size = 36.dp,
                            iconSize = 18.dp,
                            shape = CircleShape,
                        )
                    }
                    Box(modifier = Modifier.padding(end = 6.dp)) {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё", tint = hero.foreground)
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = hero.content1,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Название и кто платил", color = hero.foreground) },
                                leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null, tint = hero.foreground) },
                                onClick = {
                                    showMoreMenu = false
                                    showReceiptMetaSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Редактировать списком", color = hero.foreground) },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = hero.foreground) },
                                onClick = {
                                    showMoreMenu = false
                                    onEditReceipt()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Синхронизация и приглашение", color = hero.foreground) },
                                leadingIcon = { Icon(Icons.Rounded.WifiTethering, contentDescription = null, tint = hero.foreground) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenSyncHost()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Удалить чек", color = hero.danger) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = hero.danger)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showDeleteConfirm = true
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = hero.background,
                ),
            )

            val perPerson = bd?.memberConsumedMinor.orEmpty()
            val claimedCount = membersList.count { (perPerson[it.memberId] ?: 0L) > 0L }
            val waitingNames = membersList.filter { (perPerson[it.memberId] ?: 0L) <= 0L }.map { it.displayName }

            // Липкая полоса прогресса и мгновенного переключения участника
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(hero.background)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = if (unassignedCount == 0 && receipt.items.isNotEmpty()) hero.success else hero.primary,
                    trackColor = hero.content2,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    membersList.forEach { member ->
                        val selected = member.memberId == activeMarkerId
                        val personMinor = perPerson[member.memberId] ?: 0L
                        val pillBg by animateColorAsState(
                            targetValue = if (selected) hero.primary else hero.content1,
                            animationSpec = tween(160),
                            label = "markerPillBg",
                        )
                        val pillFg by animateColorAsState(
                            targetValue = if (selected) hero.primaryForeground else hero.foreground,
                            animationSpec = tween(160),
                            label = "markerPillFg",
                        )
                        Surface(
                            shape = CircleShape,
                            color = pillBg,
                            border = if (selected) null else BorderStroke(1.dp, hero.divider),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeMarkerId = member.memberId
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Box {
                                    MemberAvatar(
                                        name = member.displayName,
                                        colorHex = member.avatarColorHex,
                                        size = 24.dp,
                                        memberId = member.memberId,
                                    )
                                    if (personMinor > 0L) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(hero.success)
                                                .border(1.dp, pillBg, CircleShape),
                                        )
                                    }
                                }
                                Text(
                                    text = if (member.memberId == myMemberId) "${member.displayName} (я)" else member.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = pillFg,
                                    maxLines = 1,
                                )
                                if (personMinor > 0L) {
                                    Text(
                                        text = MoneyMath.formatRubles(personMinor),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Medium,
                                        color = pillFg.copy(alpha = 0.72f),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Подсказка, если отмечаем за друга (чтобы случайно не забыть вернуться к себе)
                if (myMemberId != null && activeMarkerId != myMemberId && activeMarker != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Отмечаете блюда за ${activeMarker.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = hero.warning,
                        )
                        Surface(
                            shape = CircleShape,
                            color = hero.content2,
                            onClick = { activeMarkerId = myMemberId },
                        ) {
                            Text(
                                text = "Вернуться к себе",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                } else if (membersList.size > 1) {
                    Text(
                        text = if (waitingNames.isEmpty()) {
                            "Все участники ($claimedCount из ${membersList.size}) уже отметились"
                        } else {
                            "Отметились $claimedCount из ${membersList.size}, ждём: ${waitingNames.joinToString(", ")}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = hero.foregroundMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            fun shareReminderToChat() {
                val waitingLine = if (waitingNames.isNotEmpty()) {
                    "\nЖдём: ${waitingNames.joinToString(", ")}"
                } else ""
                val leftLine = if (unassignedCount > 0) {
                    " (осталось разобрать $unassignedCount поз.)"
                } else ""
                val text = "Ребят, отметьтесь в чеке «${receipt.merchantName.ifBlank { "Чек" }}» на ${MoneyMath.formatRubles(receipt.totalMinor)}$leftLine$waitingLine"
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(intent, "Напомнить в чат"))
            }

            LazyColumn(
                contentPadding = PaddingValues(top = 6.dp, bottom = 128.dp, start = 16.dp, end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Компактные умные действия и фильтр «Только остаток»
                if (habitPredictions.isNotEmpty() || unassignedCount > 0) {
                    item(key = "quick_actions") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (unassignedCount in 1 until receipt.items.size) {
                                HeroButton(
                                    onClick = { onlyUnassignedFilter = !onlyUnassignedFilter },
                                    color = if (onlyUnassignedFilter) HeroColor.PRIMARY else HeroColor.DEFAULT,
                                    variant = if (onlyUnassignedFilter) HeroButtonVariant.SOLID else HeroButtonVariant.FLAT,
                                    shape = CircleShape,
                                    height = 36.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                ) {
                                    Text(
                                        text = if (onlyUnassignedFilter) "Показать все (${receipt.items.size})" else "Только остаток ($unassignedCount)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            if (habitPredictions.isNotEmpty()) {
                                HeroButton(
                                    onClick = onApplySmartHabits,
                                    color = HeroColor.PRIMARY,
                                    variant = HeroButtonVariant.FLAT,
                                    shape = CircleShape,
                                    height = 36.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Умно разметить (${habitPredictions.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (unassignedCount > 0) {
                                HeroButton(
                                    onClick = onSplitUnassigned,
                                    color = HeroColor.DEFAULT,
                                    variant = HeroButtonVariant.BORDERED,
                                    shape = CircleShape,
                                    height = 36.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                ) {
                                    Text("Остаток ($unassignedCount) на всех", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                                HeroButton(
                                    onClick = ::shareReminderToChat,
                                    color = HeroColor.DEFAULT,
                                    variant = HeroButtonVariant.FLAT,
                                    shape = CircleShape,
                                    height = 36.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Напомнить в чат", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Позиции чека с учётом количества, свайпами (+1 себе / На всех) и простым управлением
                items(displayedItems, key = { it.itemId }) { item ->
                    val swipeScope = rememberCoroutineScope()
                    val density = LocalDensity.current
                    val swipeThresholdPx = with(density) { 68.dp.toPx() }
                    val maxSwipePx = with(density) { 96.dp.toPx() }
                    val swipeOffset = remember(item.itemId) { Animatable(0f) }

                    val shares = receipt.sharesByItemId[item.itemId].orEmpty().filterValues { it > 0 }
                    val markerWeight = shares[activeMarkerId] ?: 0
                    val isSelected = markerWeight > 0
                    val markerShareMinor = bd?.itemSharesMinor?.get(item.itemId)?.get(activeMarkerId) ?: 0L
                    val remainingUnits = bd?.remainingUnitsByItemId?.get(item.itemId) ?: 0
                    val units = item.discreteUnits
                    val isMulti = item.isMultiUnit
                    val isPartiallyClaimed = isMulti && remainingUnits > 0 && shares.isNotEmpty()

                    val borderColor by animateColorAsState(
                        targetValue = when {
                            isSelected -> hero.primary.copy(alpha = 0.72f)
                            isPartiallyClaimed -> hero.warning.copy(alpha = 0.45f)
                            else -> hero.divider
                        },
                        animationSpec = tween(180),
                        label = "dishBorder",
                    )
                    val cardBg by animateColorAsState(
                        targetValue = if (isSelected) hero.content1 else hero.content1.copy(alpha = if (hero.isDark) 0.76f else 0.94f),
                        animationSpec = tween(180),
                        label = "dishBg",
                    )

                    val cardShape = RoundedCornerShape(HeroRadius.Large)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape),
                    ) {
                        // Задник тактильного свайпа (вправо: +1 себе, влево: На всех)
                        if (swipeOffset.value > 6f) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(hero.successFlat)
                                    .padding(horizontal = 18.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = "+1 шт себе",
                                    color = hero.success,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        } else if (swipeOffset.value < -6f) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(hero.content2)
                                    .padding(horizontal = 18.dp),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Text(
                                    text = if (isPartiallyClaimed) "Остаток на всех" else "На всех",
                                    color = hero.foreground,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset { IntOffset(swipeOffset.value.roundToInt(), 0) }
                                .clip(cardShape)
                                .background(cardBg)
                                .border(1.dp, borderColor, cardShape)
                                .pointerInput(item.itemId, activeMarkerId) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            val cur = swipeOffset.value
                                            swipeScope.launch {
                                                if (cur >= swipeThresholdPx) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onAdjustShare(item.itemId, activeMarkerId, 1)
                                                } else if (cur <= -swipeThresholdPx) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onSplitSingleItemEvenly(item.itemId)
                                                }
                                                swipeOffset.animateTo(0f, spring(0.75f, Spring.StiffnessMedium))
                                            }
                                        },
                                        onDragCancel = {
                                            swipeScope.launch {
                                                swipeOffset.animateTo(0f, spring(0.75f, Spring.StiffnessMedium))
                                            }
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            swipeScope.launch {
                                                val next = (swipeOffset.value + dragAmount * 0.75f).coerceIn(-maxSwipePx, maxSwipePx)
                                                swipeOffset.snapTo(next)
                                            }
                                        },
                                    )
                                }
                                .combinedClickable(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleShareForMember(item.itemId, activeMarkerId)
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        manageItemInitialTab = 1
                                        manageItemId = item.itemId
                                    },
                                )
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                        ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) hero.primary else Color.Transparent)
                                            .border(
                                                1.5.dp,
                                                if (isSelected) hero.primary else hero.dividerStrong,
                                                CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        AnimatedContent(
                                            targetState = isSelected,
                                            transitionSpec = {
                                                (scaleIn(spring(0.6f, Spring.StiffnessMedium)) + fadeIn()) togetherWith
                                                    (scaleOut() + fadeOut())
                                            },
                                            label = "dishCheck",
                                        ) { checked ->
                                            if (checked) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = hero.primaryForeground,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                color = hero.foreground,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (isMulti) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = hero.content2,
                                                    border = BorderStroke(1.dp, hero.divider),
                                                ) {
                                                    Text(
                                                        text = "×$units",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                        fontWeight = FontWeight.Bold,
                                                        color = hero.foreground,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (isMulti) {
                                            Text(
                                                text = "${MoneyMath.formatRubles(item.unitPriceMinor)} за шт.",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = hero.foregroundMuted,
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Column(horizontalAlignment = Alignment.End) {
                                    FormattedMoneyText(
                                        minor = item.totalMinor,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = hero.foreground,
                                    )
                                    if (markerShareMinor > 0L) {
                                        Text(
                                            text = "доля ${MoneyMath.formatRubles(markerShareMinor)}",
                                            color = hero.foregroundMuted,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 34.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FlowRow(
                                    modifier = Modifier
                                        .weight(1f)
                                        .animateContentSize(
                                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
                                        ),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (shares.isEmpty()) {
                                        HeroChip(
                                            text = if (isMulti) "Свободно $units шт" else "Не разобрано",
                                            color = HeroColor.WARNING,
                                            variant = HeroChipVariant.DOT,
                                        )
                                    } else {
                                        // Живые перекрывающиеся аватарки участников с бейджем ×2 при весе > 1
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    manageItemInitialTab = 0
                                                    manageItemId = item.itemId
                                                }
                                                .padding(vertical = 1.dp),
                                            horizontalArrangement = Arrangement.spacedBy((-6).dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            val shareEntries = shares.entries.toList()
                                            shareEntries.take(6).forEach { (uid, w) ->
                                                val member = state.members[uid]
                                                val isActiveMarker = uid == activeMarkerId
                                                Box(
                                                    modifier = Modifier
                                                        .padding(end = if (w > 1) 4.dp else 0.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(cardBg)
                                                            .padding(1.5.dp),
                                                    ) {
                                                        MemberAvatar(
                                                            name = member?.displayName ?: uid.take(4),
                                                            colorHex = member?.avatarColorHex ?: "#52525B",
                                                            size = 26.dp,
                                                            memberId = uid,
                                                            bordered = isActiveMarker,
                                                            ringColor = hero.primary,
                                                            ringGapColor = cardBg,
                                                        )
                                                    }
                                                    if (w > 1) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.BottomEnd)
                                                                .offset(x = 3.dp, y = 2.dp)
                                                                .clip(CircleShape)
                                                                .background(hero.primary)
                                                                .border(1.dp, cardBg, CircleShape)
                                                                .padding(horizontal = 4.dp, vertical = 0.5.dp),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Text(
                                                                text = "×$w",
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = hero.primaryForeground,
                                                                maxLines = 1,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (shareEntries.size > 6) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(hero.content2)
                                                        .border(1.5.dp, cardBg, CircleShape),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = "+${shareEntries.size - 6}",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = hero.foregroundMuted,
                                                    )
                                                }
                                            }
                                        }
                                        if (isPartiallyClaimed) {
                                            HeroChip(
                                                text = "Осталось $remainingUnits из $units",
                                                color = HeroColor.WARNING,
                                                variant = HeroChipVariant.DOT,
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isSelected) {
                                        // Удобный встроенный степпер: для многоштучных явно показывает сколько штук взял
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            HeroMicroStepperButton("−") {
                                                onAdjustShare(item.itemId, activeMarkerId, -1)
                                            }
                                            if (isMulti || markerWeight > 1) {
                                                Text(
                                                    text = "$markerWeight",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold,
                                                    color = hero.foreground,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.width(18.dp),
                                                )
                                            }
                                            HeroMicroStepperButton("+") {
                                                onAdjustShare(item.itemId, activeMarkerId, 1)
                                            }
                                        }
                                    } else if (shares.isEmpty() || isPartiallyClaimed) {
                                        HeroButton(
                                            onClick = { onSplitSingleItemEvenly(item.itemId) },
                                            color = HeroColor.DEFAULT,
                                            variant = HeroButtonVariant.FLAT,
                                            shape = CircleShape,
                                            height = 30.dp,
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                        ) {
                                            Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isPartiallyClaimed) "Остаток" else "На всех",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    HeroIconButton(
                                        icon = Icons.Rounded.Tune,
                                        contentDescription = "Настроить позицию",
                                        onClick = {
                                            manageItemInitialTab = 0
                                            manageItemId = item.itemId
                                        },
                                        size = 30.dp,
                                        iconSize = 15.dp,
                                        shape = CircleShape,
                                    )
                                }
                            }
                        }
                        }
                    }
                }

                // Быстрое инлайн-добавление позиции и доставки/чаевых прямо в чеке
                item(key = "inline_add_actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HeroButton(
                            onClick = { showAddItemSheet = true },
                            color = HeroColor.DEFAULT,
                            variant = HeroButtonVariant.BORDERED,
                            shape = CircleShape,
                            height = 42.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Позиция", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                        HeroButton(
                            onClick = { showAddAdjustmentSheet = true },
                            color = HeroColor.DEFAULT,
                            variant = HeroButtonVariant.FLAT,
                            shape = CircleShape,
                            height = 42.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Сбор или скидка", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Перфорация цифрового чека перед чаевыми и итоговыми сборами
                if (itemsSubtotalMinor > 0L || receipt.adjustments.isNotEmpty()) {
                    item(key = "receipt_perforation_divider") {
                        DigitalReceiptPerforation(label = "ЧАЕВЫЕ И ИТОГ")
                    }
                }

                // Быстрые чаевые 5% / 10% / 15% в одно касание
                if (itemsSubtotalMinor > 0L) {
                    item(key = "quick_tips_row") {
                        val existingTip = receipt.adjustments.firstOrNull { it.kind == AdjustmentKind.TIP }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Чаевые:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foregroundMuted,
                                modifier = Modifier.padding(start = 2.dp),
                            )
                            listOf(5, 10, 15).forEach { pct ->
                                val tipMinor = (itemsSubtotalMinor * pct / 100.0).roundToLong()
                                val isActive = existingTip != null && existingTip.amountMinor == tipMinor
                                Surface(
                                    shape = CircleShape,
                                    color = if (isActive) hero.primary else hero.content1,
                                    border = BorderStroke(1.dp, if (isActive) hero.primary else hero.divider),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (isActive && existingTip != null) {
                                            onDeleteAdjustment(existingTip.adjustmentId)
                                        } else {
                                            onUpsertAdjustment(
                                                existingTip?.adjustmentId,
                                                "Чаевые $pct%",
                                                AdjustmentKind.TIP,
                                                tipMinor,
                                            )
                                        }
                                    },
                                ) {
                                    Text(
                                        text = "+$pct% (${MoneyMath.formatRubles(tipMinor)})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isActive) hero.primaryForeground else hero.foreground,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Доставка, чаевые и скидки (тап по строке открывает быстрое редактирование)
                if (receipt.adjustments.isNotEmpty()) {
                    item(key = "adjustments") {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Сборы, чаевые и скидки",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foregroundMuted,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            HeroCard(contentPadding = PaddingValues(0.dp)) {
                                receipt.adjustments.forEachIndexed { idx, adj ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { editingAdjustment = adj }
                                            .padding(horizontal = 14.dp, vertical = 13.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(adj.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
                                            Text(
                                                text = if (adj.splitMode == SplitMode.PROPORTIONAL) {
                                                    "Пропорционально долям"
                                                } else {
                                                    "Поровну между участниками"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = hero.foregroundMuted,
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            FormattedMoneyText(
                                                minor = adj.amountMinor,
                                                withSign = adj.amountMinor < 0L,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (adj.amountMinor < 0L) hero.success else hero.foreground,
                                            )
                                            HeroButton(
                                                onClick = { onToggleAdjustmentMode(adj.adjustmentId) },
                                                color = HeroColor.DEFAULT,
                                                variant = HeroButtonVariant.BORDERED,
                                                shape = CircleShape,
                                                height = 30.dp,
                                                contentPadding = PaddingValues(horizontal = 10.dp),
                                            ) {
                                                Text(
                                                    text = if (adj.splitMode == SplitMode.PROPORTIONAL) "Проп." else "Поровну",
                                                    style = MaterialTheme.typography.labelSmall,
                                                )
                                            }
                                        }
                                    }
                                    if (idx < receipt.adjustments.lastIndex) {
                                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Мягкий градиент снизу под плавающей капсулой
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(104.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, hero.background.copy(alpha = 0.92f), hero.background)
                    )
                )
        )

        // Нижняя стеклянная пилюля доли (Liquid Glass) + кнопка «Готово»
        val dockBorder = if (hero.isDark) {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f)))
        } else {
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.09f), Color.Black.copy(alpha = 0.04f)))
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = if (hero.isDark) 22.dp else 16.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (hero.isDark) 0.65f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (hero.isDark) 0.75f else 0.16f),
                )
                .clip(CircleShape)
                .background(hero.dockBackground)
                .border(1.dp, dockBorder, CircleShape)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Доля (${activeMarker?.displayName ?: myDisplayName})",
                        style = MaterialTheme.typography.labelSmall,
                        color = hero.foregroundMuted,
                    )
                    RollingMoneyText(
                        minor = activeTotalMinor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = hero.foreground,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeroIconButton(
                        icon = Icons.Rounded.WifiTethering,
                        contentDescription = "Синхронизация",
                        onClick = onOpenSyncGuest,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                        size = 44.dp,
                        iconSize = 19.dp,
                    )
                    val isCompleteReceipt = unassignedCount == 0 && receipt.items.isNotEmpty()
                    if (isCompleteReceipt) {
                        HeroButton(
                            onClick = onOpenSettle,
                            color = HeroColor.SUCCESS,
                            variant = HeroButtonVariant.SOLID,
                            shape = CircleShape,
                            height = 44.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                        ) {
                            Text("К расчёту", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                    } else {
                        HeroButton(
                            onClick = onBack,
                            color = HeroColor.PRIMARY,
                            variant = HeroButtonVariant.SOLID,
                            shape = CircleShape,
                            height = 44.dp,
                            contentPadding = PaddingValues(horizontal = 20.dp),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Готово", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        CelebrationPulseOverlay(triggerKey = celebrationCounter)
    }

    // 1. УНИВЕРСАЛЬНАЯ ШТОРКА ПОЗИЦИИ («Кто ел» + «Позиция»)
    val managedItem = manageItemId?.let { id -> receipt.items.firstOrNull { it.itemId == id } }
    if (managedItem != null) {
        ItemManagementSheet(
            item = managedItem,
            initialTab = manageItemInitialTab,
            members = membersList,
            shares = receipt.sharesByItemId[managedItem.itemId].orEmpty().filterValues { it > 0 },
            memberSharesMinor = bd?.itemSharesMinor?.get(managedItem.itemId).orEmpty(),
            remainingUnits = bd?.remainingUnitsByItemId?.get(managedItem.itemId) ?: 0,
            onDismiss = { manageItemId = null },
            onAdjustShare = { memberId, delta -> onAdjustShare(managedItem.itemId, memberId, delta) },
            onSplitEvenly = { onSplitSingleItemEvenly(managedItem.itemId) },
            onClearShares = { onClearItemShares(managedItem.itemId) },
            onSaveItem = { name, qtyMillis, totalMinor ->
                onUpsertItem(managedItem.itemId, name, qtyMillis, totalMinor)
                manageItemId = null
            },
            onExplodeItem = {
                onExplodeItem(managedItem.itemId)
                manageItemId = null
            },
            onDeleteItem = {
                onDeleteItem(managedItem.itemId)
                manageItemId = null
            },
        )
    }

    // 2. ШТОРКА ДОБАВЛЕНИЯ НОВОЙ ПОЗИЦИИ ПРЯМО В ЧЕКЕ
    if (showAddItemSheet) {
        AddItemQuickSheet(
            onDismiss = { showAddItemSheet = false },
            onAdd = { name, qtyMillis, totalMinor ->
                onUpsertItem(null, name, qtyMillis, totalMinor)
                showAddItemSheet = false
            },
        )
    }

    // 3. ШТОРКА НАСТРОЕК ЧЕКА (название, кто платил, фото, списком, удалить)
    if (showReceiptMetaSheet) {
        ReceiptMetaSheet(
            initialMerchant = receipt.merchantName,
            initialPaidBy = receipt.paidByMemberId,
            members = membersList,
            hasPhoto = hasSavedPhoto,
            onDismiss = { showReceiptMetaSheet = false },
            onSaveMeta = { newMerchant, newPaidBy ->
                onUpdateReceiptMeta(newMerchant, newPaidBy)
                showReceiptMetaSheet = false
            },
            onOpenPhoto = {
                showReceiptMetaSheet = false
                photoBitmap = onLoadPhoto()
            },
            onOpenFullEditor = {
                showReceiptMetaSheet = false
                onEditReceipt()
            },
            onRequestDelete = {
                showReceiptMetaSheet = false
                showDeleteConfirm = true
            },
        )
    }

    // 4. ШТОРКА ДОБАВЛЕНИЯ / РЕДАКТИРОВАНИЯ ДОСТАВКИ, ЧАЕВЫХ ИЛИ СКИДКИ
    if (showAddAdjustmentSheet || editingAdjustment != null) {
        AdjustmentQuickSheet(
            existing = editingAdjustment,
            onDismiss = {
                showAddAdjustmentSheet = false
                editingAdjustment = null
            },
            onSave = { id, title, kind, amountMinor ->
                onUpsertAdjustment(id, title, kind, amountMinor)
                showAddAdjustmentSheet = false
                editingAdjustment = null
            },
            onDelete = { id ->
                onDeleteAdjustment(id)
                showAddAdjustmentSheet = false
                editingAdjustment = null
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = hero.content1,
            title = { Text("Удалить чек?", color = hero.foreground) },
            text = {
                Text(
                    "Чек «${receipt.merchantName}» исчезнет у всех участников после синхронизации, а балансы пересчитаются.",
                    color = hero.foregroundMuted,
                )
            },
            confirmButton = {
                HeroButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteReceipt()
                    },
                    color = HeroColor.DANGER,
                    variant = HeroButtonVariant.FLAT,
                    shape = CircleShape,
                    height = 38.dp,
                ) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Отмена") }
            },
        )
    }

    val bmp = photoBitmap
    if (bmp != null) {
        ReceiptPhotoViewerDialog(
            bitmap = bmp,
            title = receipt.merchantName,
            onDismiss = { photoBitmap = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemManagementSheet(
    item: ReceiptItemData,
    initialTab: Int,
    members: List<MemberState>,
    shares: Map<String, Int>,
    memberSharesMinor: Map<String, Long>,
    remainingUnits: Int,
    onDismiss: () -> Unit,
    onAdjustShare: (memberId: String, delta: Int) -> Unit,
    onSplitEvenly: () -> Unit,
    onClearShares: () -> Unit,
    onSaveItem: (name: String, quantityMillis: Int, totalMinor: Long) -> Unit,
    onExplodeItem: () -> Unit,
    onDeleteItem: () -> Unit,
) {
    val hero = HeroTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(item.itemId, initialTab) { mutableIntStateOf(initialTab) }

    var editName by remember(item.itemId) { mutableStateOf(item.name) }
    var editQty by remember(item.itemId) { mutableIntStateOf(item.discreteUnits) }
    var editPriceText by remember(item.itemId) { mutableStateOf(minorToRublesInput(item.totalMinor)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = hero.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = hero.foreground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = if (item.isMultiUnit) {
                        "${MoneyMath.formatRubles(item.totalMinor)} (${item.discreteUnits} шт по ${MoneyMath.formatRubles(item.unitPriceMinor)})"
                    } else {
                        MoneyMath.formatRubles(item.totalMinor)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = hero.foregroundMuted,
                    )
                }
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                    shape = CircleShape,
                )
            }

            HeroTabs(
                tabs = listOf("Кто ел", "Позиция"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
            )

            if (selectedTab == 0) {
                // Статус по штукам (если позиция многоштучная)
                if (item.isMultiUnit) {
                    val claimed = shares.values.sum()
                    val statusText = when {
                        remainingUnits > 0 -> "Выбрано $claimed из ${item.discreteUnits} шт., свободно $remainingUnits"
                        claimed == item.discreteUnits -> "Все ${item.discreteUnits} шт. распределены"
                        else -> "Делят между собой (${shares.size} чел.)"
                    }
                    HeroChip(
                        text = statusText,
                        color = if (remainingUnits > 0) HeroColor.WARNING else HeroColor.SUCCESS,
                        variant = HeroChipVariant.DOT,
                    )
                }

                // Быстрые кнопки «На всех» и «Сбросить»
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HeroButton(
                        onClick = onSplitEvenly,
                        color = HeroColor.DEFAULT,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                        height = 38.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (remainingUnits > 0 && shares.isNotEmpty()) "Остаток на всех" else "На всех",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (shares.isNotEmpty()) {
                        HeroButton(
                            onClick = onClearShares,
                            color = HeroColor.DEFAULT,
                            variant = HeroButtonVariant.BORDERED,
                            shape = CircleShape,
                            height = 38.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                        ) {
                            Text("Сбросить", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                HeroCard(contentPadding = PaddingValues(0.dp)) {
                    members.forEachIndexed { idx, member ->
                        val w = shares[member.memberId] ?: 0
                        val minor = memberSharesMinor[member.memberId] ?: 0L
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                MemberAvatar(
                                    name = member.displayName,
                                    colorHex = member.avatarColorHex,
                                    size = 36.dp,
                                    memberId = member.memberId,
                                    bordered = w > 0,
                                    ringColor = hero.primary,
                                    ringGapColor = hero.content1,
                                    previewOnClick = true,
                                )
                                Column {
                                    Text(
                                        text = member.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = hero.foreground,
                                    )
                                    if (minor > 0L) {
                                        Text(
                                            text = MoneyMath.formatRubles(minor),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = hero.foregroundMuted,
                                        )
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HeroMicroStepperButton("−") { onAdjustShare(member.memberId, -1) }
                                Text(
                                    text = "$w",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = hero.foreground,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(24.dp),
                                )
                                HeroMicroStepperButton("+") { onAdjustShare(member.memberId, 1) }
                            }
                        }
                        if (idx < members.lastIndex) {
                            HorizontalDivider(color = hero.divider, modifier = Modifier.padding(start = 60.dp, end = 14.dp))
                        }
                    }
                }

                HeroButton(
                    onClick = onDismiss,
                    color = HeroColor.PRIMARY,
                    variant = HeroButtonVariant.SOLID,
                    shape = CircleShape,
                    height = 48.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Готово", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            } else {
                // Вкладка «Позиция»: простое редактирование, разбиение на отдельные строки и удаление
                val parsedMinor = parseRublesInputToMinor(editPriceText)
                HeroCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HeroInput(
                            value = editName,
                            onValueChange = { editName = it },
                            label = "Название",
                            placeholder = "Блюдо или товар",
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Количество",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = hero.foregroundMuted,
                                )
                                if (editQty > 1 && parsedMinor > 0L) {
                                    Text(
                                        text = "${MoneyMath.formatRubles((parsedMinor + editQty / 2L) / editQty)} за шт.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = hero.foregroundSubtle,
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                HeroMicroStepperButton("−") { editQty = (editQty - 1).coerceAtLeast(1) }
                                Text(
                                    text = "$editQty шт",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = hero.foreground,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(52.dp),
                                )
                                HeroMicroStepperButton("+") { editQty = (editQty + 1).coerceAtMost(50) }
                            }
                        }

                        HeroInput(
                            value = editPriceText,
                            onValueChange = { editPriceText = it },
                            label = "Общая сумма строки (₽)",
                            placeholder = "0",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }

                if (item.discreteUnits in 2..12) {
                    HeroButton(
                        onClick = onExplodeItem,
                        color = HeroColor.DEFAULT,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                        height = 44.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Разбить на ${item.discreteUnits} отдельные строки",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HeroButton(
                        onClick = onDeleteItem,
                        color = HeroColor.DANGER,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                        height = 48.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить", modifier = Modifier.size(19.dp))
                    }
                    HeroButton(
                        onClick = { onSaveItem(editName, editQty * 1000, parsedMinor) },
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.SOLID,
                        shape = CircleShape,
                        height = 48.dp,
                        enabled = editName.isNotBlank() && parsedMinor > 0L,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Сохранить позицию", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddItemQuickSheet(
    onDismiss: () -> Unit,
    onAdd: (name: String, quantityMillis: Int, totalMinor: Long) -> Unit,
) {
    val hero = HeroTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var qty by remember { mutableIntStateOf(1) }
    var priceText by remember { mutableStateOf("") }
    val minor = parseRublesInputToMinor(priceText)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = hero.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Добавить позицию",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = hero.foreground,
                )
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                    shape = CircleShape,
                )
            }

            HeroCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HeroInput(
                        value = name,
                        onValueChange = { name = it },
                        label = "Название",
                        placeholder = "Например, Лимонад или Соус",
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Количество",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foregroundMuted,
                            )
                            if (qty > 1 && minor > 0L) {
                                Text(
                                    text = "${MoneyMath.formatRubles((minor + qty / 2L) / qty)} за шт.",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = hero.foregroundSubtle,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HeroMicroStepperButton("−") { qty = (qty - 1).coerceAtLeast(1) }
                            Text(
                                text = "$qty шт",
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(52.dp),
                            )
                            HeroMicroStepperButton("+") { qty = (qty + 1).coerceAtMost(50) }
                        }
                    }

                    HeroInput(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = if (qty > 1) "Общая сумма за $qty шт (₽)" else "Цена (₽)",
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            }

            HeroButton(
                onClick = { onAdd(name, qty * 1000, minor) },
                color = HeroColor.PRIMARY,
                variant = HeroButtonVariant.SOLID,
                shape = CircleShape,
                height = 50.dp,
                enabled = name.isNotBlank() && minor > 0L,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Добавить в чек", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReceiptMetaSheet(
    initialMerchant: String,
    initialPaidBy: String,
    members: List<MemberState>,
    hasPhoto: Boolean,
    onDismiss: () -> Unit,
    onSaveMeta: (merchantName: String, paidByMemberId: String) -> Unit,
    onOpenPhoto: () -> Unit,
    onOpenFullEditor: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val hero = HeroTheme.colors
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var merchant by remember(initialMerchant) { mutableStateOf(initialMerchant) }
    var paidBy by remember(initialPaidBy) { mutableStateOf(initialPaidBy) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = hero.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Управление чеком",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = hero.foreground,
                )
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                    shape = CircleShape,
                )
            }

            HeroCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    HeroInput(
                        value = merchant,
                        onValueChange = { merchant = it },
                        label = "Заведение или магазин",
                        placeholder = "Название чека",
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Кто оплатил чек",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = hero.foregroundMuted,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            members.forEach { member ->
                                val selected = member.memberId == paidBy
                                val alpha by animateFloatAsState(
                                    targetValue = if (selected) 1f else 0.5f,
                                    animationSpec = tween(160),
                                    label = "metaPayerAlpha",
                                )
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .graphicsLayer { this.alpha = alpha }
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            paidBy = member.memberId
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                ) {
                                    MemberAvatar(
                                        name = member.displayName,
                                        colorHex = member.avatarColorHex,
                                        size = 42.dp,
                                        memberId = member.memberId,
                                        bordered = selected,
                                        ringColor = hero.primary,
                                        ringGapColor = hero.content1,
                                    )
                                    Text(
                                        text = member.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) hero.foreground else hero.foregroundMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HeroButton(
                onClick = { onSaveMeta(merchant, paidBy) },
                color = HeroColor.PRIMARY,
                variant = HeroButtonVariant.SOLID,
                shape = CircleShape,
                height = 48.dp,
                enabled = merchant.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Сохранить", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hasPhoto) {
                    HeroButton(
                        onClick = onOpenPhoto,
                        color = HeroColor.DEFAULT,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                        height = 42.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Фото", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                HeroButton(
                    onClick = onOpenFullEditor,
                    color = HeroColor.DEFAULT,
                    variant = HeroButtonVariant.FLAT,
                    shape = CircleShape,
                    height = 42.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Весь список", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
                HeroButton(
                    onClick = onRequestDelete,
                    color = HeroColor.DANGER,
                    variant = HeroButtonVariant.FLAT,
                    shape = CircleShape,
                    height = 42.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить чек", modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdjustmentQuickSheet(
    existing: ReceiptAdjustmentData?,
    onDismiss: () -> Unit,
    onSave: (adjustmentId: String?, title: String, kind: AdjustmentKind, amountMinor: Long) -> Unit,
    onDelete: (adjustmentId: String) -> Unit,
) {
    val hero = HeroTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val kinds = listOf(
        AdjustmentKind.DELIVERY to "Доставка",
        AdjustmentKind.TIP to "Чаевые",
        AdjustmentKind.SERVICE_FEE to "Сервис",
        AdjustmentKind.DISCOUNT to "Скидка",
    )
    var selectedKind by remember(existing?.adjustmentId) { mutableStateOf(existing?.kind ?: AdjustmentKind.DELIVERY) }
    var title by remember(existing?.adjustmentId) { mutableStateOf(existing?.title.orEmpty()) }
    var amountText by remember(existing?.adjustmentId) {
        mutableStateOf(existing?.amountMinor?.let { minorToRublesInput(abs(it)) }.orEmpty())
    }
    val minor = parseRublesInputToMinor(amountText)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = hero.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (existing == null) "Сбор, чаевые или скидка" else "Изменить строку",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = hero.foreground,
                )
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                    shape = CircleShape,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                kinds.forEach { (kind, label) ->
                    val sel = selectedKind == kind
                    Surface(
                        shape = CircleShape,
                        color = if (sel) hero.primary else hero.content1,
                        border = if (sel) null else BorderStroke(1.dp, hero.divider),
                        onClick = { selectedKind = kind },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (sel) hero.primaryForeground else hero.foreground,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            HeroCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HeroInput(
                        value = title,
                        onValueChange = { title = it },
                        label = "Подпись (необязательно)",
                        placeholder = kinds.first { it.first == selectedKind }.second,
                    )
                    HeroInput(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = if (selectedKind == AdjustmentKind.DISCOUNT) "Сумма скидки (₽)" else "Сумма (₽)",
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (existing != null) {
                    HeroButton(
                        onClick = { onDelete(existing.adjustmentId) },
                        color = HeroColor.DANGER,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                        height = 48.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить", modifier = Modifier.size(19.dp))
                    }
                }
                HeroButton(
                    onClick = { onSave(existing?.adjustmentId, title, selectedKind, minor) },
                    color = HeroColor.PRIMARY,
                    variant = HeroButtonVariant.SOLID,
                    shape = CircleShape,
                    height = 48.dp,
                    enabled = minor > 0L,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Сохранить", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

private fun parseRublesInputToMinor(text: String): Long {
    val norm = text.trim().replace(',', '.')
    val value = norm.toDoubleOrNull() ?: return 0L
    return (value * 100.0).roundToLong()
}

private fun minorToRublesInput(minor: Long): String {
    val rub = minor / 100L
    val kop = abs(minor % 100L)
    return if (kop == 0L) rub.toString() else "$rub.${kop.toString().padStart(2, '0')}"
}

@Composable
private fun HeroMicroStepperButton(label: String, onClick: () -> Unit) {
    val hero = HeroTheme.colors
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = CircleShape,
        color = hero.content2,
        border = BorderStroke(1.dp, hero.dividerStrong),
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        modifier = Modifier.size(30.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = hero.foreground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
