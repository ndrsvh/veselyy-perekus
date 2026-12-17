package com.razdeli.domain.balance

import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.MemberState
import com.razdeli.domain.crdt.ReceiptState

data class MemberPaidEntry(
    val receiptId: String,
    val merchantName: String,
    val accountedMinor: Long,
    val totalReceiptMinor: Long,
    val purchasedAtMs: Long,
)

data class MemberConsumedEntry(
    val receiptId: String,
    val merchantName: String,
    val shareMinor: Long,
    val itemNames: List<String>,
    val purchasedAtMs: Long,
)

data class MemberSettlementEntry(
    val settlementId: String,
    val counterpartyMemberId: String,
    val isOutgoing: Boolean,
    val amountMinor: Long,
    val settledAtMs: Long,
)

data class MemberBalanceBreakdown(
    val memberId: String,
    val totalPaidMinor: Long,
    val totalConsumedMinor: Long,
    val totalSentSettlementsMinor: Long,
    val totalReceivedSettlementsMinor: Long,
    val netBalanceMinor: Long,
    val paidReceipts: List<MemberPaidEntry>,
    val consumedReceipts: List<MemberConsumedEntry>,
    val settlements: List<MemberSettlementEntry>,
)

data class MemberSpendingStat(
    val member: MemberState,
    val paidMinor: Long,
    val consumedMinor: Long,
    val netMinor: Long,
)

data class DuplicateMemberPair(
    val sourceMember: MemberState,
    val targetMember: MemberState,
)

data class GroupAnalyticsSummary(
    val totalBudgetMinor: Long,
    val receiptsCount: Int,
    val averagePerMemberMinor: Long,
    val largestReceipt: ReceiptState?,
    val memberStats: List<MemberSpendingStat>,
    val topReceipts: List<ReceiptState>,
    val duplicateCandidates: List<DuplicateMemberPair>,
    val categoryStats: List<CategorySpendingStat> = emptyList(),
)

/**
 * Прозрачная детализация «Откуда взялась сумма» по любому участнику + сводная аналитика комнаты
 * и детектор дублей участников (например, ручная карточка + зашедший по ссылке друг).
 */
object MemberBreakdownCalculator {

    fun calculateMemberBreakdown(
        state: GroupState,
        summary: BalanceSummary,
        memberId: String,
    ): MemberBalanceBreakdown {
        val paidEntries = mutableListOf<MemberPaidEntry>()
        val consumedEntries = mutableListOf<MemberConsumedEntry>()

        var totalPaid = 0L
        var totalConsumed = 0L

        val sortedReceipts = state.receipts.values.sortedByDescending { it.purchasedAtMs }
        for (receipt in sortedReceipts) {
            val bd = summary.receiptBreakdowns[receipt.receiptId]
                ?: BalanceCalculator.calculateReceiptBreakdown(receipt)

            if (receipt.paidByMemberId == memberId && bd.accountedTotalMinor != 0L) {
                totalPaid += bd.accountedTotalMinor
                paidEntries += MemberPaidEntry(
                    receiptId = receipt.receiptId,
                    merchantName = receipt.merchantName.ifBlank { "Чек" },
                    accountedMinor = bd.accountedTotalMinor,
                    totalReceiptMinor = receipt.totalMinor,
                    purchasedAtMs = receipt.purchasedAtMs,
                )
            }

            val share = bd.memberConsumedMinor[memberId] ?: 0L
            if (share != 0L) {
                totalConsumed += share
                val itemsForMember = receipt.items.mapNotNull { item ->
                    val myMinor = bd.itemSharesMinor[item.itemId]?.get(memberId) ?: 0L
                    if (myMinor > 0L) item.name else null
                }
                consumedEntries += MemberConsumedEntry(
                    receiptId = receipt.receiptId,
                    merchantName = receipt.merchantName.ifBlank { "Чек" },
                    shareMinor = share,
                    itemNames = itemsForMember,
                    purchasedAtMs = receipt.purchasedAtMs,
                )
            }
        }

        val settlementEntries = mutableListOf<MemberSettlementEntry>()
        var totalSent = 0L
        var totalReceived = 0L

        for (s in state.settlements.values.sortedByDescending { it.settledAtMs }) {
            if (s.amountMinor <= 0L) continue
            if (s.fromMemberId == memberId) {
                totalSent += s.amountMinor
                settlementEntries += MemberSettlementEntry(
                    settlementId = s.settlementId,
                    counterpartyMemberId = s.toMemberId,
                    isOutgoing = true,
                    amountMinor = s.amountMinor,
                    settledAtMs = s.settledAtMs,
                )
            } else if (s.toMemberId == memberId) {
                totalReceived += s.amountMinor
                settlementEntries += MemberSettlementEntry(
                    settlementId = s.settlementId,
                    counterpartyMemberId = s.fromMemberId,
                    isOutgoing = false,
                    amountMinor = s.amountMinor,
                    settledAtMs = s.settledAtMs,
                )
            }
        }

        val net = totalPaid - totalConsumed + totalSent - totalReceived
        return MemberBalanceBreakdown(
            memberId = memberId,
            totalPaidMinor = totalPaid,
            totalConsumedMinor = totalConsumed,
            totalSentSettlementsMinor = totalSent,
            totalReceivedSettlementsMinor = totalReceived,
            netBalanceMinor = net,
            paidReceipts = paidEntries,
            consumedReceipts = consumedEntries,
            settlements = settlementEntries,
        )
    }

    fun calculateGroupAnalytics(
        state: GroupState,
        summary: BalanceSummary,
    ): GroupAnalyticsSummary {
        val receipts = state.receipts.values.toList()
        val totalBudget = receipts.sumOf { it.totalMinor }
        val members = state.members.values.toList()
        val avgPerMember = if (members.isNotEmpty()) totalBudget / members.size else 0L

        val stats = members.map { m ->
            val bd = calculateMemberBreakdown(state, summary, m.memberId)
            MemberSpendingStat(
                member = m,
                paidMinor = bd.totalPaidMinor,
                consumedMinor = bd.totalConsumedMinor,
                netMinor = bd.netBalanceMinor,
            )
        }.sortedWith(
            compareByDescending<MemberSpendingStat> { maxOf(it.consumedMinor, it.paidMinor) }
                .thenBy { it.member.displayName.lowercase() }
        )

        val topReceipts = receipts.sortedByDescending { it.totalMinor }.take(5)
        val duplicates = findDuplicateMembers(state)
        val categoryStats = ReceiptCategorizer.summarizeByCategory(receipts)

        return GroupAnalyticsSummary(
            totalBudgetMinor = totalBudget,
            receiptsCount = receipts.size,
            averagePerMemberMinor = avgPerMember,
            largestReceipt = topReceipts.firstOrNull(),
            memberStats = stats,
            topReceipts = topReceipts,
            duplicateCandidates = duplicates,
            categoryStats = categoryStats,
        )
    }

    /**
     * Находит пары участников с одинаковым именем (чаще всего: ручная карточка без publicKeyDer
     * и подключившийся друг с реальным publicKeyDer).
     */
    fun findDuplicateMembers(state: GroupState): List<DuplicateMemberPair> {
        val byNormName = state.members.values
            .groupBy { it.displayName.trim().lowercase() }
            .filterKeys { it.isNotEmpty() }
            .filterValues { it.size >= 2 }

        val pairs = mutableListOf<DuplicateMemberPair>()
        for ((_, group) in byNormName) {
            // Предпочитаем в качестве цели участника с реальным публичным ключом (подключившегося с телефона)
            val ordered = group.sortedWith(
                compareByDescending<MemberState> { it.publicKeyDer.isNotEmpty() }
                    .thenBy { it.memberId }
            )
            val target = ordered.first()
            for (idx in 1 until ordered.size) {
                pairs += DuplicateMemberPair(
                    sourceMember = ordered[idx],
                    targetMember = target,
                )
            }
        }
        return pairs
    }
}
