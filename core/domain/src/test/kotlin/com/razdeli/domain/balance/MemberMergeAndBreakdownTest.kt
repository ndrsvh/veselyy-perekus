package com.razdeli.domain.balance

import com.razdeli.domain.crdt.EventPayload
import com.razdeli.domain.crdt.GroupEvent
import com.razdeli.domain.crdt.GroupStateReducer
import com.razdeli.domain.crdt.Hlc
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.UnsignedGroupEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemberMergeAndBreakdownTest {

    private var tick = 1L
    private fun ev(groupId: String, author: String, payload: EventPayload): GroupEvent {
        val u = UnsignedGroupEvent(groupId, author, Hlc(1_700_000_000_000L + tick++, 0, author), payload)
        return GroupEvent(u.computeEventId(), groupId, author, u.hlc, payload, ByteArray(0))
    }

    @Test
    fun `member breakdown matches BalanceCalculator net balance exactly`() {
        val gid = "g1"
        val events = listOf(
            ev(gid, "alice", EventPayload.GroupCreated("Поездка")),
            ev(gid, "alice", EventPayload.MemberUpserted("alice", "Алиса", "#111111", byteArrayOf(1, 2))),
            ev(gid, "alice", EventPayload.MemberUpserted("bob", "Боб", "#222222", byteArrayOf(3, 4))),
            ev(
                gid,
                "alice",
                EventPayload.ReceiptUpserted(
                    receiptId = "r1",
                    paidByMemberId = "alice",
                    merchantName = "Кафе",
                    purchasedAtMs = 1000L,
                    items = listOf(
                        ReceiptItemData("i1", "Пицца", 1000, 100_000L),
                        ReceiptItemData("i2", "Чай", 1000, 30_000L),
                    ),
                ),
            ),
            ev(gid, "alice", EventPayload.ItemShareSet("r1", "i1", "alice", 1)),
            ev(gid, "bob", EventPayload.ItemShareSet("r1", "i1", "bob", 1)),
            ev(gid, "bob", EventPayload.ItemShareSet("r1", "i2", "bob", 1)),
            ev(gid, "bob", EventPayload.SettlementRecorded("s1", "bob", "alice", 20_000L, "", 2000L)),
        )

        val state = GroupStateReducer.reduce(gid, events)
        val summary = BalanceCalculator.calculateGroupBalances(state)

        val aliceBd = MemberBreakdownCalculator.calculateMemberBreakdown(state, summary, "alice")
        val bobBd = MemberBreakdownCalculator.calculateMemberBreakdown(state, summary, "bob")

        assertEquals(summary.memberBalancesMinor["alice"], aliceBd.netBalanceMinor)
        assertEquals(summary.memberBalancesMinor["bob"], bobBd.netBalanceMinor)
        assertEquals(130_000L, aliceBd.totalPaidMinor)
        assertEquals(50_000L, aliceBd.totalConsumedMinor)
        assertEquals(20_000L, aliceBd.totalReceivedSettlementsMinor)
        assertEquals(60_000L, aliceBd.netBalanceMinor)
        assertEquals(-60_000L, bobBd.netBalanceMinor)
        assertEquals(listOf("Пицца", "Чай"), bobBd.consumedReceipts.single().itemNames)
    }

    @Test
    fun `detects duplicate members and tombstone removes merged duplicate cleanly`() {
        val gid = "g2"
        val events = mutableListOf(
            ev(gid, "alice", EventPayload.GroupCreated("Тусовка")),
            ev(gid, "alice", EventPayload.MemberUpserted("alice", "Алиса", "#111111", byteArrayOf(1))),
            ev(gid, "alice", EventPayload.MemberUpserted("petya_manual", "Петя", "#222222", ByteArray(0))),
            ev(gid, "petya_real", EventPayload.MemberUpserted("petya_real", "петя ", "#333333", byteArrayOf(9))),
            ev(
                gid,
                "alice",
                EventPayload.ReceiptUpserted(
                    receiptId = "r1",
                    paidByMemberId = "petya_manual",
                    merchantName = "Бар",
                    purchasedAtMs = 1000L,
                    items = listOf(ReceiptItemData("i1", "Бургер", 1000, 80_000L)),
                ),
            ),
            ev(gid, "alice", EventPayload.ItemShareSet("r1", "i1", "petya_manual", 1)),
        )

        val beforeState = GroupStateReducer.reduce(gid, events)
        val duplicates = MemberBreakdownCalculator.findDuplicateMembers(beforeState)
        assertEquals(1, duplicates.size)
        assertEquals("petya_manual", duplicates.single().sourceMember.memberId)
        assertEquals("petya_real", duplicates.single().targetMember.memberId)

        // Симулируем слияние petya_manual -> petya_real стандартными CRDT-событиями
        events += ev(
            gid,
            "alice",
            EventPayload.ReceiptUpserted(
                receiptId = "r1",
                paidByMemberId = "petya_real",
                merchantName = "Бар",
                purchasedAtMs = 1000L,
                items = listOf(ReceiptItemData("i1", "Бургер", 1000, 80_000L)),
            ),
        )
        events += ev(gid, "alice", EventPayload.ItemShareSet("r1", "i1", "petya_manual", 0))
        events += ev(gid, "alice", EventPayload.ItemShareSet("r1", "i1", "petya_real", 1))
        events += ev(
            gid,
            "alice",
            EventPayload.MemberUpserted(
                memberId = "petya_manual",
                displayName = "",
                avatarColorHex = "${GroupStateReducer.MERGED_MEMBER_PREFIX}petya_real",
            ),
        )

        val afterState = GroupStateReducer.reduce(gid, events)
        assertFalse("petya_manual" in afterState.members)
        assertTrue("petya_real" in afterState.members)
        assertEquals("petya_real", afterState.receipts["r1"]?.paidByMemberId)
        assertEquals(1, afterState.receipts["r1"]?.sharesByItemId?.get("i1")?.get("petya_real"))
        assertTrue(MemberBreakdownCalculator.findDuplicateMembers(afterState).isEmpty())

        val afterSummary = BalanceCalculator.calculateGroupBalances(afterState)
        assertEquals(0L, afterSummary.memberBalancesMinor.values.sum())
    }
}
