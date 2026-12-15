package com.razdeli.domain.balance

import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.Hlc
import com.razdeli.domain.crdt.MemberState
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.ReceiptState
import com.razdeli.domain.ocr.HeuristicReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuantitySplitTest {

    private fun testReceipt(
        items: List<ReceiptItemData>,
        shares: Map<String, Map<String, Int>>,
    ) = ReceiptState(
        receiptId = "r1",
        paidByMemberId = "andrey",
        merchantName = "Rostic's",
        purchasedAtMs = 1_700_000_000_000L,
        items = items,
        adjustments = emptyList(),
        sharesByItemId = shares,
        updatedAt = Hlc(1_700_000_000_000L, 0, "andrey"),
    )

    @Test
    fun partialClaimOnMultiUnitItemChargesOnlyClaimedUnits() {
        // 2 соуса по 59 ₽ = 118 ₽; Андрей взял 1 шт, вторая ещё свободна
        val sauce = ReceiptItemData(
            itemId = "sauce",
            name = "Соус Сырный",
            quantityMillis = 2000,
            totalMinor = 11_800L,
        )
        val receipt = testReceipt(
            items = listOf(sauce),
            shares = mapOf("sauce" to mapOf("andrey" to 1)),
        )

        val bd = BalanceCalculator.calculateReceiptBreakdown(receipt)
        assertEquals(5_900L, bd.itemSharesMinor["sauce"]?.get("andrey"))
        assertEquals(5_900L, bd.accountedTotalMinor)
        assertEquals(1, bd.remainingUnitsByItemId["sauce"])
        assertTrue("sauce" in bd.unassignedItemIds)
        assertFalse(bd.isFullyAssigned)

        // Инвариант: сумма балансов группы всегда строго 0
        val group = GroupState(
            groupId = "g1",
            name = "Test",
            currency = "RUB",
            members = mapOf(
                "andrey" to MemberState("andrey", "Андрей", "#111111"),
                "dima" to MemberState("dima", "Дима", "#222222"),
            ),
            receipts = mapOf("r1" to receipt),
            settlements = emptyMap(),
            knownEventIds = emptySet(),
        )
        val summary = BalanceCalculator.calculateGroupBalances(group)
        assertEquals(0L, summary.memberBalancesMinor.values.sum())
    }

    @Test
    fun fullClaimOnMultiUnitItemMatchesExactTotal() {
        val strips = ReceiptItemData(
            itemId = "strips",
            name = "Стрипсы",
            quantityMillis = 2000,
            totalMinor = 28_396L, // 2 * 141.98
        )
        val receipt = testReceipt(
            items = listOf(strips),
            shares = mapOf("strips" to mapOf("andrey" to 1, "dima" to 1)),
        )

        val bd = BalanceCalculator.calculateReceiptBreakdown(receipt)
        assertEquals(14_198L, bd.itemSharesMinor["strips"]?.get("andrey"))
        assertEquals(14_198L, bd.itemSharesMinor["strips"]?.get("dima"))
        assertEquals(28_396L, bd.accountedTotalMinor)
        assertTrue(bd.isFullyAssigned)
        assertTrue(bd.remainingUnitsByItemId.isEmpty())
    }

    @Test
    fun sharedOverClaimOnMultiUnitSplitsEntireAmountProportionally() {
        // 2 пиццы (1200 ₽) ели втроём (каждый отметил 1) -> по 400 ₽
        val pizzas = ReceiptItemData(
            itemId = "p",
            name = "Пицца",
            quantityMillis = 2000,
            totalMinor = 120_000L,
        )
        val receipt = testReceipt(
            items = listOf(pizzas),
            shares = mapOf("p" to mapOf("andrey" to 1, "dima" to 1, "katya" to 1)),
        )

        val bd = BalanceCalculator.calculateReceiptBreakdown(receipt)
        assertEquals(40_000L, bd.itemSharesMinor["p"]?.get("andrey"))
        assertEquals(40_000L, bd.itemSharesMinor["p"]?.get("dima"))
        assertEquals(40_000L, bd.itemSharesMinor["p"]?.get("katya"))
        assertEquals(120_000L, bd.accountedTotalMinor)
        assertTrue(bd.isFullyAssigned)
    }

    @Test
    fun parserExtractsQuantityEvenWhenAsteriskDroppedByOcr() {
        val parsed = HeuristicReceiptParser.parseLines(
            listOf(
                "* КАССОВЫЙ ЧЕК * ПРИХОД *",
                "3 шт ОРИГ Стрипсы кур фил НДС 10% 2*141.98 =283.96",
                "Станд Картофель фри НДС 22% 2 91.02 =182.04",
                "Соус Сырный НДС 22% 2* 59.00 =118.00",
                "ИТОГ 584.00",
            )
        )
        assertEquals(3, parsed.items.size)
        assertEquals(2000, parsed.items[0].quantityMillis)
        assertEquals(28_396L, parsed.items[0].totalMinor)
        assertEquals(2000, parsed.items[1].quantityMillis)
        assertEquals(18_204L, parsed.items[1].totalMinor)
        assertEquals(2000, parsed.items[2].quantityMillis)
        assertEquals(11_800L, parsed.items[2].totalMinor)
    }
}
