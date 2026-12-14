package com.razdeli.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.theme.LocalRazdeliColors
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.crdt.GroupState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettleScreen(
    groupState: GroupState?,
    balanceSummary: BalanceSummary?,
    onBack: () -> Unit,
    onRecordTransfer: (fromId: String, toId: String, amountMinor: Long) -> Unit,
) {
    val colors = LocalRazdeliColors.current
    val state = groupState ?: return
    val summary = balanceSummary ?: return
    val transfers = summary.minimalTransfers
    val settlements = state.settlements.values.sortedByDescending { it.settledAtMs }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.glassPill)
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.surface2)
                    .border(0.5.dp, colors.hairlineStrong, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBackIosNew,
                    contentDescription = "Назад",
                    tint = colors.text,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = "Взаиморасчёты",
                color = colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

        LazyColumn(
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Text(
                    text = "Обычно достаточно платить по очереди. Если решили обнулить долги, хватит этих переводов.",
                    color = colors.text2,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }

            item {
                if (transfers.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(colors.surface1)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(24.dp))
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.posSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.pos,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Text("Все в расчёте", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Никому ничего переводить не нужно", color = colors.text2, fontSize = 13.5.sp)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(colors.surface1)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(22.dp)),
                    ) {
                        transfers.forEachIndexed { idx, t ->
                            val fromName = state.members[t.fromMemberId]?.displayName ?: t.fromMemberId
                            val toName = state.members[t.toMemberId]?.displayName ?: t.toMemberId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "$fromName → $toName",
                                        color = colors.text,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    FormattedMoneyText(
                                        minor = t.amountMinor,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.text,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .background(colors.ctaBg)
                                        .clickable {
                                            onRecordTransfer(t.fromMemberId, t.toMemberId, t.amountMinor)
                                        }
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Переведено",
                                        color = colors.ctaText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            if (idx < transfers.lastIndex) {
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

            if (settlements.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "История переводов",
                            color = colors.text2,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(colors.surface1)
                                .border(0.5.dp, colors.hairline, RoundedCornerShape(22.dp)),
                        ) {
                            val fmt = SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("ru"))
                            settlements.forEachIndexed { idx, s ->
                                val fromName = state.members[s.fromMemberId]?.displayName ?: s.fromMemberId
                                val toName = state.members[s.toMemberId]?.displayName ?: s.toMemberId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text("$fromName → $toName", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                        Text(fmt.format(Date(s.settledAtMs)), color = colors.text2, fontSize = 12.sp)
                                    }
                                    FormattedMoneyText(minor = s.amountMinor, fontSize = 15.sp, color = colors.pos)
                                }
                                if (idx < settlements.lastIndex) {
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
}
