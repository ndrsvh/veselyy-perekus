package com.razdeli.domain.balance

import com.razdeli.domain.crdt.AdjustmentKind
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.Hlc
import com.razdeli.domain.crdt.MemberState
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.ReceiptState
import com.razdeli.domain.ocr.ReceiptReconciler
import com.razdeli.domain.ocr.ReconciliationSuggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartAlgorithmsTest {

    @Test
    fun `optimal settlement solver beats greedy by partitioning disjoint zero-sum subsets`() {
        // Классический случай, где жадный даёт 5 переводов, а точный Subset-Sum DP — 4:
        // Подгруппа A: {-2000, +2000} (1 перевод)
        // Подгруппа B: {-1000, -3000, +1500, +2500} (3 перевода)
        val balances = mapOf(
            "d1" to -1_000L,
            "d2" to -2_000L,
            "d3" to -3_000L,
            "c1" to +1_500L,
            "c2" to +2_000L,
            "c3" to +2_500L,
        )

        val greedy = OptimalSettlementSolver.solveGreedy(balances)
        val optimal = OptimalSettlementSolver.solve(balances)

        assertTrue("Expected optimal (${optimal.size}) < greedy (${greedy.size})", optimal.size < greedy.size)
        assertEquals(4, optimal.size)

        // Инвариант: после применения переводов все балансы строго 0
        val after = balances.toMutableMap()
        for (t in optimal) {
            after[t.fromMemberId] = after.getValue(t.fromMemberId) + t.amountMinor
            after[t.toMemberId] = after.getValue(t.toMemberId) - t.amountMinor
        }
        assertTrue(after.values.all { it == 0L })
    }

    @Test
    fun `habit predictor learns personal preferences and shared dishes from history`() {
        val m1 = MemberState("m1", "Андрей", "#1")
        val m2 = MemberState("m2", "Саша", "#2")
        val m3 = MemberState("m3", "Катя", "#3")

        val past1 = ReceiptState(
            receiptId = "r1",
            paidByMemberId = "m1",
            merchantName = "Бар",
            purchasedAtMs = 1000L,
            items = listOf(
                ReceiptItemData("i1", "Кола без сахара 0.5 л", totalMinor = 15_000L),
                ReceiptItemData("i2", "Пицца Пепперони", totalMinor = 89_000L),
            ),
            adjustments = emptyList(),
            sharesByItemId = mapOf(
                "i1" to mapOf("m2" to 1),
                "i2" to mapOf("m1" to 1, "m2" to 1, "m3" to 1),
            ),
            updatedAt = Hlc(1000L, 0, "m1"),
        )

        val target = ReceiptState(
            receiptId = "r2",
            paidByMemberId = "m1",
            merchantName = "Rostic's",
            purchasedAtMs = 2000L,
            items = listOf(
                ReceiptItemData("t1", "Эвервесс Кола без сахара 0,5 л", totalMinor = 14_700L),
                ReceiptItemData("t2", "Пицца Пепперони большая", totalMinor = 99_000L),
            ),
            adjustments = emptyList(),
            sharesByItemId = emptyMap(),
            updatedAt = Hlc(2000L, 0, "m1"),
        )

        val state = GroupState(
            groupId = "g1",
            name = "Друзья",
            currency = "RUB",
            members = mapOf("m1" to m1, "m2" to m2, "m3" to m3),
            receipts = mapOf("r1" to past1, "r2" to target),
            settlements = emptyMap(),
            knownEventIds = emptySet(),
        )

        val preds = HabitPredictor.predictForReceipt(state, target)
        assertEquals(2, preds.size)

        val colaPred = preds.first { it.itemId == "t1" }
        assertEquals(setOf("m2"), colaPred.suggestedMemberIds)

        val pizzaPred = preds.first { it.itemId == "t2" }
        assertTrue(pizzaPred.isSharedForAll)
        assertEquals(setOf("m1", "m2", "m3"), pizzaPred.suggestedMemberIds)
    }

    @Test
    fun `receipt reconciler diagnoses glued digits, missed multiplier, and 10 percent service fee`() {
        val gluedItems = listOf(
            ReceiptItemData("a", "Стрипсы", totalMinor = 28_300L),
            ReceiptItemData("b", "Чай Липтон", totalMinor = 1_616_300L), // 16163 вместо 163
        )
        val gluedDiag = ReceiptReconciler.diagnose(gluedItems, emptyList(), expectedTotalMinor = 44_600L)
        assertTrue(gluedDiag is ReconciliationSuggestion.FixItemPrice)
        assertEquals(16_300L, (gluedDiag as ReconciliationSuggestion.FixItemPrice).newTotalMinor)

        val multItems = listOf(
            ReceiptItemData("a", "Кола", totalMinor = 15_000L),
            ReceiptItemData("b", "Соус", totalMinor = 5_900L),
        )
        val multDiag = ReceiptReconciler.diagnose(multItems, emptyList(), expectedTotalMinor = 35_900L)
        assertTrue(multDiag is ReconciliationSuggestion.FixItemPrice)
        assertEquals(30_000L, (multDiag as ReconciliationSuggestion.FixItemPrice).newTotalMinor)

        val feeItems = listOf(
            ReceiptItemData("a", "Хинкали", totalMinor = 100_000L),
            ReceiptItemData("b", "Хачапури", totalMinor = 50_000L),
        )
        val feeDiag = ReceiptReconciler.diagnose(feeItems, emptyList(), expectedTotalMinor = 165_000L)
        assertTrue(feeDiag is ReconciliationSuggestion.ApplyAdjustment)
        val fee = feeDiag as ReconciliationSuggestion.ApplyAdjustment
        assertEquals(AdjustmentKind.SERVICE_FEE, fee.kind)
        assertEquals(15_000L, fee.amountMinor)
    }
}
