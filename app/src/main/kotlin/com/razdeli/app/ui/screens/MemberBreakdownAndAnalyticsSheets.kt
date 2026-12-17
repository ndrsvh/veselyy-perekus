package com.razdeli.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.data.AvatarSpec
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.RollingMoneyText
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.balance.MemberBreakdownCalculator
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.money.MoneyMath
import kotlin.math.abs

/**
 * Прозрачная выписка «Откуда взялась эта сумма?» по конкретному участнику комнаты.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberBreakdownSheet(
    state: GroupState,
    summary: BalanceSummary,
    memberId: String,
    isMe: Boolean,
    onDismiss: () -> Unit,
    onCopySbp: (phoneOrBadge: String, displayName: String) -> Unit,
    onOpenBank: (phoneOrBadge: String, displayName: String, bank: String?) -> Unit,
    onEditSbp: () -> Unit,
) {
    val hero = HeroTheme.colors
    val member = state.members[memberId] ?: return
    val breakdown = remember(state, summary, memberId) {
        MemberBreakdownCalculator.calculateMemberBreakdown(state, summary, memberId)
    }
    val spec = remember(member.avatarColorHex) { AvatarSpec.parse(member.avatarColorHex) }
    val sbpBadge = spec.formatSbpBadge()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = hero.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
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
                    MemberAvatar(
                        name = member.displayName,
                        colorHex = member.avatarColorHex,
                        size = 44.dp,
                        memberId = member.memberId,
                        previewOnClick = true,
                    )
                    Column {
                        Text(
                            text = if (isMe) "${member.displayName} (вы)" else member.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = hero.foreground,
                        )
                        Text(
                            text = "Детализация баланса",
                            style = MaterialTheme.typography.bodySmall,
                            color = hero.foregroundMuted,
                        )
                    }
                }
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            }

            // Итоговый баланс + сводка (Оплатил / Наел)
            HeroCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when {
                                breakdown.netBalanceMinor > 0L -> "ДРУЗЬЯ ДОЛЖНЫ"
                                breakdown.netBalanceMinor < 0L -> "К ПЕРЕВОДУ"
                                else -> "В РАСЧЁТЕ"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.7.sp,
                            color = hero.foregroundMuted,
                        )
                        RollingMoneyText(
                            minor = breakdown.netBalanceMinor,
                            withSign = breakdown.netBalanceMinor != 0L,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = when {
                                breakdown.netBalanceMinor > 0L -> hero.success
                                breakdown.netBalanceMinor < 0L -> hero.danger
                                else -> hero.foreground
                            },
                        )
                    }
                    HorizontalDivider(color = hero.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Оплатил", style = MaterialTheme.typography.labelSmall, color = hero.foregroundMuted)
                            FormattedMoneyText(
                                minor = breakdown.totalPaidMinor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Наел", style = MaterialTheme.typography.labelSmall, color = hero.foregroundMuted)
                            FormattedMoneyText(
                                minor = breakdown.totalConsumedMinor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Переводы", style = MaterialTheme.typography.labelSmall, color = hero.foregroundMuted)
                            val netSettlements = breakdown.totalSentSettlementsMinor - breakdown.totalReceivedSettlementsMinor
                            FormattedMoneyText(
                                minor = netSettlements,
                                withSign = netSettlements != 0L,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                            )
                        }
                    }
                }
            }

            // Блок реквизитов СБП прямо в выписке
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = hero.content1,
                border = BorderStroke(1.dp, hero.divider),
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
                        Icon(
                            imageVector = Icons.Rounded.AccountBalance,
                            contentDescription = null,
                            tint = if (sbpBadge != null) hero.success else hero.foregroundMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text("Реквизиты СБП", style = MaterialTheme.typography.labelSmall, color = hero.foregroundMuted)
                            Text(
                                text = sbpBadge ?: "Не указаны",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foreground,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (sbpBadge != null) {
                            val phoneVal = spec.sbpPhone?.ifBlank { null } ?: sbpBadge
                            HeroIconButton(
                                icon = Icons.Rounded.ContentCopy,
                                contentDescription = "Скопировать",
                                onClick = { onCopySbp(phoneVal, member.displayName) },
                                size = 34.dp,
                                iconSize = 16.dp,
                                variant = HeroButtonVariant.FLAT,
                                shape = CircleShape,
                            )
                            HeroIconButton(
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Открыть банк",
                                onClick = { onOpenBank(phoneVal, member.displayName, spec.sbpBank) },
                                size = 34.dp,
                                iconSize = 16.dp,
                                variant = HeroButtonVariant.FLAT,
                                shape = CircleShape,
                            )
                        }
                        HeroIconButton(
                            icon = Icons.Rounded.Edit,
                            contentDescription = "Изменить СБП",
                            onClick = onEditSbp,
                            size = 34.dp,
                            iconSize = 16.dp,
                            variant = HeroButtonVariant.FLAT,
                            shape = CircleShape,
                        )
                    }
                }
            }

            if (breakdown.paidReceipts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Оплатил чеки (${breakdown.paidReceipts.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = hero.foregroundMuted,
                    )
                    HeroCard(contentPadding = PaddingValues(0.dp)) {
                        breakdown.paidReceipts.forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry.merchantName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = hero.foreground,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FormattedMoneyText(
                                    minor = entry.accountedMinor,
                                    withSign = true,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = hero.success,
                                )
                            }
                            if (idx < breakdown.paidReceipts.lastIndex) {
                                HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
            }

            if (breakdown.consumedReceipts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Доля по чекам (${breakdown.consumedReceipts.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = hero.foregroundMuted,
                    )
                    HeroCard(contentPadding = PaddingValues(0.dp)) {
                        breakdown.consumedReceipts.forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = entry.merchantName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = hero.foreground,
                                    )
                                    if (entry.itemNames.isNotEmpty()) {
                                        Text(
                                            text = entry.itemNames.joinToString(", "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = hero.foregroundMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                FormattedMoneyText(
                                    minor = -entry.shareMinor,
                                    withSign = true,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = hero.foreground,
                                )
                            }
                            if (idx < breakdown.consumedReceipts.lastIndex) {
                                HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
            }

            if (breakdown.settlements.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Учтённые переводы",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = hero.foregroundMuted,
                    )
                    HeroCard(contentPadding = PaddingValues(0.dp)) {
                        breakdown.settlements.forEachIndexed { idx, s ->
                            val otherName = state.members[s.counterpartyMemberId]?.displayName ?: "Участник"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (s.isOutgoing) "Перевёл → $otherName" else "Получил ← $otherName",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = hero.foreground,
                                )
                                FormattedMoneyText(
                                    minor = if (s.isOutgoing) s.amountMinor else -s.amountMinor,
                                    withSign = true,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (s.isOutgoing) hero.success else hero.foreground,
                                )
                            }
                            if (idx < breakdown.settlements.lastIndex) {
                                HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Сводка компании в монохромном стиле Revolut Analytics:
 * общий бюджет, средний расход на человека, сравнение вклада каждого участника и топ чеков.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupAnalyticsSheet(
    state: GroupState,
    summary: BalanceSummary,
    myMemberId: String?,
    onDismiss: () -> Unit,
    onSelectMember: (String) -> Unit,
    onSelectReceipt: (String) -> Unit,
) {
    val hero = HeroTheme.colors
    val analytics = remember(state, summary) {
        MemberBreakdownCalculator.calculateGroupAnalytics(state, summary)
    }
    val maxBarMinor = remember(analytics) {
        analytics.memberStats.maxOfOrNull { maxOf(it.consumedMinor, it.paidMinor) }?.coerceAtLeast(1L) ?: 1L
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = hero.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Итоги компании",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = hero.foreground,
                    )
                    Text(
                        text = state.name.ifBlank { "Наша компания" },
                        style = MaterialTheme.typography.bodySmall,
                        color = hero.foregroundMuted,
                    )
                }
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            }

            // Главная цифра бюджета + 3 KPI-плитки
            HeroCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "ОБЩИЙ БЮДЖЕТ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                            color = hero.foregroundMuted,
                        )
                        RollingMoneyText(
                            minor = analytics.totalBudgetMinor,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = hero.foreground,
                        )
                    }
                    HorizontalDivider(color = hero.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Чеков", style = MaterialTheme.typography.labelSmall, color = hero.foregroundMuted)
                            Text(
                                text = analytics.receiptsCount.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Средний на чел.", style = MaterialTheme.typography.labelSmall, color = hero.foregroundMuted)
                            FormattedMoneyText(
                                minor = analytics.averagePerMemberMinor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Макс. чек", style = MaterialTheme.typography.labelSmall, color = hero.foregroundMuted)
                            FormattedMoneyText(
                                minor = analytics.largestReceipt?.totalMinor ?: 0L,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                            )
                        }
                    }
                }
            }

            // Разбивка бюджета по категориям (100% офлайн авто-категоризация)
            if (analytics.categoryStats.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "По категориям",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = hero.foregroundMuted,
                    )
                    HeroCard(contentPadding = PaddingValues(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            analytics.categoryStats.forEach { catStat ->
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(text = catStat.category.emoji, fontSize = 16.sp)
                                            Text(
                                                text = catStat.category.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = hero.foreground,
                                            )
                                            Text(
                                                text = "${catStat.percent}%",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = hero.foregroundMuted,
                                            )
                                        }
                                        FormattedMoneyText(
                                            minor = catStat.totalMinor,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = hero.foreground,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(hero.content2),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth((catStat.percent / 100f).coerceIn(0.04f, 1f))
                                                .height(6.dp)
                                                .clip(CircleShape)
                                                .background(hero.primary),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Сравнение участников (Наел vs Оплатил)
            if (analytics.memberStats.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "По участникам (нажмите для расшифровки)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = hero.foregroundMuted,
                    )
                    HeroCard(contentPadding = PaddingValues(0.dp)) {
                        analytics.memberStats.forEachIndexed { idx, stat ->
                            val isMe = stat.member.memberId == myMemberId
                            val consumedFrac = (stat.consumedMinor.toFloat() / maxBarMinor.toFloat()).coerceIn(0f, 1f)
                            val paidFrac = (stat.paidMinor.toFloat() / maxBarMinor.toFloat()).coerceIn(0f, 1f)
                            Surface(
                                color = androidx.compose.ui.graphics.Color.Transparent,
                                onClick = { onSelectMember(stat.member.memberId) },
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            MemberAvatar(
                                                name = stat.member.displayName,
                                                colorHex = stat.member.avatarColorHex,
                                                size = 32.dp,
                                                memberId = stat.member.memberId,
                                                previewOnClick = true,
                                            )
                                            Text(
                                                text = if (isMe) "${stat.member.displayName} (вы)" else stat.member.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = hero.foreground,
                                            )
                                        }
                                        FormattedMoneyText(
                                            minor = stat.netMinor,
                                            withSign = stat.netMinor != 0L,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                stat.netMinor > 0L -> hero.success
                                                stat.netMinor < 0L -> hero.danger
                                                else -> hero.foregroundMuted
                                            },
                                        )
                                    }
                                    // Две аккуратные полоски: Наел и Оплатил
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Наел: ${MoneyMath.formatRubles(stat.consumedMinor)}", style = MaterialTheme.typography.labelSmall, color = hero.foregroundMuted)
                                            Text("Оплатил: ${MoneyMath.formatRubles(stat.paidMinor)}", style = MaterialTheme.typography.labelSmall, color = hero.foregroundMuted)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(CircleShape)
                                                .background(hero.content2),
                                        ) {
                                            if (consumedFrac > 0f) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(consumedFrac)
                                                        .height(6.dp)
                                                        .clip(CircleShape)
                                                        .background(hero.primary),
                                                )
                                            }
                                        }
                                        if (paidFrac > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(hero.content2),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(paidFrac)
                                                        .height(4.dp)
                                                        .clip(CircleShape)
                                                        .background(hero.success),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (idx < analytics.memberStats.lastIndex) {
                                HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
            }

            // Крупнейшие чеки
            if (analytics.topReceipts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Крупнейшие чеки",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = hero.foregroundMuted,
                    )
                    HeroCard(contentPadding = PaddingValues(0.dp)) {
                        analytics.topReceipts.forEachIndexed { idx, r ->
                            val payer = state.members[r.paidByMemberId]?.displayName ?: "Участник"
                            Surface(
                                color = androidx.compose.ui.graphics.Color.Transparent,
                                onClick = {
                                    onDismiss()
                                    onSelectReceipt(r.receiptId)
                                },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = r.merchantName.ifBlank { "Чек" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = hero.foreground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Оплатил $payer",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = hero.foregroundMuted,
                                        )
                                    }
                                    FormattedMoneyText(
                                        minor = r.totalMinor,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = hero.foreground,
                                    )
                                }
                            }
                            if (idx < analytics.topReceipts.lastIndex) {
                                HorizontalDivider(color = hero.divider, modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
