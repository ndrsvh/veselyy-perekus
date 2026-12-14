package com.razdeli.domain.ocr

import com.razdeli.domain.crdt.AdjustmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VlmReceiptJsonParserTest {

    @Test
    fun `parses fenced JSON from Gemma 4 VLM with exact kopecks and FNS QR match`() {
        val raw = """
            Вот разобранный чек:
            ```json
            {
              "merchant": "Rostic's Европа Сити",
              "items": [
                {"name": "Стрипсы куриные оригинальные 3 шт", "qty": 2, "total": 283.96},
                {"name": "Картофель фри стандартный", "qty": 2, "total": 182.04},
                {"name": "Эвервесс Кола без сахара 0,5 л", "qty": 1, "total": 147.00},
                {"name": "Соус Чесночный", "qty": 1, "total": 59.00},
                {"name": "Куриные крылышки 3 шт", "qty": 1, "total": 148.58},
                {"name": "Картофель фри стандартный", "qty": 1, "total": 84.42},
                {"name": "Эвервесс Кола 0,5 л", "qty": 1, "total": 147.00},
                {"name": "Соус Сырный", "qty": 2, "total": 118.00},
                {"name": "Шефролл Джуниор", "qty": 1, "total": 135.00},
                {"name": "Чай Липтон лимон 0,5 л", "qty": 1, "total": 163.00}
              ],
              "adjustments": [],
              "total": 1468.00
            }
            ```
        """.trimIndent()
        val qr = FnsQrParser.parse("t=20261214T1757&s=1468.00&fn=7380440903638122&i=54922&fp=3021784790&n=1")

        val parsed = VlmReceiptJsonParser.parse(raw, qr)
        assertNotNull(parsed)
        parsed!!
        assertEquals("Rostic's Европа Сити", parsed.merchantName)
        assertEquals(10, parsed.items.size)
        assertEquals(146_800L, parsed.computedTotalMinor)
        assertEquals(0L, parsed.discrepancyMinor)
        assertEquals(2000, parsed.items.first().quantityMillis)
        assertEquals(28_396L, parsed.items.first().totalMinor)
    }

    @Test
    fun `parses delivery fee and negative discount correctly`() {
        val raw = """
            {
              "merchant": "Яндекс Еда",
              "items": [
                {"name": "Пицца Маргарита", "qty": 1, "total": 690.50}
              ],
              "adjustments": [
                {"name": "Доставка", "kind": "DELIVERY", "amount": 199},
                {"name": "Промокод", "kind": "DISCOUNT", "amount": 150.50}
              ],
              "total": 739.00
            }
        """.trimIndent()

        val parsed = VlmReceiptJsonParser.parse(raw)
        assertNotNull(parsed)
        parsed!!
        assertEquals(1, parsed.items.size)
        assertEquals(2, parsed.adjustments.size)
        assertEquals(AdjustmentKind.DELIVERY, parsed.adjustments[0].kind)
        assertEquals(19_900L, parsed.adjustments[0].amountMinor)
        assertEquals(AdjustmentKind.DISCOUNT, parsed.adjustments[1].kind)
        assertEquals(-15_050L, parsed.adjustments[1].amountMinor)
        assertEquals(73_900L, parsed.computedTotalMinor)
        assertEquals(0L, parsed.discrepancyMinor)
    }

    @Test
    fun `returns null on garbage non-JSON output`() {
        assertNull(VlmReceiptJsonParser.parse("Извините, фото слишком размытое."))
    }
}
