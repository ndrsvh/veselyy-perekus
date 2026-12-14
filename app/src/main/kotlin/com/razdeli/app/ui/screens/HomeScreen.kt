package com.razdeli.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import com.razdeli.app.data.GroupListItem
import com.razdeli.app.data.LocalProfile
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.StatusRingIcon
import com.razdeli.app.ui.components.appleClickable
import com.razdeli.app.ui.components.expressiveListItemShape
import com.razdeli.app.ui.components.glassBorder
import com.razdeli.app.ui.components.parseHexColor
import com.razdeli.app.ui.theme.AvatarPaletteHex
import com.razdeli.app.ui.theme.LocalRazdeliColors
import com.razdeli.domain.balance.BalanceSummary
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    profile: LocalProfile?,
    groups: List<GroupListItem>,
    groupState: GroupState?,
    balanceSummary: BalanceSummary?,
    presentMemberIds: Set<String>,
    isDarkTheme: Boolean,
    nearbyPeersCount: Int,
    localAiReady: Boolean,
    onToggleTheme: () -> Unit,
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
) {
    val colors = LocalRazdeliColors.current
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 74.dp,
                bottom = 120.dp,
                start = 18.dp,
                end = 18.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .appleClickable(pressedScale = 0.985f, haptic = true) { showGroupsSheet = true },
                ) {
                    Text(
                        text = "Весёлый перекус",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = state.name.ifEmpty { "Комната" },
                            style = MaterialTheme.typography.displaySmall,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Управление комнатами",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = "Участников: ${state.members.size}, комнат: ${groups.size}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            if (suggestedMember != null) {
                item(key = "turn_card") {
                    TurnHeroCard(
                        suggestedMember = suggestedMember,
                        suggestedBalance = suggestedBalance,
                        members = state.members.values.toList(),
                        presentMemberIds = presentMemberIds,
                        onTogglePresence = onTogglePresence,
                    )
                }
            }

            item(key = "balances") {
                BalancesCardSection(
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
                ReceiptsCardSection(
                    receipts = sortedReceipts,
                    members = state.members,
                    summary = summary,
                    myMemberId = profile?.memberId,
                    onOpenReceipt = onOpenReceipt,
                )
            }
        }

        // Изолированная верхняя шапка: скролл рекомпозирует ТОЛЬКО её, а не весь LazyColumn!
        HomeTopBar(
            listState = listState,
            groupName = state.name.ifEmpty { "Весёлый перекус" },
            isDarkTheme = isDarkTheme,
            nearbyPeersCount = nearbyPeersCount,
            localAiReady = localAiReady,
            onOpenGroups = { showGroupsSheet = true },
            onToggleTheme = onToggleTheme,
            onOpenAiSheet = onOpenAiSheet,
            onOpenSync = onOpenSync,
        )

        // Мягкий нижний градиент, чтобы текст под плавающей панелью растворялся чисто
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(116.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, colors.bg.copy(alpha = 0.88f), colors.bg)
                    )
                )
        )

        // Официальный Google Material 3 Expressive HorizontalFloatingToolbar + ExtendedFAB
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HorizontalFloatingToolbar(
                expanded = true,
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            ) {
                IconButton(onClick = onQuickPickGallery) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = "Скриншот из галереи",
                    )
                }
                IconButton(onClick = onOpenManualReceipt) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = "Ввести вручную",
                    )
                }
                IconButton(onClick = onOpenSync) {
                    Icon(
                        imageVector = Icons.Rounded.WifiTethering,
                        contentDescription = "Комната рядом",
                    )
                }
            }

            ExtendedFloatingActionButton(
                onClick = onQuickScanCamera,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(20.dp),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                    )
                },
                text = {
                    Text(
                        text = "Снять чек",
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
            )
        }
    }

    if (showGroupsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showGroupsSheet = false },
            containerColor = scheme.surfaceContainerLow,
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
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "Переключайте, переименовывайте или создавайте новые",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { showGroupsSheet = false },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", modifier = Modifier.size(18.dp))
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    groups.forEachIndexed { idx, item ->
                        val active = item.groupId == state.groupId
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = expressiveListItemShape(idx, groups.size),
                            color = if (active) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            onClick = {
                                onSelectGroup(item.groupId)
                                showGroupsSheet = false
                            },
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
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    MemberAvatar(
                                        name = item.name,
                                        colorHex = AvatarPaletteHex[idx % AvatarPaletteHex.size],
                                        size = 40.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (active) scheme.onPrimaryContainer else scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Участников: ${item.memberCount}, чеков: ${item.receiptCount}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (active) scheme.onPrimaryContainer.copy(alpha = 0.78f) else scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { renamingGroup = item },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Переименовать",
                                            tint = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { deletingGroup = item },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Удалить",
                                            tint = if (active) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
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
                    Button(
                        onClick = {
                            showGroupsSheet = false
                            showCreateGroupDialog = true
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Новая", style = MaterialTheme.typography.labelLarge)
                    }

                    FilledTonalButton(
                        onClick = {
                            showGroupsSheet = false
                            onJoinFriendRoom()
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Войти рядом", style = MaterialTheme.typography.labelLarge)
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
            title = { Text("Переименовать комнату") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (editedName.isNotBlank()) {
                            onRenameGroup(groupToRename.groupId, editedName)
                            renamingGroup = null
                        }
                    }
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
            title = { Text("Удалить комнату?") },
            text = {
                Text("Комната «${groupToDelete.name}» и все её чеки (${groupToDelete.receiptCount}) будут удалены с этого устройства.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteGroup(groupToDelete.groupId)
                        deletingGroup = null
                        showGroupsSheet = false
                    }
                ) { Text("Удалить", color = scheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletingGroup = null }) { Text("Отмена") }
            },
        )
    }

    val memberToEdit = editingMember
    if (memberToEdit != null) {
        var editedName by remember(memberToEdit.memberId) { mutableStateOf(memberToEdit.displayName) }
        var pickedHex by remember(memberToEdit.memberId) { mutableStateOf(memberToEdit.avatarColorHex) }
        AlertDialog(
            onDismissRequest = { editingMember = null },
            title = { Text("Участник") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AvatarPaletteHex.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .then(if (hex == pickedHex) Modifier.border(2.5.dp, scheme.onSurface, CircleShape) else Modifier)
                                    .clickable { pickedHex = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (editedName.isNotBlank()) {
                            onUpdateMember(memberToEdit.memberId, editedName, pickedHex)
                            editingMember = null
                        }
                    }
                ) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { editingMember = null }) { Text("Отмена") }
            },
        )
    }

    if (showCreateGroupDialog) {
        var newGroupName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            containerColor = colors.surface1,
            title = { Text("Новая компания", color = colors.text, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newGroupName,
                    onValueChange = { newGroupName = it },
                    placeholder = { Text("Например, Поездка в горы", color = colors.text3) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newGroupName.isNotBlank()) {
                            onCreateGroup(newGroupName)
                            showCreateGroupDialog = false
                        }
                    }
                ) {
                    Text("Создать", color = colors.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) {
                    Text("Отмена", color = colors.text2)
                }
            },
        )
    }

    if (showAddMemberDialog) {
        var newName by remember { mutableStateOf("") }
        var pickedHex by remember { mutableStateOf(AvatarPaletteHex[(state.members.size) % AvatarPaletteHex.size]) }
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            containerColor = colors.surface1,
            title = { Text("Добавить друга", color = colors.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("Имя участника", color = colors.text3) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AvatarPaletteHex.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .then(if (hex == pickedHex) Modifier.border(2.dp, colors.text, CircleShape) else Modifier)
                                    .clickable { pickedHex = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onAddMember(newName, pickedHex)
                            showAddMemberDialog = false
                        }
                    }
                ) {
                    Text("Добавить", color = colors.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) {
                    Text("Отмена", color = colors.text2)
                }
            },
        )
    }
}

@Composable
private fun HomeTopBar(
    listState: LazyListState,
    groupName: String,
    isDarkTheme: Boolean,
    nearbyPeersCount: Int,
    localAiReady: Boolean,
    onOpenGroups: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenAiSheet: () -> Unit,
    onOpenSync: () -> Unit,
) {
    val colors = LocalRazdeliColors.current
    val scrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 44 }
    }
    val barBg by animateColorAsState(
        targetValue = if (scrolled) colors.glassPill else Color.Transparent,
        animationSpec = tween(180),
        label = "topBarBg",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(barBg)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .then(if (scrolled) Modifier.appleClickable(onClick = onOpenGroups) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (scrolled) groupName else "",
                    color = colors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (scrolled) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = colors.text2,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val scheme = MaterialTheme.colorScheme
                FilledTonalIconButton(
                    onClick = onOpenAiSheet,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (localAiReady) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        contentColor = if (localAiReady) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Локальный ИИ",
                        modifier = Modifier.size(20.dp),
                    )
                }

                FilledTonalIconButton(
                    onClick = onToggleTheme,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = scheme.surfaceContainerHigh,
                        contentColor = scheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = "Тема",
                        modifier = Modifier.size(20.dp),
                    )
                }

                FilledTonalButton(
                    onClick = onOpenSync,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiTethering,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (nearbyPeersCount > 0) "Рядом ($nearbyPeersCount)" else "Рядом",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        if (scrolled) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
        }
    }
}

@Composable
private fun TurnHeroCard(
    suggestedMember: MemberState,
    suggestedBalance: Long,
    members: List<MemberState>,
    presentMemberIds: Set<String>,
    onTogglePresence: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(32.dp)

    // Фирменная тональная hero-карточка Material You (primaryContainer / onPrimaryContainer)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape,
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Payments,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Сегодня очередь платить",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }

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
                        name = suggestedMember.displayName,
                        colorHex = suggestedMember.avatarColorHex,
                        size = 54.dp,
                    )
                    Column {
                        Text(
                            text = suggestedMember.displayName,
                            style = MaterialTheme.typography.headlineLarge,
                            color = scheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (suggestedBalance < 0L) {
                                "Наибольший минус"
                            } else {
                                "Все в расчёте"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                            maxLines = 1,
                        )
                    }
                }

                FormattedMoneyText(
                    minor = suggestedBalance,
                    withSign = true,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onPrimaryContainer,
                )
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = scheme.onPrimaryContainer.copy(alpha = 0.14f),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "За столом",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.padding(end = 2.dp),
                )
                members.forEach { member ->
                    val on = member.memberId in presentMemberIds
                    FilterChip(
                        selected = on,
                        onClick = { onTogglePresence(member.memberId) },
                        label = {
                            Text(
                                text = member.displayName,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        leadingIcon = if (on) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else null,
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = scheme.surface.copy(alpha = 0.92f),
                            selectedLabelColor = scheme.onSurface,
                            selectedLeadingIconColor = scheme.primary,
                            containerColor = Color.Transparent,
                            labelColor = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = on,
                            borderColor = scheme.onPrimaryContainer.copy(alpha = 0.28f),
                            selectedBorderColor = Color.Transparent,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun BalancesCardSection(
    members: List<MemberState>,
    balances: Map<String, Long>,
    maxAbsBalance: Long,
    myMemberId: String?,
    onAddMemberClick: () -> Unit,
    onEditMemberClick: (MemberState) -> Unit,
    onOpenSettle: () -> Unit,
) {
    val colors = LocalRazdeliColors.current
    val cardShape = RoundedCornerShape(22.dp)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Баланс группы",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = onAddMemberClick,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PersonAdd,
                        contentDescription = "Добавить друга",
                        modifier = Modifier.size(18.dp),
                    )
                }
                TextButton(
                    onClick = onOpenSettle,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "Закрыть долги",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            members.forEachIndexed { idx, member ->
                val bal = balances[member.memberId] ?: 0L
                val balColor = when {
                    bal > 0L -> colors.pos
                    bal < 0L -> colors.neg
                    else -> colors.text3
                }
                val barFraction = (abs(bal).toFloat() / maxAbsBalance.toFloat()).coerceIn(0f, 1f)
                val rowShape = expressiveListItemShape(idx, members.size)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(rowShape)
                        .background(colors.surface1)
                        .appleClickable(pressedScale = 0.99f, haptic = true) { onEditMemberClick(member) }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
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
                            size = 34.dp,
                        )
                        Text(
                            text = member.displayName,
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (member.memberId == myMemberId) {
                            Text(
                                text = "вы",
                                color = colors.accentOnContainer,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.accentSoft)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.surface3),
                        ) {
                            if (bal != 0L) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(barFraction)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(balColor),
                                )
                            }
                        }
                        FormattedMoneyText(
                            minor = bal,
                            withSign = true,
                            fontSize = 15.sp,
                            color = balColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptsCardSection(
    receipts: List<ReceiptState>,
    members: Map<String, MemberState>,
    summary: BalanceSummary,
    myMemberId: String?,
    onOpenReceipt: (String) -> Unit,
) {
    val colors = LocalRazdeliColors.current
    val cardShape = RoundedCornerShape(22.dp)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Недавние чеки",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )

        if (receipts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(colors.surface1)
                    .glassBorder(cardShape)
                    .padding(26.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Чеков пока нет. Нажмите «Новый чек» внизу.",
                    color = colors.text2,
                    fontSize = 14.sp,
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                receipts.forEachIndexed { idx, receipt ->
                    val bd = summary.receiptBreakdowns[receipt.receiptId]
                    val payerName = members[receipt.paidByMemberId]?.displayName ?: "Участник"
                    val unassigned = bd?.unassignedItemIds?.size ?: 0
                    val doneCount = receipt.items.size - unassigned
                    val myShare = myMemberId?.let { bd?.memberConsumedMinor?.get(it) ?: 0L } ?: 0L
                    val dateText = remember(receipt.purchasedAtMs) { formatReceiptDateFast(receipt.purchasedAtMs) }
                    val rowShape = expressiveListItemShape(idx, receipts.size)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(colors.surface1)
                            .appleClickable(pressedScale = 0.985f, haptic = true) { onOpenReceipt(receipt.receiptId) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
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
                                    color = colors.text,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Платил $payerName, $dateText",
                                    color = colors.text2,
                                    fontSize = 12.5.sp,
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
                            Column(horizontalAlignment = Alignment.End) {
                                FormattedMoneyText(
                                    minor = receipt.totalMinor,
                                    fontSize = 15.5.sp,
                                    color = colors.text,
                                )
                                if (unassigned > 0) {
                                    Text(
                                        text = "Осталось $unassigned",
                                        color = colors.warn,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                } else if (myShare > 0L) {
                                    Text(
                                        text = "вы ${MoneyMath.formatRubles(myShare)}",
                                        color = colors.text2,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = colors.text3,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatReceiptDateFast(epochMs: Long): String {
    val diffHours = (System.currentTimeMillis() - epochMs) / (1000L * 60 * 60)
    return if (diffHours < 24) {
        "сегодня в ${TIME_FMT.get()!!.format(Date(epochMs))}"
    } else {
        DAY_FMT.get()!!.format(Date(epochMs))
    }
}
