package com.razdeli.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.data.AvatarSpec
import com.razdeli.app.sync.BankAppLauncher
import com.razdeli.app.sync.SettlementCardRenderer
import com.razdeli.app.ui.components.AmbientBackdropCanvas
import com.razdeli.app.ui.components.CelebrationPulseOverlay
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.RollingMoneyText
import com.razdeli.app.ui.components.SwipeToConfirmTransfer
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroChip
import com.razdeli.app.ui.heroui.HeroChipVariant
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroTabs
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.balance.ShareSummaryFormatter
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.money.MoneyMath
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettleScreen(
    myMemberId: String? = null,
    groupState: GroupState?,
    balanceSummary: BalanceSummary?,
    initialRoundTo10: Boolean = false,
    onBack: () -> Unit,
    onOpenReceipt: (String) -> Unit = {},
    onRecordTransfer: (fromId: String, toId: String, amountMinor: Long) -> Unit,
    onUpdateMemberSbp: (memberId: String, phone: String?, bank: String?) -> Unit = { _, _, _ -> },
    onCopyToast: (String) -> Unit = {},
) {
    val hero = HeroTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val state = groupState ?: return
    val summary = balanceSummary ?: return
    val transfers = summary.minimalTransfers
    val settlements = state.settlements.values.sortedByDescending { it.settledAtMs }
    val allMembers = remember(state.members, myMemberId) {
        state.members.values.sortedWith(
            compareByDescending<com.razdeli.domain.crdt.MemberState> { it.memberId == myMemberId }
                .thenBy { it.displayName.lowercase() }
        )
    }
    val myPreferredBank = remember(state.members, myMemberId) {
        myMemberId?.let { state.members[it]?.avatarColorHex }?.let { AvatarSpec.parse(it).sbpBank }
    }
    var roundTo10 by remember(initialRoundTo10) { mutableStateOf(initialRoundTo10) }
    var sbpEditingMemberId by remember { mutableStateOf<String?>(null) }
    var breakdownMemberId by remember { mutableStateOf<String?>(null) }
    var showAnalyticsSheet by remember { mutableStateOf(false) }

    // Праздничный микро-импульс, когда все долги закрыты
    var prevTransfersCount by remember { mutableIntStateOf(transfers.size) }
    var celebrationKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(transfers.size) {
        if (prevTransfersCount > 0 && transfers.isEmpty()) {
            celebrationKey++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        prevTransfersCount = transfers.size
    }

    val totalToTransferMinor = remember(transfers, roundTo10) {
        transfers.sumOf { t ->
            if (roundTo10) ShareSummaryFormatter.roundMinorTo10Rubles(t.amountMinor) else t.amountMinor
        }
    }

    fun shareTextSummary() {
        val text = ShareSummaryFormatter.formatSettlementSummary(state, summary, roundTo10)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Поделиться итогами"))
    }

    fun sharePngCard() {
        SettlementCardRenderer.renderAndShare(
            context = context,
            state = state,
            summary = summary,
            roundTo10 = roundTo10,
            darkTheme = hero.isDark,
        )
    }

    fun copyToClipboard(label: String, text: String, toast: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onCopyToast(toast)
    }

    fun openBankForSbp(phoneOrBadge: String, recipientName: String, recipientBank: String?, amountMinor: Long? = null) {
        val res = BankAppLauncher.copyAndOpenBank(
            context = context,
            phoneOrBadge = phoneOrBadge,
            recipientName = recipientName,
            preferredSenderBank = myPreferredBank,
            recipientBank = recipientBank,
        )
        val sumPart = amountMinor?.let { " (${MoneyMath.formatRubles(it)})" }.orEmpty()
        if (res.launched && res.bankName != null) {
            onCopyToast("Номер скопирован, открываем ${res.bankName}$sumPart")
        } else {
            onCopyToast("Номер СБП скопирован, вставьте его в приложении банка$sumPart")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(hero.background)
            .navigationBarsPadding(),
    ) {
        AmbientBackdropCanvas(
            primaryGlow = if (transfers.isEmpty()) hero.success else hero.ambientGlow,
            secondaryGlow = hero.ambientGlowSecondary,
            intensity = if (transfers.isEmpty()) 1.15f else 0.9f,
        )
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        text = "Взаиморасчёты",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = hero.foreground,
                    )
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        if (state.receipts.isNotEmpty()) {
                            HeroIconButton(
                                icon = Icons.Rounded.BarChart,
                                contentDescription = "Итоги компании",
                                onClick = { showAnalyticsSheet = true },
                                color = HeroColor.DEFAULT,
                                variant = HeroButtonVariant.FLAT,
                                size = 38.dp,
                                iconSize = 19.dp,
                                shape = CircleShape,
                            )
                        }
                        if (transfers.isNotEmpty()) {
                            HeroIconButton(
                                icon = Icons.Rounded.Share,
                                contentDescription = "Поделиться текстом",
                                onClick = ::shareTextSummary,
                                color = HeroColor.DEFAULT,
                                variant = HeroButtonVariant.FLAT,
                                size = 38.dp,
                                iconSize = 18.dp,
                                shape = CircleShape,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = hero.background.copy(alpha = 0f),
                    scrolledContainerColor = hero.background.copy(alpha = 0f),
                ),
            )

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (transfers.isNotEmpty()) {
                    item(key = "settle_editorial_hero") {
                        val countLabel = when {
                            transfers.size % 100 in 11..14 -> "${transfers.size} переводов"
                            transfers.size % 10 == 1 -> "${transfers.size} перевод"
                            transfers.size % 10 in 2..4 -> "${transfers.size} перевода"
                            else -> "${transfers.size} переводов"
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "К ПЕРЕВОДУ ($countLabel)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp,
                                color = hero.foregroundMuted,
                            )
                            RollingMoneyText(
                                minor = totalToTransferMinor,
                                fontSize = 38.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = hero.foreground,
                            )
                            HeroTabs(
                                tabs = listOf("До копеек", "Округлить до 10 ₽"),
                                selectedIndex = if (roundTo10) 1 else 0,
                                onSelect = { roundTo10 = it == 1 },
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }

                if (transfers.isEmpty()) {
                    item(key = "all_settled_card") {
                        HeroCard(contentPadding = PaddingValues(28.dp)) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(hero.successFlat),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = hero.success, modifier = Modifier.size(26.dp))
                                }
                                Text(
                                    text = "Все в расчёте",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = hero.foreground,
                                )
                                Text(
                                    text = "Никто никому ничего не должен.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = hero.foregroundMuted,
                                )
                            }
                        }
                    }
                } else {
                    items(
                        count = transfers.size,
                        key = { idx -> "${transfers[idx].fromMemberId}_${transfers[idx].toMemberId}_${transfers[idx].amountMinor}_$idx" },
                    ) { idx ->
                        val transfer = transfers[idx]
                        val from = state.members[transfer.fromMemberId]
                        val to = state.members[transfer.toMemberId]
                        val fromName = from?.displayName ?: "Участник"
                        val toName = to?.displayName ?: "Участник"
                        val displayAmount = if (roundTo10) {
                            ShareSummaryFormatter.roundMinorTo10Rubles(transfer.amountMinor)
                        } else {
                            transfer.amountMinor
                        }
                        val toSpec = remember(to?.avatarColorHex) {
                            to?.avatarColorHex?.let { AvatarSpec.parse(it) }
                        }
                        val sbpBadge = toSpec?.formatSbpBadge()

                        HeroCard(
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        MemberAvatar(fromName, from?.avatarColorHex ?: "#F31260", size = 34.dp, memberId = from?.memberId, previewOnClick = true)
                                        Text(fromName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
                                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = hero.foregroundMuted, modifier = Modifier.size(16.dp))
                                        MemberAvatar(toName, to?.avatarColorHex ?: "#17C964", size = 34.dp, memberId = to?.memberId, previewOnClick = true)
                                        Text(toName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
                                    }
                                    RollingMoneyText(
                                        minor = displayAmount,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = hero.foreground,
                                    )
                                }

                                // Блок СБП-реквизитов получателя + кнопка «Открыть банк»
                                if (sbpBadge != null) {
                                    val phoneVal = toSpec.sbpPhone?.ifBlank { null } ?: sbpBadge
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = hero.content2,
                                            border = BorderStroke(1.dp, hero.divider),
                                            onClick = {
                                                copyToClipboard("СБП $toName", phoneVal, "Скопировали СБП ($toName)")
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.weight(1f),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.AccountBalance,
                                                        contentDescription = null,
                                                        tint = hero.success,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Text(
                                                        text = sbpBadge,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = hero.foreground,
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCopy,
                                                    contentDescription = "Скопировать",
                                                    tint = hero.foregroundMuted,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = hero.primary,
                                            onClick = {
                                                openBankForSbp(phoneVal, toName, toSpec.sbpBank, displayAmount)
                                            },
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Text(
                                                    text = "В банк",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = hero.primaryForeground,
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                    contentDescription = "Открыть банк",
                                                    tint = hero.primaryForeground,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    val isMe = transfer.toMemberId == myMemberId
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = hero.content2.copy(alpha = 0.7f),
                                        border = BorderStroke(1.dp, hero.divider),
                                        onClick = { sbpEditingMemberId = transfer.toMemberId },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    tint = hero.foregroundMuted,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = if (isMe) {
                                                        "Указать мои реквизиты СБП"
                                                    } else {
                                                        "Реквизиты $toName не указаны"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = hero.foregroundMuted,
                                                )
                                            }
                                            Text(
                                                text = "Добавить",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = hero.foreground,
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SwipeToConfirmTransfer(
                                        label = "Потяните, чтобы отметить",
                                        onConfirm = {
                                            onRecordTransfer(transfer.fromMemberId, transfer.toMemberId, displayAmount)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    HeroIconButton(
                                        icon = Icons.Rounded.ContentCopy,
                                        contentDescription = "Скопировать перевод",
                                        onClick = {
                                            val sbpPart = sbpBadge?.let { " ($it)" }.orEmpty()
                                            val text = "$fromName → $toName: ${MoneyMath.formatRubles(displayAmount)}$sbpPart"
                                            copyToClipboard("Перевод", text, "Скопировали перевод")
                                        },
                                        size = 46.dp,
                                        iconSize = 18.dp,
                                        shape = CircleShape,
                                    )
                                }
                            }
                        }
                    }

                    // Отправка итогов красивой PNG-карточкой или текстом
                    item(key = "share_summary_ctas") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HeroButton(
                                onClick = ::sharePngCard,
                                color = HeroColor.PRIMARY,
                                variant = HeroButtonVariant.SOLID,
                                shape = CircleShape,
                                height = 52.dp,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Карточкой в чат",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            HeroButton(
                                onClick = ::shareTextSummary,
                                color = HeroColor.DEFAULT,
                                variant = HeroButtonVariant.BORDERED,
                                shape = CircleShape,
                                height = 52.dp,
                                contentPadding = PaddingValues(horizontal = 18.dp),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Текстом",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                // Всегда доступный справочник участников: баланс («Откуда сумма?») и СБП
                if (allMembers.isNotEmpty()) {
                    item(key = "members_sbp_directory") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Участники: расшифровка и СБП",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foregroundMuted,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            HeroCard(contentPadding = PaddingValues(0.dp)) {
                                allMembers.forEachIndexed { idx, member ->
                                    val spec = remember(member.avatarColorHex) { AvatarSpec.parse(member.avatarColorHex) }
                                    val badge = spec.formatSbpBadge()
                                    val isMe = member.memberId == myMemberId
                                    val netBalance = summary.memberBalancesMinor[member.memberId] ?: 0L
                                    Surface(
                                        color = androidx.compose.ui.graphics.Color.Transparent,
                                        onClick = { breakdownMemberId = member.memberId },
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
                                                MemberAvatar(
                                                    name = member.displayName,
                                                    colorHex = member.avatarColorHex,
                                                    size = 36.dp,
                                                    memberId = member.memberId,
                                                    previewOnClick = true,
                                                )
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        Text(
                                                            text = if (isMe) "${member.displayName} (вы)" else member.displayName,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = hero.foreground,
                                                        )
                                                        if (netBalance != 0L) {
                                                            Text(
                                                                text = MoneyMath.formatRubles(netBalance, withSign = true),
                                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (netBalance > 0L) hero.success else hero.danger,
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = badge ?: "СБП не указаны (нажмите для деталей)",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (badge != null) hero.success else hero.foregroundMuted,
                                                    )
                                                }
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (badge != null) {
                                                    HeroIconButton(
                                                        icon = Icons.Rounded.ContentCopy,
                                                        contentDescription = "Скопировать СБП",
                                                        onClick = {
                                                            val toCopy = spec.sbpPhone?.ifBlank { null } ?: badge
                                                            copyToClipboard("СБП ${member.displayName}", toCopy, "Скопировали СБП (${member.displayName})")
                                                        },
                                                        size = 34.dp,
                                                        iconSize = 16.dp,
                                                        variant = HeroButtonVariant.FLAT,
                                                        shape = CircleShape,
                                                    )
                                                }
                                                HeroIconButton(
                                                    icon = if (badge != null) Icons.Rounded.Edit else Icons.Rounded.Add,
                                                    contentDescription = "Изменить реквизиты",
                                                    onClick = { sbpEditingMemberId = member.memberId },
                                                    size = 34.dp,
                                                    iconSize = 16.dp,
                                                    variant = HeroButtonVariant.FLAT,
                                                    shape = CircleShape,
                                                )
                                            }
                                        }
                                    }
                                    if (idx < allMembers.lastIndex) {
                                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (settlements.isNotEmpty()) {
                    item(key = "settlements_history") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "История переводов",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foregroundMuted,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            val fmt = remember { SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("ru")) }
                            HeroCard(contentPadding = PaddingValues(0.dp)) {
                                settlements.forEachIndexed { idx, s ->
                                    val fromName = state.members[s.fromMemberId]?.displayName ?: "Участник"
                                    val toName = state.members[s.toMemberId]?.displayName ?: "Участник"
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column {
                                            Text("$fromName → $toName", style = MaterialTheme.typography.titleSmall, color = hero.foreground)
                                            Text(fmt.format(Date(s.settledAtMs)), style = MaterialTheme.typography.bodySmall, color = hero.foregroundMuted)
                                        }
                                        HeroChip(
                                            text = MoneyMath.formatRubles(s.amountMinor),
                                            color = HeroColor.SUCCESS,
                                            variant = HeroChipVariant.FLAT,
                                        )
                                    }
                                    if (idx < settlements.lastIndex) {
                                        HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        CelebrationPulseOverlay(triggerKey = celebrationKey)
    }

    val editingId = sbpEditingMemberId
    val editingMember = editingId?.let { state.members[it] }
    if (editingId != null && editingMember != null) {
        val editingSpec = remember(editingMember.avatarColorHex) { AvatarSpec.parse(editingMember.avatarColorHex) }
        val isMe = editingId == myMemberId
        SbpEditorSheet(
            title = if (isMe) "Мои реквизиты СБП" else "СБП: ${editingMember.displayName}",
            subtitle = if (isMe) {
                "Синхронизируются во всех комнатах и сразу появятся у друзей в расчётах."
            } else {
                "Реквизиты сохранятся в этой комнате и будут видны всем участникам."
            },
            initialPhone = editingSpec.sbpPhone.orEmpty(),
            initialBank = editingSpec.sbpBank.orEmpty(),
            onDismiss = { sbpEditingMemberId = null },
            onSave = { phone, bank ->
                onUpdateMemberSbp(editingId, phone, bank)
                sbpEditingMemberId = null
            },
        )
    }

    val detailMemberId = breakdownMemberId
    if (detailMemberId != null) {
        MemberBreakdownSheet(
            state = state,
            summary = summary,
            memberId = detailMemberId,
            isMe = detailMemberId == myMemberId,
            onDismiss = { breakdownMemberId = null },
            onCopySbp = { phoneVal, name -> copyToClipboard("СБП $name", phoneVal, "Скопировали СБП ($name)") },
            onOpenBank = { phoneVal, name, bank -> openBankForSbp(phoneVal, name, bank) },
            onEditSbp = {
                breakdownMemberId = null
                sbpEditingMemberId = detailMemberId
            },
        )
    }

    if (showAnalyticsSheet) {
        GroupAnalyticsSheet(
            state = state,
            summary = summary,
            myMemberId = myMemberId,
            onDismiss = { showAnalyticsSheet = false },
            onSelectMember = { mid ->
                showAnalyticsSheet = false
                breakdownMemberId = mid
            },
            onSelectReceipt = onOpenReceipt,
        )
    }
}
