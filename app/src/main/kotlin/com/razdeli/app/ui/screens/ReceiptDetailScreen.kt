package com.razdeli.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.ReceiptPhotoViewerDialog
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroChip
import com.razdeli.app.ui.heroui.HeroChipVariant
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroRadius
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.balance.HabitPredictor
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.SplitMode
import com.razdeli.domain.money.MoneyMath

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
    onBack: () -> Unit,
    onEditReceipt: () -> Unit = {},
    onDeleteReceipt: () -> Unit = {},
    onApplySmartHabits: () -> Unit = {},
    onToggleShareForMember: (itemId: String, memberId: String) -> Unit,
    onSplitSingleItemEvenly: (itemId: String) -> Unit,
    onAdjustShare: (itemId: String, memberId: String, delta: Int) -> Unit,
    onSplitUnassigned: () -> Unit,
    onToggleAdjustmentMode: (adjustmentId: String) -> Unit,
    onOpenSyncHost: () -> Unit,
    onOpenSyncGuest: () -> Unit,
) {
    val hero = HeroTheme.colors
    val haptic = LocalHapticFeedback.current
    val state = groupState ?: return
    val receipt = state.receipts[receiptId] ?: return
    val bd = balanceSummary?.receiptBreakdowns?.get(receiptId)
    val payerName = state.members[receipt.paidByMemberId]?.displayName ?: "Участник"
    val unassignedCount = bd?.unassignedItemIds?.size ?: 0
    val doneCount = receipt.items.size - unassignedCount
    val progressRatio = if (receipt.items.isNotEmpty()) doneCount.toFloat() / receipt.items.size else 1f
    val animatedProgress by animateFloatAsState(
        targetValue = progressRatio,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "receiptProgress",
    )
    val habitPredictions = remember(state, receipt, presentMemberIds, smartHabitsEnabled) {
        if (smartHabitsEnabled) HabitPredictor.predictForReceipt(state, receipt, presentMemberIds) else emptyList()
    }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val membersList = remember(state.members) { state.members.values.toList() }
    var activeMarkerId by remember(myMemberId, membersList) {
        mutableStateOf(myMemberId ?: membersList.firstOrNull()?.memberId.orEmpty())
    }
    val activeMarker = state.members[activeMarkerId]
    val activeMarkerTotal = bd?.memberConsumedMinor?.get(activeMarkerId) ?: 0L
    val animatedActiveTotal by animateFloatAsState(
        targetValue = activeMarkerTotal.toFloat(),
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
        label = "activeShareRoll",
    )

    var editWhoItemId by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(hero.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = receipt.merchantName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = hero.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${MoneyMath.formatRubles(receipt.totalMinor)}, платил $payerName",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = hero.foregroundMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                        color = if (unassignedCount == 0) hero.successFlat else hero.content1,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (unassignedCount == 0) hero.success.copy(alpha = 0.35f) else hero.divider,
                        ),
                    ) {
                        Text(
                            text = if (unassignedCount == 0) "Готово" else "$doneCount/${receipt.items.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = if (unassignedCount == 0) hero.success else hero.foreground,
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
                                text = { Text("Редактировать чек", color = hero.foreground) },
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

            // Липкая полоса прогресса и мгновенного переключения участника (Вариант A)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(hero.background)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = if (unassignedCount == 0) hero.success else hero.primary,
                    trackColor = hero.content2,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                )

                val perPerson = bd?.memberConsumedMinor.orEmpty()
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
                            border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, hero.divider),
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
                                MemberAvatar(
                                    name = member.displayName,
                                    colorHex = member.avatarColorHex,
                                    size = 24.dp,
                                    memberId = member.memberId,
                                )
                                Text(
                                    text = member.displayName,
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
            }

            LazyColumn(
                contentPadding = PaddingValues(top = 6.dp, bottom = 124.dp, start = 16.dp, end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Компактные умные действия (только когда есть что разметить)
                if (habitPredictions.isNotEmpty() || unassignedCount > 0) {
                    item(key = "quick_actions") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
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
                            }
                        }
                    }
                }

                // Позиции чека в тактильном стиле HeroUI
                items(receipt.items, key = { it.itemId }) { item ->
                    val shares = receipt.sharesByItemId[item.itemId].orEmpty()
                    val markerWeight = shares[activeMarkerId] ?: 0
                    val isSelected = markerWeight > 0
                    val markerShareMinor = bd?.itemSharesMinor?.get(item.itemId)?.get(activeMarkerId) ?: 0L

                    val borderColor by animateColorAsState(
                        targetValue = if (isSelected) hero.primary.copy(alpha = 0.72f) else hero.divider,
                        animationSpec = tween(180),
                        label = "dishBorder",
                    )
                    val cardBg by animateColorAsState(
                        targetValue = if (isSelected) {
                            if (hero.isDark) hero.content2 else hero.content1
                        } else {
                            hero.content1
                        },
                        animationSpec = tween(180),
                        label = "dishBg",
                    )

                    HeroCard(
                        backgroundColor = cardBg,
                        borderColor = borderColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleShareForMember(item.itemId, activeMarkerId)
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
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
                                            .padding(top = 1.dp)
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

                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = hero.foreground,
                                    )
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
                                            style = MaterialTheme.typography.labelSmall,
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
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (shares.isEmpty()) {
                                        HeroChip(
                                            text = "Не разобрано",
                                            color = HeroColor.WARNING,
                                            variant = HeroChipVariant.DOT,
                                        )
                                    } else {
                                        shares.forEach { (uid, w) ->
                                            val member = state.members[uid]
                                            val label = member?.displayName ?: uid.take(6)
                                            Surface(
                                                shape = CircleShape,
                                                color = if (uid == activeMarkerId) hero.content3 else hero.content2,
                                                border = androidx.compose.foundation.BorderStroke(1.dp, hero.divider),
                                            ) {
                                                Text(
                                                    text = if (w > 1) "$label ×$w" else label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = hero.foreground,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (shares.isEmpty()) {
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
                                            Text("На всех", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                        }
                                    } else if (isSelected) {
                                        HeroMicroStepperButton("−") { onAdjustShare(item.itemId, activeMarkerId, -1) }
                                        HeroMicroStepperButton("+") { onAdjustShare(item.itemId, activeMarkerId, 1) }
                                    }
                                    HeroIconButton(
                                        icon = Icons.Rounded.Group,
                                        contentDescription = "Настроить доли",
                                        onClick = { editWhoItemId = item.itemId },
                                        size = 30.dp,
                                        iconSize = 15.dp,
                                        shape = CircleShape,
                                    )
                                }
                            }
                        }
                    }
                }

                // Доставка и чаевые
                if (receipt.adjustments.isNotEmpty()) {
                    item(key = "adjustments") {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Доставка и чаевые",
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
                                            FormattedMoneyText(minor = adj.amountMinor, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = hero.foreground)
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

        // Нижняя стеклянная пилюля доли + кнопка «Готово»
        val dockBorder = if (hero.isDark) {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f)))
        } else {
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.04f)))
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
                .background(if (hero.isDark) Color(0xEC141418) else Color(0xF6FFFFFF))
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
                    FormattedMoneyText(
                        minor = animatedActiveTotal.toLong(),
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

    // Шторка точной настройки долей по блюду (HeroUI)
    val editingItem = editWhoItemId?.let { id -> receipt.items.firstOrNull { it.itemId == id } }
    if (editingItem != null) {
        ModalBottomSheet(
            onDismissRequest = { editWhoItemId = null },
            containerColor = hero.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(editingItem.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = hero.foreground)
                        Text(MoneyMath.formatRubles(editingItem.totalMinor), style = MaterialTheme.typography.bodySmall, color = hero.foregroundMuted)
                    }
                    HeroIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        onClick = { editWhoItemId = null },
                        size = 36.dp,
                        iconSize = 18.dp,
                    )
                }

                HeroCard(contentPadding = PaddingValues(0.dp)) {
                    val shares = receipt.sharesByItemId[editingItem.itemId].orEmpty()
                    membersList.forEachIndexed { idx, member ->
                        val w = shares[member.memberId] ?: 0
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
                            ) {
                                MemberAvatar(
                                    name = member.displayName,
                                    colorHex = member.avatarColorHex,
                                    size = 36.dp,
                                    memberId = member.memberId,
                                    bordered = w > 0,
                                    ringColor = hero.primary,
                                    ringGapColor = hero.content1,
                                )
                                Text(member.displayName, style = MaterialTheme.typography.titleSmall, color = hero.foreground)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HeroMicroStepperButton("−") { onAdjustShare(editingItem.itemId, member.memberId, -1) }
                                Text(
                                    text = "$w",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = hero.foreground,
                                    modifier = Modifier.width(22.dp),
                                )
                                HeroMicroStepperButton("+") { onAdjustShare(editingItem.itemId, member.memberId, 1) }
                            }
                        }
                        if (idx < membersList.lastIndex) {
                            HorizontalDivider(color = hero.divider, modifier = Modifier.padding(start = 60.dp, end = 14.dp))
                        }
                    }
                }

                HeroButton(
                    onClick = { editWhoItemId = null },
                    color = HeroColor.PRIMARY,
                    variant = HeroButtonVariant.SOLID,
                    shape = CircleShape,
                    height = 48.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Готово", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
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

@Composable
private fun HeroMicroStepperButton(label: String, onClick: () -> Unit) {
    val hero = HeroTheme.colors
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = CircleShape,
        color = hero.content2,
        border = androidx.compose.foundation.BorderStroke(1.dp, hero.dividerStrong),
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
