package com.razdeli.domain.ocr

import com.razdeli.domain.crdt.AdjustmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptParserTest {

    @Test
    fun `parses valid FNS QR code with exact total and timestamp`() {
        val qr = FnsQrParser.parse("t=20261214T1920&s=3450.50&fn=7281440500001234&i=12345&fp=987654321&n=1")
        assertNotNull(qr)
        assertEquals(345_050L, qr!!.totalMinor)
        assertNotNull(qr.purchasedAtMs)
        assertEquals("7281440500001234", qr.fiscalDrive)

        assertNull(FnsQrParser.parse("https://example.com/not-a-receipt"))
    }

    @Test
    fun `parses two-line Russian supermarket receipt and verifies total`() {
        val lines = listOf(
            "ООО «ВКУСВИЛЛ»",
            "ИНН 7734675810",
            "КАССОВЫЙ ЧЕК / ПРИХОД",
            "Сыр Российский 200г",
            "2.000 x 189.90 = 379.80",
            "Хлеб ремесленный",
            "1 x 95.00 = 95.00",
            "ИТОГО 474.80",
            "БЕЗНАЛИЧНЫМИ 474.80",
            "ФН 7281440500001234",
        )
        val qr = FnsQrParser.parse("t=20261214T1800&s=474.80&fn=7281440500001234&i=1&fp=2&n=1")
        val parsed = HeuristicReceiptParser.parseLines(lines, qr)

        assertEquals("ВКУСВИЛЛ", parsed.merchantName)
        assertEquals(2, parsed.items.size)
        assertEquals("Сыр Российский 200г", parsed.items[0].name)
        assertEquals(2000, parsed.items[0].quantityMillis)
        assertEquals(37_980L, parsed.items[0].totalMinor)
        assertEquals(9_500L, parsed.items[1].totalMinor)
        assertEquals(0L, parsed.discrepancyMinor)
    }

    @Test
    fun `parses delivery screenshot with delivery fee and discount`() {
        val boxes = listOf(
            // Заголовок
            OcrBox("Яндекс Еда", 20f, 10f, 160f, 34f),
            // Позиция 1 (две коробки в одной строке)
            OcrBox("Ролл Филадельфия", 20f, 60f, 220f, 84f),
            OcrBox("790 ₽", 300f, 62f, 360f, 84f),
            // Позиция 2
            OcrBox("Том Ям с креветками", 20f, 100f, 230f, 124f),
            OcrBox("680 ₽", 300f, 101f, 360f, 124f),
            // Доставка
            OcrBox("Доставка", 20f, 145f, 120f, 168f),
            OcrBox("199 ₽", 300f, 145f, 360f, 168f),
            // Скидка
            OcrBox("Скидка по промокоду", 20f, 185f, 220f, 208f),
            OcrBox("-200 ₽", 295f, 185f, 360f, 208f),
            // Итого
            OcrBox("Итого", 20f, 230f, 90f, 254f),
            OcrBox("1 469 ₽", 285f, 230f, 360f, 254f),
        )

        val parsed = HeuristicReceiptParser.parse(boxes)
        assertEquals("Яндекс Еда", parsed.merchantName)
        assertEquals(2, parsed.items.size)
        assertEquals(2, parsed.adjustments.size)
        assertEquals(AdjustmentKind.DELIVERY, parsed.adjustments[0].kind)
        assertEquals(19_900L, parsed.adjustments[0].amountMinor)
        assertEquals(AdjustmentKind.DISCOUNT, parsed.adjustments[1].kind)
        assertEquals(-20_000L, parsed.adjustments[1].amountMinor)
        assertEquals(146_900L, parsed.expectedTotalMinor)
        assertEquals(0L, parsed.discrepancyMinor)
    }

    @Test
    fun `merchant name with number sign is not parsed as a 1-ruble item`() {
        val lines = listOf(
            "ХИНКАЛЬНАЯ № 1",
            "Хинкали говядина 720.00",
            "Доставка 190.00",
            "ИТОГО 910.00",
        )
        val parsed = HeuristicReceiptParser.parseLines(lines)
        assertEquals("ХИНКАЛЬНАЯ № 1", parsed.merchantName)
        assertEquals(1, parsed.items.size)
        assertEquals(1, parsed.adjustments.size)
        assertEquals(0L, parsed.discrepancyMinor)
    }

    @Test
    fun `detects discrepancy when OCR misses a line compared to FNS QR`() {
        val lines = listOf(
            "Хинкальная",
            "Хинкали 2 x 360.00 720.00",
            "Хачапури 590.00",
        )
        val qr = FnsQrParser.parse("t=20261214T1920&s=1480.00&fn=111&i=2&fp=3&n=1")
        val parsed = HeuristicReceiptParser.parseLines(lines, qr)

        assertEquals(131_000L, parsed.computedTotalMinor)
        assertEquals(148_000L, parsed.expectedTotalMinor)
        assertEquals(17_000L, parsed.discrepancyMinor)
    }
}
