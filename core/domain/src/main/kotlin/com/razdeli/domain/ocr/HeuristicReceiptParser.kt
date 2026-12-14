package com.razdeli.domain.ocr

import com.razdeli.domain.crdt.AdjustmentKind
import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.SplitMode
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Эвристический офлайн-парсер российских бумажных чеков и скриншотов доставок.
 * Собирает строки по геометрии bbox, отсекает шапку и подвал,
 * поддерживает однострочные и двухстрочные ОФД-форматы и сверяет сумму с ИТОГО / QR ФНС.
 */
object HeuristicReceiptParser : ReceiptParser {

    private val HEADER_NOISE = listOf(
        "ооо ", "ао ", "пао ", "зао ", "ип ", "инн", "ккм", "ккт", "рн ккт",
        "кассир", "смена", "добро пожаловать", "кассовый чек", "приход",
        "место расчетов", "сайт фнс", "тел.", "тел:", "www.", "http",
        "чек №", "чек #", "заказ №", "стол №", "официант", "гостей",
    )

    private val TOTAL_MARKERS = listOf(
        "итого к оплате", "к оплате", "итого", "итог", "всего", "сумма чека",
    )

    private val FOOTER_STOP_MARKERS = listOf(
        "безналичными", "наличными", "оплата картой", "банковской картой",
        "сдача", "ндс", "в т.ч. ндс", "фн ", "фн:", "фд ", "фд:", "фп ", "фп:",
        "сно:", "система налогообложения", "спасибо за покупку", "подпись",
    )

    // Двухстрочная ценовая строка: "2.000 x 189.90 = 379.80" или "2 * 450,00 900,00"
    private val TWO_LINE_PRICE_REGEX = Regex(
        """^\s*(\d+(?:[.,]\d{1,3})?)\s*(?:шт|кг|г|л|мл)?\s*[xх×*]\s*(\d+(?:[.,]\d{1,2})?)\s*(?:=\s*)?(\d+(?:[.,]\d{1,2})?)?\s*[₽рp]?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    // Однострочная позиция: "Бургер 2 x 450.00 900.00" или "Пицца Маргарита 1 690 ₽" или "Скидка -250.00"
    private val TRAILING_PRICE_REGEX = Regex(
        """^(.*?)\s+([−\-+]?(?:\d{1,3}(?:[\s\u00A0]\d{3})+|\d+)(?:[.,]\d{2})?)\s*(?:₽|руб\.?|р\.?)?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val INLINE_QTY_REGEX = Regex(
        """^(.*?)\s+(\d+(?:[.,]\d{1,3})?)\s*[xх×*]\s*(\d+(?:[.,]\d{1,2})?)\s*=?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val MONEY_TOKEN_REGEX = Regex(
        """([−\-]?(?:\d{1,3}(?:[\s\u00A0]\d{3})+|\d+)(?:[.,]\d{2})?)\s*(?:₽|руб\.?|р\.?)?"""
    )

    override fun parse(boxes: List<OcrBox>, qrData: FnsQrData?): ParsedReceipt {
        val lines = groupBoxesIntoLines(boxes)
        return parseLines(lines, qrData)
    }

    fun parseLines(rawLines: List<String>, qrData: FnsQrData? = null): ParsedReceipt {
        val lines = rawLines.map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotEmpty() }

        var merchantName = ""
        val items = mutableListOf<ReceiptItemData>()
        val adjustments = mutableListOf<ReceiptAdjustmentData>()
        var detectedTotalMinor: Long? = null
        var pendingItemName: String? = null
        var inFooter = false

        for (line in lines) {
            val lower = line.lowercase()

            // Ищем ИТОГО
            val totalMatch = TOTAL_MARKERS.firstOrNull { lower.startsWith(it) || lower.contains(" $it") }
            if (totalMatch != null) {
                extractLastAmountMinor(line)?.let { amount ->
                    if (amount > 0L) detectedTotalMinor = amount
                }
                pendingItemName = null
                inFooter = true
                continue
            }

            if (inFooter) continue

            // Стоп-слова подвала
            if (FOOTER_STOP_MARKERS.any { lower.startsWith(it) || lower.contains(" $it") }) {
                pendingItemName = null
                inFooter = true
                continue
            }

            // Шапка и служебные строки
            if (HEADER_NOISE.any { lower.contains(it) }) {
                if (merchantName.isEmpty() && (lower.contains("ооо ") || lower.contains("ип "))) {
                    merchantName = cleanMerchantName(line)
                }
                continue
            }

            // Проверяем двухстрочный формат: строка с "2.000 x 189.90 = 379.80"
            val twoLineMatch = TWO_LINE_PRICE_REGEX.matchEntire(line)
            if (twoLineMatch != null && pendingItemName != null) {
                val qty = twoLineMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 1.0
                val unitPrice = twoLineMatch.groupValues[2].replace(',', '.').toDoubleOrNull() ?: 0.0
                val explicitTotal = twoLineMatch.groupValues[3].replace(',', '.').toDoubleOrNull()
                val totalMinor = ((explicitTotal ?: (qty * unitPrice)) * 100.0).roundToLong()
                if (totalMinor != 0L) {
                    addClassifiedEntry(
                        name = pendingItemName,
                        quantityMillis = (qty * 1000.0).roundToInt().coerceAtLeast(1),
                        amountMinor = totalMinor,
                        items = items,
                        adjustments = adjustments,
                    )
                }
                pendingItemName = null
                continue
            }

            // Проверяем однострочную позицию с ценой в конце
            val trailingMatch = TRAILING_PRICE_REGEX.matchEntire(line)
            val rawPriceToken = trailingMatch?.groupValues?.get(2)?.trim()
            val rawLeft = trailingMatch?.groupValues?.get(1)?.trim().orEmpty()
            val looksLikeNumberedHeader = rawLeft.endsWith("№") || rawLeft.endsWith("#")
            val parsedAmount = if (!looksLikeNumberedHeader && rawPriceToken != null) {
                parseAmountMinor(rawPriceToken)
            } else {
                null
            }

            if (parsedAmount != null && parsedAmount != 0L && rawLeft.any { it.isLetter() }) {
                pendingItemName = null
                val inlineQty = INLINE_QTY_REGEX.matchEntire(rawLeft)
                val (cleanName, qtyMillis) = if (inlineQty != null) {
                    val q = inlineQty.groupValues[2].replace(',', '.').toDoubleOrNull() ?: 1.0
                    inlineQty.groupValues[1].trim() to (q * 1000.0).roundToInt().coerceAtLeast(1)
                } else {
                    rawLeft.trimEnd('=', '-', '—', ':') to 1000
                }
                addClassifiedEntry(
                    name = cleanName.trim(),
                    quantityMillis = qtyMillis,
                    amountMinor = parsedAmount,
                    items = items,
                    adjustments = adjustments,
                )
            } else if (line.any { it.isLetter() } && line.length >= 2) {
                if (merchantName.isEmpty() && items.isEmpty() && adjustments.isEmpty() && pendingItemName == null) {
                    // Первая текстовая строка может быть либо заведением, либо названием первого товара в двухстрочном чеке
                    pendingItemName = line
                    merchantName = cleanMerchantName(line)
                } else {
                    // Название товара для следующей ценовой строки (двухстрочный чек)
                    pendingItemName = if (pendingItemName != null && pendingItemName != merchantName) {
                        "$pendingItemName $line"
                    } else {
                        line
                    }
                }
            }
        }

        // Если merchantName совпал с первым распознанным товаром — очистим, чтобы не дублировать блюдо в названии места
        if (items.isNotEmpty() && merchantName.equals(items.first().name, ignoreCase = true)) {
            merchantName = ""
        }

        val computedTotal = items.sumOf { it.totalMinor } + adjustments.sumOf { it.amountMinor }
        val expectedTotal = qrData?.totalMinor ?: detectedTotalMinor
        val discrepancy = expectedTotal?.let { it - computedTotal }

        return ParsedReceipt(
            merchantName = merchantName.ifBlank { "Чек" },
            purchasedAtMs = qrData?.purchasedAtMs,
            items = items,
            adjustments = adjustments,
            detectedTotalMinor = detectedTotalMinor,
            qrTotalMinor = qrData?.totalMinor,
            expectedTotalMinor = expectedTotal,
            computedTotalMinor = computedTotal,
            discrepancyMinor = discrepancy,
            rawLines = lines,
        )
    }

    internal fun groupBoxesIntoLines(boxes: List<OcrBox>): List<String> {
        if (boxes.isEmpty()) return emptyList()
        val sorted = boxes.filter { it.text.isNotBlank() }.sortedBy { it.yCenter }
        val rows = mutableListOf<MutableList<OcrBox>>()

        for (box in sorted) {
            var placed = false
            for (row in rows) {
                val ref = row.first()
                val overlap = min(ref.yMax, box.yMax) - max(ref.yMin, box.yMin)
                val minHeight = min(ref.height, box.height)
                if (overlap >= minHeight * 0.45f) {
                    row += box
                    placed = true
                    break
                }
            }
            if (!placed) {
                rows += mutableListOf(box)
            }
        }

        return rows
            .sortedBy { row -> row.map { it.yCenter }.average() }
            .map { row ->
                row.sortedBy { it.xMin }.joinToString(" ") { it.text.trim() }
            }
    }

    private fun addClassifiedEntry(
        name: String,
        quantityMillis: Int,
        amountMinor: Long,
        items: MutableList<ReceiptItemData>,
        adjustments: MutableList<ReceiptAdjustmentData>,
    ) {
        if (name.isBlank()) return
        val lower = name.lowercase()
        val adjustmentKind = when {
            lower.contains("доставк") -> AdjustmentKind.DELIVERY
            lower.contains("чаев") -> AdjustmentKind.TIP
            lower.contains("сервис") || lower.contains("обслуживан") || lower.contains("сбор") -> AdjustmentKind.SERVICE_FEE
            lower.contains("скидк") || lower.contains("промокод") || lower.contains("бонус") || amountMinor < 0L -> AdjustmentKind.DISCOUNT
            else -> null
        }

        if (adjustmentKind != null) {
            val signedMinor = if (adjustmentKind == AdjustmentKind.DISCOUNT) -abs(amountMinor) else abs(amountMinor)
            adjustments += ReceiptAdjustmentData(
                adjustmentId = UUID.randomUUID().toString(),
                kind = adjustmentKind,
                title = name,
                amountMinor = signedMinor,
                splitMode = if (adjustmentKind == AdjustmentKind.DELIVERY) SplitMode.EQUAL else SplitMode.PROPORTIONAL,
            )
        } else if (amountMinor > 0L) {
            items += ReceiptItemData(
                itemId = UUID.randomUUID().toString(),
                name = name,
                quantityMillis = quantityMillis,
                totalMinor = amountMinor,
            )
        }
    }

    private fun extractLastAmountMinor(line: String): Long? {
        val matches = MONEY_TOKEN_REGEX.findAll(line).toList()
        for (m in matches.asReversed()) {
            val parsed = parseAmountMinor(m.groupValues[1])
            if (parsed != null && parsed != 0L) return parsed
        }
        return null
    }

    private fun parseAmountMinor(raw: String): Long? {
        val cleaned = raw
            .replace("\u00A0", "")
            .replace(" ", "")
            .replace('−', '-')
            .replace(',', '.')
            .trim()
        val value = cleaned.toDoubleOrNull() ?: return null
        if (abs(value) > 10_000_000.0) return null
        return (value * 100.0).roundToLong()
    }

    private fun cleanMerchantName(line: String): String =
        line.replace(Regex("""^(ООО|АО|ПАО|ЗАО|ИП)\s*""", RegexOption.IGNORE_CASE), "")
            .replace("\"", "")
            .replace("«", "")
            .replace("»", "")
            .trim()
}
