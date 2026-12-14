package com.razdeli.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.components.ExpressiveWavyProgress
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.ReceiptPhotoViewerDialog
import com.razdeli.app.ui.components.appleClickable
import com.razdeli.app.ui.components.glassBorder
import com.razdeli.app.ui.components.parseHexColor
import com.razdeli.app.ui.theme.LocalRazdeliColors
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
    val colors = LocalRazdeliColors.current
    val state = groupState ?: return
    val receipt = state.receipts[receiptId] ?: return
    val bd = balanceSummary?.receiptBreakdowns?.get(receiptId)
    val payerName = state.members[receipt.paidByMemberId]?.displayName ?: "Участник"
    val unassignedCount = bd?.unassignedItemIds?.size ?: 0
    val doneCount = receipt.items.size - unassignedCount
    val progressRatio = if (receipt.items.isNotEmpty()) doneCount.toFloat() / receipt.items.size else 1f
    val habitPredictions = remember(state, receipt, presentMemberIds) {
        HabitPredictor.predictForReceipt(state, receipt, presentMemberIds)
    }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Кого отмечаем одним тапом по блюду: по умолчанию себя, но можно в 1 тап переключиться на любого друга!
    val membersList = remember(state.members) { state.members.values.toList() }
    var activeMarkerId by remember(myMemberId, membersList) {
        mutableStateOf(myMemberId ?: membersList.firstOrNull()?.memberId.orEmpty())
    }
    val activeMarker = state.members[activeMarkerId]
    val activeMarkerColor = remember(activeMarker?.avatarColorHex) {
        activeMarker?.avatarColorHex?.let { parseHexColor(it) } ?: colors.accent
    }
    val activeMarkerTotal = bd?.memberConsumedMinor?.get(activeMarkerId) ?: 0L

    var editWhoItemId by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Нативная шапка Material 3 TopAppBar
            TopAppBar(
                title = {
                    Text(
                        text = receipt.merchantName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Назад",
                        )
                    }
                },
                actions = {
                    if (hasSavedPhoto) {
                        IconButton(onClick = { photoBitmap = onLoadPhoto() }) {
                            Icon(Icons.Rounded.Image, contentDescription = "Фото чека")
                        }
                    }
                    FilledTonalButton(
                        onClick = onOpenSyncHost,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiTethering,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Раздать", style = MaterialTheme.typography.labelMedium)
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Редактировать чек") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onEditReceipt()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Удалить чек", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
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
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )

            LazyColumn(
                contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp, start = 18.dp, end = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Expressive Сводка чека + Wavy Progress + итоги по людям
                item(key = "summary") {
                    val cardShape = RoundedCornerShape(28.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(colors.surface1)
                            .glassBorder(cardShape)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Column {
                                Text("Платил $payerName", color = colors.text2, fontSize = 13.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                FormattedMoneyText(
                                    minor = receipt.totalMinor,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.text,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (unassignedCount == 0) "Готово" else "Разобрано",
                                    color = if (unassignedCount == 0) colors.pos else colors.text2,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "$doneCount из ${receipt.items.size}",
                                    color = colors.text,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                        }

                        ExpressiveWavyProgress(progress = progressRatio)

                        // Кто сколько наел именно в этом чеке
                        val perPerson = bd?.memberConsumedMinor.orEmpty().filterValues { it > 0L }
                        if (perPerson.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                perPerson.forEach { (uid, amt) ->
                                    val m = state.members[uid]
                                    val dotColor = m?.avatarColorHex?.let { parseHexColor(it) } ?: colors.accent
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.surface2)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Text(
                                            text = "${m?.displayName ?: "Уч."} ${MoneyMath.formatRubles(amt)}",
                                            color = colors.text,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        if (habitPredictions.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = onApplySmartHabits,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Умно разметить по истории (${habitPredictions.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }

                        if (unassignedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.surface2)
                                    .glassBorder(RoundedCornerShape(14.dp), width = 0.5.dp)
                                    .appleClickable(haptic = true, onClick = onSplitUnassigned),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Разделить оставшееся ($unassignedCount) на всех",
                                    color = colors.text,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                // Expressive панель «Отмечать за кого» (1 тап переключает активного человека!)
                item(key = "marker_selector") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Отмечать тапом за",
                                color = colors.text2,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = activeMarker?.displayName ?: myDisplayName,
                                color = activeMarkerColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            membersList.forEach { member ->
                                val selected = member.memberId == activeMarkerId
                                val mColor = parseHexColor(member.avatarColorHex)
                                val corner by animateDpAsState(
                                    targetValue = if (selected) 22.dp else 14.dp,
                                    animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                                    label = "markerCorner",
                                )
                                Row(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(corner))
                                        .background(if (selected) mColor.copy(alpha = 0.22f) else colors.surface1)
                                        .border(
                                            width = if (selected) 1.4.dp else 0.5.dp,
                                            color = if (selected) mColor else colors.hairline,
                                            shape = RoundedCornerShape(corner),
                                        )
                                        .appleClickable(pressedScale = 0.94f, haptic = true) {
                                            activeMarkerId = member.memberId
                                        }
                                        .padding(start = 6.dp, end = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MemberAvatar(
                                        name = member.displayName,
                                        colorHex = member.avatarColorHex,
                                        size = 28.dp,
                                    )
                                    Text(
                                        text = if (member.memberId == myMemberId) "${member.displayName} (я)" else member.displayName,
                                        color = if (selected) colors.text else colors.text2,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                items(receipt.items, key = { it.itemId }) { item ->
                    val shares = receipt.sharesByItemId[item.itemId].orEmpty()
                    val markerWeight = shares[activeMarkerId] ?: 0
                    val isSelected = markerWeight > 0
                    val markerShareMinor = bd?.itemSharesMinor?.get(item.itemId)?.get(activeMarkerId) ?: 0L

                    val corner by animateDpAsState(
                        targetValue = if (isSelected) 24.dp else 18.dp,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                        label = "dishCorner",
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (isSelected) activeMarkerColor.copy(alpha = 0.65f) else colors.hairline,
                        label = "dishBorder",
                    )
                    val bgTint by animateColorAsState(
                        targetValue = if (isSelected) activeMarkerColor.copy(alpha = 0.13f) else Color.Transparent,
                        label = "dishBg",
                    )
                    val shape = RoundedCornerShape(corner)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(colors.surface1)
                            .background(bgTint)
                            .border(if (isSelected) 1.2.dp else 0.5.dp, borderColor, shape)
                            .appleClickable(pressedScale = 0.985f, haptic = true) {
                                onToggleShareForMember(item.itemId, activeMarkerId)
                            }
                            .padding(horizontal = 15.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(11.dp),
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) activeMarkerColor else Color.Transparent)
                                        .border(
                                            1.5.dp,
                                            if (isSelected) activeMarkerColor else colors.hairlineStrong,
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }

                                Text(
                                    text = item.name,
                                    color = colors.text,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 20.sp,
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                FormattedMoneyText(minor = item.totalMinor, fontSize = 15.sp, color = colors.text)
                                if (markerShareMinor > 0L) {
                                    Text(
                                        text = MoneyMath.formatRubles(markerShareMinor),
                                        color = activeMarkerColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 33.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FlowRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (shares.isEmpty()) {
                                    Text(
                                        text = "Не разобрано",
                                        color = colors.warn,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                } else {
                                    shares.forEach { (uid, w) ->
                                        val member = state.members[uid]
                                        val label = member?.displayName ?: uid.take(6)
                                        val dotColor = member?.avatarColorHex?.let { parseHexColor(it) } ?: colors.accent
                                        Row(
                                            modifier = Modifier
                                                .height(24.dp)
                                                .clip(CircleShape)
                                                .background(colors.surface2)
                                                .padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Text(
                                                text = if (w > 1) "$label ×$w" else label,
                                                color = colors.text2,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (shares.isEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .height(28.dp)
                                            .clip(CircleShape)
                                            .background(colors.accentSoft)
                                            .border(0.6.dp, colors.accentRing, CircleShape)
                                            .appleClickable(pressedScale = 0.92f, haptic = true) {
                                                onSplitSingleItemEvenly(item.itemId)
                                            }
                                            .padding(horizontal = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Groups,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text("На всех", color = colors.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else if (isSelected) {
                                    MicroPillButton("−") { onAdjustShare(item.itemId, activeMarkerId, -1) }
                                    MicroPillButton("+") { onAdjustShare(item.itemId, activeMarkerId, 1) }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(colors.surface2)
                                        .border(0.5.dp, colors.hairlineStrong, CircleShape)
                                        .appleClickable { editWhoItemId = item.itemId },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Group,
                                        contentDescription = "Друзья",
                                        tint = colors.text,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (receipt.adjustments.isNotEmpty()) {
                    item(key = "adjustments") {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Доставка и чаевые",
                                color = colors.text2,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            val adjShape = RoundedCornerShape(22.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(adjShape)
                                    .background(colors.surface1)
                                    .glassBorder(adjShape),
                            ) {
                                receipt.adjustments.forEachIndexed { idx, adj ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(adj.title, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                            Text(
                                                text = if (adj.splitMode == SplitMode.PROPORTIONAL) {
                                                    "Пропорционально долям"
                                                } else {
                                                    "Поровну между участниками"
                                                },
                                                color = colors.text2,
                                                fontSize = 12.sp,
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            FormattedMoneyText(minor = adj.amountMinor, fontSize = 15.sp, color = colors.text)
                                            MicroPillButton(
                                                label = if (adj.splitMode == SplitMode.PROPORTIONAL) "Проп." else "Поровну",
                                                onClick = { onToggleAdjustmentMode(adj.adjustmentId) },
                                            )
                                        }
                                    }
                                    if (idx < receipt.adjustments.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            thickness = 0.5.dp,
                                            color = colors.hairline,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Мягкий нижний градиент под парящей капсулой
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(112.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, colors.bg.copy(alpha = 0.88f), colors.bg)
                    )
                )
        )

        // Нижняя парящая капсула доли активного участника
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = if (colors.isDark) 22.dp else 14.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.45f),
                )
                .clip(CircleShape)
                .background(colors.glassPill)
                .glassBorder(CircleShape)
                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Доля (${activeMarker?.displayName ?: myDisplayName})",
                    color = colors.text2,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                FormattedMoneyText(
                    minor = activeMarkerTotal,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.text,
                )
            }

            Row(
                modifier = Modifier
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(colors.ctaBg)
                    .appleClickable(haptic = true, onClick = onOpenSyncGuest)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiTethering,
                    contentDescription = null,
                    tint = colors.ctaText,
                    modifier = Modifier.size(16.dp),
                )
                Text("Синк рядом", color = colors.ctaText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    val editingItem = editWhoItemId?.let { id -> receipt.items.firstOrNull { it.itemId == id } }
    if (editingItem != null) {
        ModalBottomSheet(
            onDismissRequest = { editWhoItemId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface1,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(editingItem.name, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(MoneyMath.formatRubles(editingItem.totalMinor), color = colors.text2, fontSize = 13.sp)
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colors.surface2)
                            .clickable { editWhoItemId = null },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = colors.text, modifier = Modifier.size(16.dp))
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surface2)
                        .glassBorder(RoundedCornerShape(20.dp)),
                ) {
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
                                MemberAvatar(member.displayName, member.avatarColorHex, size = 30.dp)
                                Text(member.displayName, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MicroPillButton("−") { onAdjustShare(editingItem.itemId, member.memberId, -1) }
                                Text(
                                    text = "$w",
                                    color = colors.text,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(20.dp),
                                )
                                MicroPillButton("+") { onAdjustShare(editingItem.itemId, member.memberId, 1) }
                            }
                        }
                        if (idx < membersList.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 54.dp),
                                thickness = 0.5.dp,
                                color = colors.hairline,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.ctaBg)
                        .appleClickable { editWhoItemId = null },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Готово", color = colors.ctaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Удалить чек?") },
            text = { Text("Чек «${receipt.merchantName}» исчезнет у всех участников после синхронизации, а балансы пересчитаются.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteReceipt()
                    },
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Отмена")
                }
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
private fun MicroPillButton(label: String, onClick: () -> Unit) {
    val colors = LocalRazdeliColors.current
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(CircleShape)
            .background(colors.surface2)
            .border(0.5.dp, colors.hairlineStrong, CircleShape)
            .appleClickable(pressedScale = 0.9f, haptic = true, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = colors.text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
