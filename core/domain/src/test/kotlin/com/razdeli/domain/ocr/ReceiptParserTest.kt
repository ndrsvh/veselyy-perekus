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
    fun `parses real Rostic's OCR output with inline NDS, equals signs, and wrapped line to exact kopeck`() {
        val lines = listOf(
            "ООО \"ИНТЕРНЭШНЛ РЕСТОРАНТ БРЭНДС\"",
            "Ресторан Европа Сити ВГГ",
            "Звони 8 800 700 66 07",
            "Заказ В ЗАЛЕ номер: 903999",
            "* КАССОВЫЙ ЧЕК * ПРИХОД",
            "3 шт ОРИГ Стрипсы кур фил HAC 10% .98 =283.96",
            "Станд Картофель фри HAC 91.02 =182.04",
            "0.5 Эвервесс Кола без сахара C 1*147.00 -147.00",
            "Соус Чесночный 59.00 =59.00",
            "3 шт Куриные крылышки HDC 10 ×148. 148.58",
            "Станд Картофель фри HAC 222 1482 84 =84.42",
            "0.5 Эвервесс Кола 22 00=147 00",
            "Соус Сырный 2* 59.00 =118",
            "Шефролл Джуниор СЛ AC 33 1*135.00 =135.00",
            "HAC 16 163",
            "Черный чай Липтон со вкусом",
            "лимона 0,5 л",
            "ИТОГ 1468.00",
            "СУММА НДС 10% 39.32",
            "БЕЗНАЛИЧНЫЙ 1468.00",
        )
        val qr = FnsQrParser.parse("t=20261214T1757&s=1468.00&fn=7380440903638122&i=54922&fp=3021784790&n=1")
        val parsed = HeuristicReceiptParser.parseLines(lines, qr)

        assertEquals("Ресторан Европа Сити ВГГ", parsed.merchantName)
        assertEquals(10, parsed.items.size)
        assertEquals(146_800L, parsed.computedTotalMinor)
        assertEquals(0L, parsed.discrepancyMinor)
        // Проверяем, что парсер восстановил количество даже там, где OCR проглотил "2*" ("HAC 91.02 =182.04" -> 2 шт)
        assertEquals(2000, parsed.items[1].quantityMillis) // Станд Картофель фри: 91.02 = 182.04 -> 2 шт
        assertEquals(2000, parsed.items[7].quantityMillis) // Соус Сырный: 2* 59.00 = 118 -> 2 шт
        assertEquals(1000, parsed.items[2].quantityMillis) // 0.5 Эвервесс Кола: 1*147.00 -> 1 шт
        assertEquals("Черный чай Липтон со вкусом лимона 0,5 л", parsed.items.last().name)
        assertEquals(16_300L, parsed.items.last().totalMinor)
    }

    @Test
    fun `parses quantities across delivery screenshots, tables, and multi-line formats`() {
        val lines = listOf(
            "Додо Пицца",
            "Пицца Пепперони ×2 1 580 ₽",
            "Бургер классический (3 шт) 1 860 ₽",
            "2 × Капучино 540 ₽",
            "Кола 3 120 360",
            "Сидр грушевый (2 бокала) 780 ₽",
            "Соус Барбекю",
            "2 шт 118 ₽",
            "Сырники",
            "×2",
            "640 ₽",
            "ИТОГО 5 878 ₽",
        )
        val parsed = HeuristicReceiptParser.parseLines(lines)
        assertEquals(7, parsed.items.size)

        assertEquals("Пицца Пепперони", parsed.items[0].name)
        assertEquals(2000, parsed.items[0].quantityMillis)
        assertEquals(158_000L, parsed.items[0].totalMinor)

        assertEquals("Бургер классический", parsed.items[1].name)
        assertEquals(3000, parsed.items[1].quantityMillis)
        assertEquals(186_000L, parsed.items[1].totalMinor)

        assertEquals("Капучино", parsed.items[2].name)
        assertEquals(2000, parsed.items[2].quantityMillis)
        assertEquals(54_000L, parsed.items[2].totalMinor)

        assertEquals("Кола", parsed.items[3].name)
        assertEquals(3000, parsed.items[3].quantityMillis)
        assertEquals(36_000L, parsed.items[3].totalMinor)

        assertEquals("Сидр грушевый", parsed.items[4].name)
        assertEquals(2000, parsed.items[4].quantityMillis)
        assertEquals(78_000L, parsed.items[4].totalMinor)

        assertEquals("Соус Барбекю", parsed.items[5].name)
        assertEquals(2000, parsed.items[5].quantityMillis)
        assertEquals(11_800L, parsed.items[5].totalMinor)

        assertEquals("Сырники", parsed.items[6].name)
        assertEquals(2000, parsed.items[6].quantityMillis)
        assertEquals(64_000L, parsed.items[6].totalMinor)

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

    @Test
    fun `text corrector fixes common thermal printer OCR typos and homoglyphs`() {
        assertEquals("Станд Картофель фри", ReceiptTextCorrector.cleanItemName("Станд Картоель ври"))
        assertEquals("Соус Сырный", ReceiptTextCorrector.cleanItemName("Соус Срнй 6"))
        assertEquals("Шефролл Джуниор", ReceiptTextCorrector.cleanItemName("еролл Дхуниор C A 33"))
        assertEquals("0.5 Эвервесс Кола", ReceiptTextCorrector.cleanItemName("5 3вервесс Кола 22 00"))
        assertEquals("3 шт Куриные крылышки", ReceiptTextCorrector.cleanItemName("3 т Куриные крылники"))
        assertEquals("ООО ИНТЕРНЭШНЛ", ReceiptTextCorrector.normalizeHeaderLine("000 ИНТЕРНЭШНЛ"))
    }
}
