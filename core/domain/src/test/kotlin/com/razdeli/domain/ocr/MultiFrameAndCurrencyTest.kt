package com.razdeli.domain.ocr

import com.razdeli.domain.crdt.AdjustmentKind
import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.money.CurrencyConverter
import org.junit.Assert.assertEquals
import org.junit.Test

class MultiFrameAndCurrencyTest {

    @Test
    fun `merges two overlapping receipt frames and deduplicates seam items with OCR typo`() {
        val frame1 = ParsedReceipt(
            merchantName = "ВкусВилл",
            purchasedAtMs = 1_700_000_000_000L,
            items = listOf(
                ReceiptItemData("1", "Молоко 3.2%", 1000, 11_900L),
                ReceiptItemData("2", "Сыр Российский", 2000, 37_980L),
                ReceiptItemData("3", "Хлеб ремесленны", 1000, 9_500L),
            ),
            adjustments = emptyList(),
            detectedTotalMinor = null,
            qrTotalMinor = null,
            expectedTotalMinor = null,
            computedTotalMinor = 59_380L,
            discrepancyMinor = null,
            rawLines = listOf("frame1"),
        )
        val frame2 = ParsedReceipt(
            merchantName = "Чек",
            purchasedAtMs = null,
            items = listOf(
                ReceiptItemData("4", "Сыр Российский", 2000, 37_980L),
                ReceiptItemData("5", "Хлеб ремесленный", 1000, 9_500L),
                ReceiptItemData("6", "Сок апельсиновый", 1000, 18_500L),
            ),
            adjustments = listOf(
                ReceiptAdjustmentData("a1", AdjustmentKind.DISCOUNT, "Скидка", -5_000L),
            ),
            detectedTotalMinor = 72_880L,
            qrTotalMinor = 72_880L,
            expectedTotalMinor = 72_880L,
            computedTotalMinor = 60_980L,
            discrepancyMinor = 11_900L,
            rawLines = listOf("frame2"),
        )

        val merged = MultiFrameReceiptMerger.merge(listOf(frame1, frame2))
        assertEquals("ВкусВилл", merged.merchantName)
        assertEquals(4, merged.items.size)
        assertEquals("Хлеб ремесленный", merged.items[2].name)
        assertEquals("Сок апельсиновый", merged.items[3].name)
        assertEquals(1, merged.adjustments.size)
        assertEquals(72_880L, merged.computedTotalMinor)
        assertEquals(0L, merged.discrepancyMinor)
    }

    @Test
    fun `converts travel currencies to exact integer RUB kopecks`() {
        // 120.50 GEL * 34.5 = 4157.25 RUB -> 415_725 kopecks
        assertEquals(415_725L, CurrencyConverter.convertMinorToRubMinor(12_050L, 34.5))
        // 1000 TRY * 2.75 = 2750.00 RUB -> 275_000 kopecks
        assertEquals(275_000L, CurrencyConverter.convertMinorToRubMinor(100_000L, 2.75))
        // RUB stays identical
        assertEquals(146_800L, CurrencyConverter.convertMinorToRubMinor(146_800L, 1.0))
    }
}
