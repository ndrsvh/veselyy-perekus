package com.razdeli.domain.balance

import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.ReceiptState
import com.razdeli.domain.crdt.SplitMode
import com.razdeli.domain.money.MoneyMath

data class ReceiptBreakdown(
    val receiptId: String,
    val totalMinor: Long,
    val accountedTotalMinor: Long,
    val unassignedItemIds: List<String>,
    val itemSharesMinor: Map<String, Map<String, Long>>,
    val memberConsumedMinor: Map<String, Long>,
) {
    val isFullyAssigned: Boolean get() = unassignedItemIds.isEmpty()
}

data class TransferSuggestion(
    val fromMemberId: String,
    val toMemberId: String,
    val amountMinor: Long,
)

data class BalanceSummary(
    val memberBalancesMinor: Map<String, Long>,
    val suggestedPayerId: String?,
    val minimalTransfers: List<TransferSuggestion>,
    val receiptBreakdowns: Map<String, ReceiptBreakdown>,
)

object BalanceCalculator {

    fun calculateReceiptBreakdown(receipt: ReceiptState): ReceiptBreakdown {
        val consumed = LinkedHashMap<String, Long>()
        val itemSharesMinor = LinkedHashMap<String, Map<String, Long>>()
        val unassigned = mutableListOf<String>()

        for (item in receipt.items) {
            val weights = receipt.sharesByItemId[item.itemId]
                .orEmpty()
                .filterValues { it > 0 }
                .mapValues { it.value.toLong() }

            if (weights.isEmpty()) {
                unassigned += item.itemId
                itemSharesMinor[item.itemId] = emptyMap()
                continue
            }

            val split = MoneyMath.splitByWeights(
                totalMinor = item.totalMinor,
                weights = weights,
                salt = "${receipt.receiptId}:${item.itemId}",
            )
            itemSharesMinor[item.itemId] = split
            for ((memberId, minor) in split) {
                consumed[memberId] = (consumed[memberId] ?: 0L) + minor
            }
        }

        val participants = consumed.filterValues { it > 0L }.keys
        if (participants.isNotEmpty()) {
            for (adj in receipt.adjustments) {
                val adjWeights = when (adj.splitMode) {
                    SplitMode.EQUAL -> participants.associateWith { 1L }
                    SplitMode.PROPORTIONAL -> participants.associateWith { consumed[it] ?: 0L }
                }
                val split = MoneyMath.splitByWeights(
                    totalMinor = adj.amountMinor,
                    weights = adjWeights,
                    salt = "${receipt.receiptId}:adj:${adj.adjustmentId}",
                )
                for ((memberId, minor) in split) {
                    consumed[memberId] = (consumed[memberId] ?: 0L) + minor
                }
            }
        }

        val accountedTotal = consumed.values.sum()
        return ReceiptBreakdown(
            receiptId = receipt.receiptId,
            totalMinor = receipt.totalMinor,
            accountedTotalMinor = accountedTotal,
            unassignedItemIds = unassigned,
            itemSharesMinor = itemSharesMinor,
            memberConsumedMinor = consumed,
        )
    }

    /**
     * Считает чистые балансы всех участников группы, минимальный граф переводов
     * и подсказку «чья сегодня очередь платить» среди [presentMemberIds] (если пусто — среди всех).
     *
     * Инвариант: сумма всех балансов строго равна 0.
     */
    fun calculateGroupBalances(
        state: GroupState,
        presentMemberIds: Set<String> = emptySet(),
    ): BalanceSummary {
        val balances = LinkedHashMap<String, Long>()
        for (memberId in state.members.keys) {
            balances[memberId] = 0L
        }

        val breakdowns = LinkedHashMap<String, ReceiptBreakdown>()
        for (receipt in state.receipts.values) {
            val bd = calculateReceiptBreakdown(receipt)
            breakdowns[receipt.receiptId] = bd

            // Учитываем ровно распределённую часть чека, чтобы сохранять нулевую сумму балансов
            if (bd.accountedTotalMinor != 0L) {
                balances[receipt.paidByMemberId] = (balances[receipt.paidByMemberId] ?: 0L) + bd.accountedTotalMinor
                for ((memberId, consumed) in bd.memberConsumedMinor) {
                    balances[memberId] = (balances[memberId] ?: 0L) - consumed
                }
            }
        }

        for (settlement in state.settlements.values) {
            if (settlement.amountMinor <= 0L) continue
            balances[settlement.fromMemberId] = (balances[settlement.fromMemberId] ?: 0L) + settlement.amountMinor
            balances[settlement.toMemberId] = (balances[settlement.toMemberId] ?: 0L) - settlement.amountMinor
        }

        val pool = if (presentMemberIds.isNotEmpty()) {
            balances.keys.filter { it in presentMemberIds }
        } else {
            balances.keys.toList()
        }

        val suggestedPayer = pool.minWithOrNull(
            compareBy<String> { balances[it] ?: 0L }.thenBy { it }
        )

        val transfers = minimizeTransfers(balances)

        return BalanceSummary(
            memberBalancesMinor = balances,
            suggestedPayerId = suggestedPayer,
            minimalTransfers = transfers,
            receiptBreakdowns = breakdowns,
        )
    }

    fun minimizeTransfers(balances: Map<String, Long>): List<TransferSuggestion> {
        data class Entry(val memberId: String, var amount: Long)

        val debtors = balances.entries
            .filter { it.value < 0L }
            .map { Entry(it.key, -it.value) }
            .sortedWith(compareByDescending<Entry> { it.amount }.thenBy { it.memberId })

        val creditors = balances.entries
            .filter { it.value > 0L }
            .map { Entry(it.key, it.value) }
            .sortedWith(compareByDescending<Entry> { it.amount }.thenBy { it.memberId })

        val result = mutableListOf<TransferSuggestion>()
        var i = 0
        var j = 0
        while (i < debtors.size && j < creditors.size) {
            val d = debtors[i]
            val c = creditors[j]
            val amount = minOf(d.amount, c.amount)
            if (amount > 0L) {
                result += TransferSuggestion(
                    fromMemberId = d.memberId,
                    toMemberId = c.memberId,
                    amountMinor = amount,
                )
            }
            d.amount -= amount
            c.amount -= amount
            if (d.amount == 0L) i++
            if (c.amount == 0L) j++
        }
        return result
    }
}
