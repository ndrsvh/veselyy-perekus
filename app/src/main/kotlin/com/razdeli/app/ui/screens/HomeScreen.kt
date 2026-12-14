package com.razdeli.app.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.data.GroupListItem
import com.razdeli.app.data.LocalProfile
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.StatusRingIcon
import com.razdeli.app.ui.components.expressiveListItemShape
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
    nearbyPeersCount: Int,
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
    val scheme = MaterialTheme.colorScheme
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

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = scheme.surface,
        topBar = {
            // Аутентичный Google TopAppBar (как в Google Home / Gmail / Wallet):
            // слева переключатель комнат, справа «Рядом» и аватарка профиля (= Настройки)
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = scheme.surface,
                    scrolledContainerColor = scheme.surfaceContainer,
                ),
                title = {
                    Surface(
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh,
                        onClick = { showGroupsSheet = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = state.name.ifEmpty { "Весёлый перекус" },
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Мои комнаты",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = onOpenSync,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiTethering,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (nearbyPeersCount > 0) "Рядом ($nearbyPeersCount)" else "Рядом",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    // Фирменная круглая/экспрессивная аватарка профиля справа — вход в Настройки (как во всех Google apps)
                    if (profile != null) {
                        Box(
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenSettings),
                        ) {
                            MemberAvatar(
                                name = profile.displayName,
                                colorHex = profile.avatarColorHex,
                                size = 38.dp,
                                memberId = profile.memberId,
                            )
                        }
                    } else {
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = 120.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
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

                if (!localAiReady) {
                    item(key = "ai_banner") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = scheme.tertiaryContainer,
                            contentColor = scheme.onTertiaryContainer,
                            onClick = onOpenAiSheet,
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Локальный ИИ Gemma 4",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "Загрузите офлайн-модель для идеального чтения сложных чеков",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onTertiaryContainer.copy(alpha = 0.82f),
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                }
            }

            // Мягкий градиент снизу под плавающим тулбаром
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, scheme.surface.copy(alpha = 0.90f), scheme.surface)
                        )
                    )
            )

            // Единая цельная плавающая панель Google Material 3 Expressive (одинаковая форма, высота и ритм)
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                shape = CircleShape,
                color = scheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onQuickPickGallery,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Скриншот из галереи",
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onOpenManualReceipt,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = "Ввести вручную",
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Настройки",
                            tint = scheme.onSurfaceVariant,
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Button(
                        onClick = onQuickScanCamera,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Снять чек",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }

    // Шторка управления комнатами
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
                        Text("Мои комнаты", style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                        Text(
                            "Переключайте, переименовывайте или создавайте новые",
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
            title = { Text("Новая комната") },
            text = {
                OutlinedTextField(
                    value = newGroupName,
                    onValueChange = { newGroupName = it },
                    placeholder = { Text("Например, Поездка в горы") },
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
            title = { Text("Добавить друга") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("Имя участника") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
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
                        if (newName.isNotBlank()) {
                            onAddMember(newName, pickedHex)
                            showAddMemberDialog = false
                        }
                    }
                ) { Text("Добавить") }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) { Text("Отмена") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TurnHeroCard(
    suggestedMember: MemberState,
    suggestedBalance: Long,
    members: List<MemberState>,
    presentMemberIds: Set<String>,
    onTogglePresence: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalRazdeliColors.current
    val burstShape = MaterialShapes.SoftBurst.toShape()
    val cloverShape = MaterialShapes.Clover4Leaf.toShape()
    val haloShape = MaterialShapes.Cookie9Sided.toShape()
    val balanceColor = when {
        suggestedBalance < 0L -> colors.neg
        suggestedBalance > 0L -> colors.pos
        else -> scheme.onSurface
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(34.dp),
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Органические геометрические акценты Google Material 3 Expressive на фоне карточки
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 34.dp, y = (-30).dp)
                    .size(164.dp)
                    .clip(burstShape)
                    .background(scheme.primary.copy(alpha = 0.12f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-24).dp, y = 26.dp)
                    .size(110.dp)
                    .clip(cloverShape)
                    .background(scheme.tertiary.copy(alpha = 0.11f))
            )

            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Верхняя полоса бейджей
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.surface.copy(alpha = 0.62f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Payments,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Очередь платить",
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurface,
                            )
                        }
                    }

                    Text(
                        text = "За столом ${presentMemberIds.size} из ${members.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                    )
                }

                // Центральный блок: крупная аватарка в мягком ореоле + имя + контрастная пилюля суммы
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
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(haloShape)
                                .background(scheme.surface.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            MemberAvatar(
                                name = suggestedMember.displayName,
                                colorHex = suggestedMember.avatarColorHex,
                                size = 62.dp,
                                memberId = suggestedMember.memberId,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = suggestedMember.displayName,
                                style = MaterialTheme.typography.displaySmall,
                                color = scheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (suggestedBalance < 0L) "Наибольший минус" else "Все в расчёте",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                                maxLines = 1,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = scheme.surface.copy(alpha = 0.88f),
                    ) {
                        FormattedMoneyText(
                            minor = suggestedBalance,
                            withSign = true,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = balanceColor,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                // Вложенный тональный лоток «За столом» с нативными FilterChip
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = scheme.surface.copy(alpha = 0.36f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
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
                                    selectedContainerColor = scheme.surface,
                                    selectedLabelColor = scheme.onSurface,
                                    selectedLeadingIconColor = scheme.primary,
                                    containerColor = Color.Transparent,
                                    labelColor = scheme.onPrimaryContainer.copy(alpha = 0.75f),
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = on,
                                    borderColor = scheme.onPrimaryContainer.copy(alpha = 0.24f),
                                    selectedBorderColor = Color.Transparent,
                                ),
                            )
                        }
                    }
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
    val scheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Баланс группы",
                style = MaterialTheme.typography.titleSmall,
                color = scheme.primary,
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
                    Text("Закрыть долги", style = MaterialTheme.typography.labelLarge)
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
                    else -> scheme.onSurfaceVariant
                }
                val barFraction = (abs(bal).toFloat() / maxAbsBalance.toFloat()).coerceIn(0f, 1f)

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = expressiveListItemShape(idx, members.size),
                    color = scheme.surfaceContainerLow,
                    onClick = { onEditMemberClick(member) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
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
                                size = 40.dp,
                                memberId = member.memberId,
                            )
                            Text(
                                text = member.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (member.memberId == myMemberId) {
                                Surface(
                                    shape = CircleShape,
                                    color = scheme.secondaryContainer,
                                ) {
                                    Text(
                                        text = "вы",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LinearProgressIndicator(
                                progress = { if (bal == 0L) 0f else barFraction },
                                color = balColor,
                                trackColor = scheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(5.dp),
                            )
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
    val scheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Недавние чеки",
            style = MaterialTheme.typography.titleSmall,
            color = scheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        if (receipts.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow,
            ) {
                Box(
                    modifier = Modifier.padding(26.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Чеков пока нет. Нажмите «Снять чек» внизу.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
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

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = expressiveListItemShape(idx, receipts.size),
                        color = scheme.surfaceContainerLow,
                        onClick = { onOpenReceipt(receipt.receiptId) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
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
                                        style = MaterialTheme.typography.titleMedium,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Платил $payerName, $dateText",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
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
                                        color = scheme.onSurface,
                                    )
                                    if (unassigned > 0) {
                                        Text(
                                            text = "Осталось $unassigned",
                                            color = colors.warn,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    } else if (myShare > 0L) {
                                        Text(
                                            text = "вы ${MoneyMath.formatRubles(myShare)}",
                                            color = scheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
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
