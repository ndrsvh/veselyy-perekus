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
    /** Для позиций с количеством > 1 шт: сколько штук ещё не разобрано (если > 0). */
    val remainingUnitsByItemId: Map<String, Int> = emptyMap(),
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

    private const val UNASSIGNED_BUCKET_KEY = "__razdeli_unassigned_units__"

    fun calculateReceiptBreakdown(receipt: ReceiptState): ReceiptBreakdown {
        val consumed = LinkedHashMap<String, Long>()
        val itemSharesMinor = LinkedHashMap<String, Map<String, Long>>()
        val unassigned = mutableListOf<String>()
        val remainingUnits = LinkedHashMap<String, Int>()

        for (item in receipt.items) {
            val weights = receipt.sharesByItemId[item.itemId]
                .orEmpty()
                .filterValues { it > 0 }
                .mapValues { it.value.toLong() }

            val discreteUnits = item.discreteUnits
            val claimedUnits = weights.values.sum()

            if (weights.isEmpty()) {
                unassigned += item.itemId
                if (discreteUnits > 1) {
                    remainingUnits[item.itemId] = discreteUnits
                }
                itemSharesMinor[item.itemId] = emptyMap()
                continue
            }

            val split: Map<String, Long> = if (discreteUnits > 1 && claimedUnits < discreteUnits) {
                val left = (discreteUnits - claimedUnits).toInt()
                remainingUnits[item.itemId] = left
                unassigned += item.itemId

                val weightedWithRemainder = LinkedHashMap<String, Long>(weights.size + 1)
                weightedWithRemainder.putAll(weights)
                weightedWithRemainder[UNASSIGNED_BUCKET_KEY] = left.toLong()
                MoneyMath.splitByWeights(
                    totalMinor = item.totalMinor,
                    weights = weightedWithRemainder,
                    salt = "${receipt.receiptId}:${item.itemId}",
                ).filterKeys { it != UNASSIGNED_BUCKET_KEY }
            } else {
                MoneyMath.splitByWeights(
                    totalMinor = item.totalMinor,
                    weights = weights,
                    salt = "${receipt.receiptId}:${item.itemId}",
                )
            }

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
            remainingUnitsByItemId = remainingUnits,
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

    fun minimizeTransfers(balances: Map<String, Long>): List<TransferSuggestion> =
        OptimalSettlementSolver.solve(balances)
}
