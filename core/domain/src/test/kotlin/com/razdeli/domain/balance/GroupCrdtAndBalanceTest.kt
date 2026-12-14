package com.razdeli.domain.balance

import com.razdeli.domain.crdt.AdjustmentKind
import com.razdeli.domain.crdt.EventPayload
import com.razdeli.domain.crdt.GroupEvent
import com.razdeli.domain.crdt.GroupStateReducer
import com.razdeli.domain.crdt.Hlc
import com.razdeli.domain.crdt.HlcClock
import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.SplitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GroupCrdtAndBalanceTest {

    private val groupId = "group-friday"

    @Test
    fun `crdt merge is commutative associative and idempotent with zero-sum balances`() {
        val clockA = HlcClock("andrey")
        val clockD = HlcClock("dima")
        val clockK = HlcClock("katya")

        val events = listOf(
            GroupEvent.createUnsigned(groupId, "andrey", clockA.tick(1000), EventPayload.GroupCreated("Пятница")),
            GroupEvent.createUnsigned(groupId, "andrey", clockA.tick(1001), EventPayload.MemberUpserted("andrey", "Андрей", "#2563EB")),
            GroupEvent.createUnsigned(groupId, "dima", clockD.tick(1002), EventPayload.MemberUpserted("dima", "Дима", "#EA580C")),
            GroupEvent.createUnsigned(groupId, "katya", clockK.tick(1003), EventPayload.MemberUpserted("katya", "Катя", "#0D9488")),
            GroupEvent.createUnsigned(
                groupId,
                "andrey",
                clockA.tick(2000),
                EventPayload.ReceiptUpserted(
                    receiptId = "r1",
                    paidByMemberId = "andrey",
                    merchantName = "Пицца",
                    purchasedAtMs = 2000,
                    items = listOf(
                        ReceiptItemData("i1", "Пицца", 1000, 100_000),
                        ReceiptItemData("i2", "Бургер", 1000, 60_000),
                    ),
                    adjustments = listOf(
                        ReceiptAdjustmentData("a1", AdjustmentKind.TIP, "Чаевые", 16_000, SplitMode.PROPORTIONAL),
                        ReceiptAdjustmentData("a2", AdjustmentKind.DELIVERY, "Доставка", 9_000, SplitMode.EQUAL),
                    ),
                ),
            ),
            // Одновременная разметка разными друзьями
            GroupEvent.createUnsigned(groupId, "andrey", clockA.tick(2100), EventPayload.ItemShareSet("r1", "i1", "andrey", 1)),
            GroupEvent.createUnsigned(groupId, "dima", clockD.tick(2100), EventPayload.ItemShareSet("r1", "i1", "dima", 1)),
            GroupEvent.createUnsigned(groupId, "katya", clockK.tick(2100), EventPayload.ItemShareSet("r1", "i1", "katya", 1)),
            GroupEvent.createUnsigned(groupId, "dima", clockD.tick(2105), EventPayload.ItemShareSet("r1", "i2", "dima", 1)),
            // Катя по ошибке отметила бургер, а потом сняла отметку
            GroupEvent.createUnsigned(groupId, "katya", clockK.tick(2102), EventPayload.ItemShareSet("r1", "i2", "katya", 1)),
            GroupEvent.createUnsigned(groupId, "katya", clockK.tick(2200), EventPayload.ItemShareSet("r1", "i2", "katya", 0)),
        )

        val baselineState = GroupStateReducer.reduce(groupId, events)
        val baselineSummary = BalanceCalculator.calculateGroupBalances(baselineState)

        // Инвариант: сумма балансов строго равна 0
        assertEquals(0L, baselineSummary.memberBalancesMinor.values.sum())
        assertTrue(baselineSummary.receiptBreakdowns.getValue("r1").isFullyAssigned)
        assertEquals(185_000L, baselineSummary.receiptBreakdowns.getValue("r1").accountedTotalMinor)
        // Дима съел больше всех (треть пиццы + бургер + доля чаевых и доставки) -> его очередь платить
        assertEquals("dima", baselineSummary.suggestedPayerId)

        // Проверка фильтра присутствующих (если Димы сегодня нет)
        val withoutDima = BalanceCalculator.calculateGroupBalances(
            baselineState,
            presentMemberIds = setOf("andrey", "katya"),
        )
        assertEquals("katya", withoutDima.suggestedPayerId)

        // Перемешиваем 10 раз и добавляем дубликаты — результат обязан совпасть 1-в-1
        val rng = Random(42)
        repeat(10) {
            val shuffledWithDupes = (events + events.take(4)).shuffled(rng)
            val state = GroupStateReducer.reduce(groupId, shuffledWithDupes)
            val summary = BalanceCalculator.calculateGroupBalances(state)
            assertEquals(baselineState, state)
            assertEquals(baselineSummary, summary)
        }
    }

    @Test
    fun `applying minimal transfers settles every member balance to exact zero`() {
        val c = HlcClock("node")
        val events = mutableListOf(
            GroupEvent.createUnsigned(groupId, "a", c.tick(10), EventPayload.MemberUpserted("a", "А", "#111")),
            GroupEvent.createUnsigned(groupId, "b", c.tick(11), EventPayload.MemberUpserted("b", "Б", "#222")),
            GroupEvent.createUnsigned(groupId, "c", c.tick(12), EventPayload.MemberUpserted("c", "В", "#333")),
            GroupEvent.createUnsigned(groupId, "d", c.tick(13), EventPayload.MemberUpserted("d", "Г", "#444")),
            GroupEvent.createUnsigned(
                groupId,
                "a",
                c.tick(20),
                EventPayload.ReceiptUpserted(
                    receiptId = "r1",
                    paidByMemberId = "a",
                    merchantName = "Ужин",
                    purchasedAtMs = 20,
                    items = listOf(ReceiptItemData("i1", "Сет", 1000, 100_000)),
                ),
            ),
            GroupEvent.createUnsigned(groupId, "a", c.tick(21), EventPayload.ItemShareSet("r1", "i1", "a", 1)),
            GroupEvent.createUnsigned(groupId, "b", c.tick(22), EventPayload.ItemShareSet("r1", "i1", "b", 1)),
            GroupEvent.createUnsigned(groupId, "c", c.tick(23), EventPayload.ItemShareSet("r1", "i1", "c", 1)),
            GroupEvent.createUnsigned(
                groupId,
                "b",
                c.tick(30),
                EventPayload.ReceiptUpserted(
                    receiptId = "r2",
                    paidByMemberId = "b",
                    merchantName = "Такси",
                    purchasedAtMs = 30,
                    items = listOf(ReceiptItemData("i2", "Поездка", 1000, 45_000)),
                ),
            ),
            GroupEvent.createUnsigned(groupId, "d", c.tick(31), EventPayload.ItemShareSet("r2", "i2", "d", 1)),
        )

        val before = BalanceCalculator.calculateGroupBalances(GroupStateReducer.reduce(groupId, events))
        assertEquals(0L, before.memberBalancesMinor.values.sum())
        assertTrue(before.minimalTransfers.size <= 3)

        before.minimalTransfers.forEachIndexed { idx, t ->
            events += GroupEvent.createUnsigned(
                groupId,
                t.fromMemberId,
                c.tick(100L + idx),
                EventPayload.SettlementRecorded(
                    settlementId = "s$idx",
                    fromMemberId = t.fromMemberId,
                    toMemberId = t.toMemberId,
                    amountMinor = t.amountMinor,
                    settledAtMs = 100L + idx,
                ),
            )
        }

        val after = BalanceCalculator.calculateGroupBalances(GroupStateReducer.reduce(groupId, events))
        assertTrue(after.memberBalancesMinor.values.all { it == 0L })
        assertTrue(after.minimalTransfers.isEmpty())
    }

    @Test
    fun `deleted receipt is excluded from state and balances`() {
        val events = listOf(
            GroupEvent.createUnsigned(groupId, "a", Hlc(10, 0, "a"), EventPayload.MemberUpserted("a", "А", "#111")),
            GroupEvent.createUnsigned(groupId, "b", Hlc(11, 0, "b"), EventPayload.MemberUpserted("b", "Б", "#222")),
            GroupEvent.createUnsigned(
                groupId,
                "a",
                Hlc(20, 0, "a"),
                EventPayload.ReceiptUpserted(
                    receiptId = "r-del",
                    paidByMemberId = "a",
                    merchantName = "Ошибка",
                    purchasedAtMs = 20,
                    items = listOf(ReceiptItemData("i1", "Товар", 1000, 50_000)),
                ),
            ),
            GroupEvent.createUnsigned(groupId, "b", Hlc(21, 0, "b"), EventPayload.ItemShareSet("r-del", "i1", "b", 1)),
            GroupEvent.createUnsigned(groupId, "a", Hlc(30, 0, "a"), EventPayload.ReceiptDeleted("r-del")),
        )

        val state = GroupStateReducer.reduce(groupId, events)
        assertFalse(state.receipts.containsKey("r-del"))
        val summary = BalanceCalculator.calculateGroupBalances(state)
        assertEquals(0L, summary.memberBalancesMinor["a"])
        assertEquals(0L, summary.memberBalancesMinor["b"])
    }
}
