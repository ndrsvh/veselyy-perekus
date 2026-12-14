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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.razdeli.app.ui.components.expressiveListItemShape
import com.razdeli.app.ui.theme.LocalRazdeliColors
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
    val colors = LocalRazdeliColors.current
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val state = groupState ?: return
    val summary = balanceSummary ?: return
    val transfers = summary.minimalTransfers
    val settlements = state.settlements.values.sortedByDescending { it.settledAtMs }
    var roundTo10 by remember(initialRoundTo10) { mutableStateOf(initialRoundTo10) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .navigationBarsPadding(),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = "Взаиморасчёты",
                    style = MaterialTheme.typography.titleLarge,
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
                if (transfers.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            val text = ShareSummaryFormatter.formatSettlementSummary(state, summary, roundTo10)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Поделиться итогами"))
                        },
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Поделиться в чат")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = scheme.surface,
            ),
        )

        LazyColumn(
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Точный алгоритм свёл все долги к минимальному числу переводов.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    if (transfers.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = !roundTo10,
                                onClick = { roundTo10 = false },
                                label = { Text("До копеек") },
                                leadingIcon = if (!roundTo10) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                shape = CircleShape,
                            )
                            FilterChip(
                                selected = roundTo10,
                                onClick = { roundTo10 = true },
                                label = { Text("Округлить до 10 ₽") },
                                leadingIcon = if (roundTo10) {
                                    { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                shape = CircleShape,
                            )
                        }
                    }
                }
            }

            item {
                if (transfers.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = scheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colors.posSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.pos,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Text("Все в расчёте", style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                            Text("Никому ничего переводить не нужно", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        transfers.forEachIndexed { idx, t ->
                            val fromName = state.members[t.fromMemberId]?.displayName ?: t.fromMemberId
                            val toName = state.members[t.toMemberId]?.displayName ?: t.toMemberId
                            val displayMinor = if (roundTo10) {
                                ShareSummaryFormatter.roundMinorTo10Rubles(t.amountMinor)
                            } else {
                                t.amountMinor
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = expressiveListItemShape(idx, transfers.size),
                                color = scheme.surfaceContainerLow,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = "$fromName → $toName",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = scheme.onSurface,
                                        )
                                        FormattedMoneyText(
                                            minor = displayMinor,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.primary,
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        FilledTonalIconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                val rubNum = if (displayMinor % 100L == 0L) {
                                                    (displayMinor / 100L).toString()
                                                } else {
                                                    String.format(Locale.US, "%.2f", displayMinor / 100.0)
                                                }
                                                cm.setPrimaryClip(ClipData.newPlainText("Сумма перевода", rubNum))
                                                onCopyToast("Скопировано ${MoneyMath.formatRubles(displayMinor)}")
                                            },
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать сумму", modifier = Modifier.size(18.dp))
                                        }
                                        Button(
                                            onClick = {
                                                onRecordTransfer(t.fromMemberId, t.toMemberId, t.amountMinor)
                                            },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                            modifier = Modifier.height(38.dp),
                                        ) {
                                            Text("Переведено", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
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
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            val fmt = remember { SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("ru")) }
                            settlements.forEachIndexed { idx, s ->
                                val fromName = state.members[s.fromMemberId]?.displayName ?: s.fromMemberId
                                val toName = state.members[s.toMemberId]?.displayName ?: s.toMemberId
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = expressiveListItemShape(idx, settlements.size),
                                    color = scheme.surfaceContainerLow,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column {
                                            Text("$fromName → $toName", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                                            Text(fmt.format(Date(s.settledAtMs)), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                                        }
                                        FormattedMoneyText(minor = s.amountMinor, fontSize = 15.sp, color = colors.pos)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
