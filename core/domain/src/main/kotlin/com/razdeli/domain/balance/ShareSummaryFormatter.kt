package com.razdeli.domain.balance

import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.money.MoneyMath

/**
 * Формирует чистое текстовое резюме расчётов для отправки в мессенджер (Telegram / WhatsApp).
 */
object ShareSummaryFormatter {

    fun formatSettlementSummary(
        state: GroupState,
        summary: BalanceSummary,
        roundTo10Rubles: Boolean = false,
    ): String = buildString {
        val groupTitle = state.name.ifBlank { "Весёлый перекус" }
        appendLine("Итоги «$groupTitle»")
        appendLine()

        if (summary.minimalTransfers.isEmpty()) {
            appendLine("Все в расчёте, переводов не требуется.")
            return@buildString
        }

        appendLine("Переводы:")
        for (t in summary.minimalTransfers) {
            val from = state.members[t.fromMemberId]?.displayName ?: "Участник"
            val to = state.members[t.toMemberId]?.displayName ?: "Участник"
            val displayMinor = if (roundTo10Rubles) roundMinorTo10Rubles(t.amountMinor) else t.amountMinor
            appendLine("$from -> $to: ${MoneyMath.formatRubles(displayMinor)}")
        }

        val suggested = summary.suggestedPayerId?.let { state.members[it]?.displayName }
        if (suggested != null) {
            appendLine()
            append("В следующий раз очередь платить: $suggested")
        }
    }.trim()

    fun roundMinorTo10Rubles(amountMinor: Long): Long {
        if (amountMinor <= 0L) return 0L
        val step = 1000L // 10 ₽ = 1000 копеек
        return ((amountMinor + step / 2L) / step) * step
    }
}
