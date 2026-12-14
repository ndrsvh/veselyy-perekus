package com.razdeli.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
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
    groupState: GroupState?,
    balanceSummary: BalanceSummary?,
    initialRoundTo10: Boolean = false,
    onBack: () -> Unit,
    onRecordTransfer: (fromId: String, toId: String, amountMinor: Long) -> Unit,
    onCopyToast: (String) -> Unit = {},
) {
    val hero = HeroTheme.colors
    val context = LocalContext.current
    val state = groupState ?: return
    val summary = balanceSummary ?: return
    val transfers = summary.minimalTransfers
    val settlements = state.settlements.values.sortedByDescending { it.settledAtMs }
    var roundTo10 by remember(initialRoundTo10) { mutableStateOf(initialRoundTo10) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(hero.background)
            .navigationBarsPadding(),
    ) {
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
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                        tint = hero.foreground,
                    )
                }
            },
            actions = {
                if (transfers.isNotEmpty()) {
                    HeroIconButton(
                        icon = Icons.Rounded.Share,
                        contentDescription = "Поделиться в чат",
                        onClick = {
                            val text = ShareSummaryFormatter.formatSettlementSummary(state, summary, roundTo10)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Поделиться итогами"))
                        },
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.FLAT,
                        size = 36.dp,
                        iconSize = 18.dp,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = hero.background,
            ),
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Точный алгоритм свёл все долги к минимальному числу переводов.",
                        style = MaterialTheme.typography.bodySmall,
                        color = hero.foregroundMuted,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    if (transfers.isNotEmpty()) {
                        HeroTabs(
                            tabs = listOf("До копеек", "Округлить до 10 ₽"),
                            selectedIndex = if (roundTo10) 1 else 0,
                            onSelect = { roundTo10 = it == 1 },
                        )
                    }
                }
            }

            if (transfers.isEmpty()) {
                item {
                    HeroCard(contentPadding = PaddingValues(28.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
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
                item {
                    HeroCard(contentPadding = PaddingValues(0.dp)) {
                        transfers.forEachIndexed { idx, transfer ->
                            val from = state.members[transfer.fromMemberId]
                            val to = state.members[transfer.toMemberId]
                            val fromName = from?.displayName ?: "Участник"
                            val toName = to?.displayName ?: "Участник"
                            val displayAmount = if (roundTo10) {
                                ShareSummaryFormatter.roundMinorTo10Rubles(transfer.amountMinor)
                            } else {
                                transfer.amountMinor
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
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
                                        MemberAvatar(fromName, from?.avatarColorHex ?: "#F31260", size = 34.dp, memberId = from?.memberId)
                                        Text(fromName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
                                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = hero.foregroundMuted, modifier = Modifier.size(16.dp))
                                        MemberAvatar(toName, to?.avatarColorHex ?: "#17C964", size = 34.dp, memberId = to?.memberId)
                                        Text(toName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
                                    }
                                    FormattedMoneyText(
                                        minor = displayAmount,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = hero.foreground,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HeroButton(
                                        onClick = { onRecordTransfer(transfer.fromMemberId, transfer.toMemberId, displayAmount) },
                                        color = HeroColor.PRIMARY,
                                        variant = HeroButtonVariant.FLAT,
                                        height = 40.dp,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Отметить перевод", style = MaterialTheme.typography.labelLarge)
                                    }
                                    HeroIconButton(
                                        icon = Icons.Rounded.ContentCopy,
                                        contentDescription = "Скопировать перевод",
                                        onClick = {
                                            val text = "$fromName -> $toName: ${MoneyMath.formatRubles(displayAmount)}"
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Перевод", text))
                                            onCopyToast("Скопировали перевод")
                                        },
                                        size = 40.dp,
                                        iconSize = 18.dp,
                                    )
                                }
                            }

                            if (idx < transfers.lastIndex) {
                                HorizontalDivider(color = hero.divider)
                            }
                        }
                    }
                }
            }

            if (settlements.isNotEmpty()) {
                item {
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
}
