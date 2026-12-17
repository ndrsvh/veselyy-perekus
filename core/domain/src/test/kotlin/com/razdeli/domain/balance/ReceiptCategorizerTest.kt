package com.razdeli.domain.balance

import com.razdeli.domain.crdt.Hlc
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.ReceiptState
import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptCategorizerTest {

    private fun receipt(merchant: String, items: List<String>, totalMinor: Long = 100_000L): ReceiptState {
        return ReceiptState(
            receiptId = merchant,
            paidByMemberId = "m1",
            merchantName = merchant,
            purchasedAtMs = 1_000L,
            items = items.mapIndexed { idx, name -> ReceiptItemData("i$idx", name, 1000, totalMinor / items.size.coerceAtLeast(1)) },
            adjustments = emptyList(),
            sharesByItemId = emptyMap(),
            updatedAt = Hlc(1L, 0, "m1"),
        )
    }

    @Test
    fun `categorizes russian merchants and items offline accurately`() {
        assertEquals(ReceiptCategory.FOOD, ReceiptCategorizer.categorize(receipt("Хинкальная №1", listOf("Хинкали"))))
        assertEquals(ReceiptCategory.TRANSPORT, ReceiptCategorizer.categorize(receipt("Такси до аэропорта", listOf("Поездка"))))
        assertEquals(ReceiptCategory.GROCERIES, ReceiptCategorizer.categorize(receipt("ВкусВилл", listOf("Молоко", "Хлеб"))))
        assertEquals(ReceiptCategory.BAR, ReceiptCategorizer.categorize(receipt("Крафт Паб", listOf("Эль"))))
        assertEquals(ReceiptCategory.STAY, ReceiptCategorizer.categorize(receipt("Аренда домика в горах", listOf("Проживание"))))
        assertEquals(ReceiptCategory.FUN, ReceiptCategorizer.categorize(receipt("Боулинг Сити", listOf("Дорожка"))))
    }

    @Test
    fun `summarizes spending by category sorted descending`() {
        val list = listOf(
            receipt("Хинкальная", listOf("Хинкали"), 300_000L),
            receipt("Ростикс", listOf("Стрипсы"), 100_000L),
            receipt("Такси", listOf("Поездка"), 100_000L),
        )
        val stats = ReceiptCategorizer.summarizeByCategory(list)
        assertEquals(2, stats.size)
        assertEquals(ReceiptCategory.FOOD, stats[0].category)
        assertEquals(400_000L, stats[0].totalMinor)
        assertEquals(2, stats[0].receiptsCount)
        assertEquals(80, stats[0].percent)
        assertEquals(ReceiptCategory.TRANSPORT, stats[1].category)
        assertEquals(20, stats[1].percent)
    }
}
