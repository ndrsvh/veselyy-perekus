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
 * Эвристический офлайн-парсер российских бумажных чеков (ОФД, Rostic's, супермаркеты, кафе)
 * и скриншотов доставок.
 */
object HeuristicReceiptParser : ReceiptParser {

    private val RECEIPT_START_MARKERS = listOf(
        "кассовый чек", "приход",
    )

    private val HEADER_NOISE = listOf(
        "ооо ", "ао ", "пао ", "зао ", "ип ", "инн", "ккм", "ккт", "рн ккт",
        "кассир", "смена", "добро пожаловать", "уважаемый гость", "место расчетов",
        "сайт фнс", "тел.", "тел:", "звони", "www.", "http", ".ru",
        "чек №", "чек #", "заказ №", "заказ в зале", "стол №", "официант", "гостей",
        "номер заказа", "работай с нами", "поделиться", "оставить", "продукция рекомендуется",
    )

    private val TOTAL_MARKERS = listOf(
        "итого к оплате", "к оплате", "итого", "итог", "всего", "сумма чека",
    )

    // Подвальные маркеры проверяются только по НАЧАЛУ строки, чтобы "НДС 22%" внутри товарной строки не обрывал чек!
    private val FOOTER_START_MARKERS = listOf(
        "безналичн", "наличн", "оплата картой", "банковской картой",
        "сдача", "сумма ндс", "в т.ч. ндс", "ндс ", "фн ", "фн:", "фд ", "фд:",
        "фп ", "фп:", "сно:", "система налогообложения", "спасибо за покупку", "подпись",
        "кассир", "езналичн",
    )

    // Двухстрочная ценовая строка: "2.000 x 189.90 = 379.80" или "2 * 450,00 900,00"
    private val TWO_LINE_PRICE_REGEX = Regex(
        """^\s*(\d+(?:[.,]\d{1,3})?)\s*(?:шт|кг|г|л|мл)?\s*[xх×*]\s*(\d+(?:[.,]\d{1,2})?)\s*(?:[=−\-]\s*)?(\d+(?:[.,]\d{1,2})?)?\s*[₽рp]?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    // Склеивает разорванные пробелом копейки на конце ("=147 00" -> "=147.00", ".98 =283 .96" -> ".98 =283.96")
    private val SPLIT_DECIMAL_END_REGEX = Regex("""([=−\-]\s*\d{1,5})\s+(\d{2})\s*$""")
    private val SPACE_BEFORE_DOT_REGEX = Regex("""(\d)\s+([.,]\d{2})""")

    // Цена в конце строки (поддерживает =283.96, -147.00, 1 469 ₽, 690.00)
    private val TRAILING_PRICE_REGEX = Regex(
        """^(.*?)(?:\s+|[=])([=−\-+]?(?:\d{1,3}(?:[\s\u00A0]\d{3})+|\d+)(?:[.,]\d{2})?)\s*(?:₽|руб\.?|р\.?)?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    // Очистка хвоста названия от НДС/HAC/HDC и формулы "2*141.98"
    private val INLINE_TAX_AND_CALC_TAIL_REGEX = Regex(
        """(?:\s+(?:ндс|нac|hдc|hdc|hac|ac|hc|c)\b.*|\s+\d*(?:[.,]\d+)?\s*[xх×*]\s*\d+(?:[.,]\d+)?.*|\s+[.,]\d{2}\s*)$""",
        RegexOption.IGNORE_CASE,
    )

    // Строка-сирота, где OCR положил НДС/формулу и цену на 1 строку выше самого названия (например "HAC 16 163")
    private val ORPHAN_TAX_PRICE_REGEX = Regex(
        """^\s*(?:ндс|hac|hdc|hдc|hc|ac)\b.*?(\d+(?:[.,]\d{2})?)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val INLINE_QTY_REGEX = Regex(
        """^(.*?)\s+(\d+(?:[.,]\d{1,3})?)\s*[xх×*]\s*(\d+(?:[.,]\d{1,2})?)\s*=?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    // Фоллбэк, когда OCR проглотил знак '*' в "2 141.98 =283.96" — проверяем строгое совпадение q * unit == total
    private val INLINE_QTY_SPACE_REGEX = Regex(
        """^(.*?)\s+(\d{1,2})\s+(\d+(?:[.,]\d{2}))\s*=?\s*$""",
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
        val lines = rawLines
            .map { normalizeLine(ReceiptTextCorrector.normalizeHeaderLine(it)) }
            .filter { it.isNotEmpty() }

        // Если в чеке есть явный маркер "* КАССОВЫЙ ЧЕК * ПРИХОД *", из шапки берём только название ресторана/магазина
        val startIdx = lines.indexOfFirst { line ->
            val low = line.lowercase()
            RECEIPT_START_MARKERS.any { low.contains(it) }
        }

        var merchantName = ""
        if (startIdx > 0) {
            for (i in 0 until startIdx) {
                val cand = lines[i]
                val low = cand.lowercase()
                val isLegalEntity = low.startsWith("ооо ") || low.startsWith("ао ") || low.startsWith("пао ") || low.startsWith("зао ") || low.startsWith("ип ")
                if (!isLegalEntity && (low.contains("ресторан") || low.contains("кафе") || low.contains("бар") || low.contains("кофейн"))) {
                    merchantName = cleanMerchantName(cand)
                    break
                }
                if (merchantName.isEmpty() && isLegalEntity) {
                    merchantName = cleanMerchantName(cand)
                }
            }
        }

        val bodyLines = if (startIdx >= 0) lines.subList(startIdx + 1, lines.size) else lines

        val items = mutableListOf<ReceiptItemData>()
        val adjustments = mutableListOf<ReceiptAdjustmentData>()
        var detectedTotalMinor: Long? = null
        var pendingItemName: String? = null
        var pendingOrphanPriceMinor: Long? = null
        var inFooter = false

        for (line in bodyLines) {
            val lower = line.lowercase()

            // Ищем ИТОГ / ИТОГО
            val isTotal = TOTAL_MARKERS.any { lower.startsWith(it) || lower.contains(" $it ") }
            if (isTotal) {
                extractLastAmountMinor(line)?.let { amount ->
                    if (amount > 0L) detectedTotalMinor = amount
                }
                pendingItemName = null
                pendingOrphanPriceMinor = null
                inFooter = true
                continue
            }

            if (inFooter) continue

            // Подвал чека (только по началу строки!)
            if (FOOTER_START_MARKERS.any { lower.startsWith(it) }) {
                pendingItemName = null
                pendingOrphanPriceMinor = null
                inFooter = true
                continue
            }

            // Служебные строки шапки (если не было явного маркера старта)
            if (startIdx < 0 && HEADER_NOISE.any { lower.contains(it) }) {
                if (merchantName.isEmpty() && (lower.contains("ооо ") || lower.contains("ип ") || lower.contains("ресторан"))) {
                    merchantName = cleanMerchantName(line)
                }
                continue
            }

            // Строка-сирота вида "HAC 16 163" (цена съехала на строку выше названия)
            val orphanMatch = ORPHAN_TAX_PRICE_REGEX.matchEntire(line)
            if (orphanMatch != null) {
                val amt = parseAmountMinor(orphanMatch.groupValues[1])
                if (amt != null && amt > 0L) {
                    pendingOrphanPriceMinor = amt
                    continue
                }
            }

            // Двухстрочный формат: "2.000 x 189.90 = 379.80"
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

            // Однострочная позиция с ценой в конце
            val trailingMatch = TRAILING_PRICE_REGEX.matchEntire(line)
            val rawPriceToken = trailingMatch?.groupValues?.get(2)?.trim()
            val rawLeft = trailingMatch?.groupValues?.get(1)?.trim().orEmpty()
            val looksLikeNumberedHeader = rawLeft.endsWith("№") || rawLeft.endsWith("#")
            val parsedAmount = if (!looksLikeNumberedHeader && rawPriceToken != null) {
                parseTrailingPriceMinor(rawPriceToken, rawLeft)
            } else {
                null
            }

            if (parsedAmount != null && parsedAmount != 0L && rawLeft.any { it.isLetter() }) {
                pendingItemName = null
                pendingOrphanPriceMinor = null
                val inlineQty = INLINE_QTY_REGEX.matchEntire(rawLeft)
                val spaceQty = if (inlineQty == null) INLINE_QTY_SPACE_REGEX.matchEntire(rawLeft) else null
                val (rawName, qtyMillis) = when {
                    inlineQty != null -> {
                        val q = inlineQty.groupValues[2].replace(',', '.').toDoubleOrNull() ?: 1.0
                        inlineQty.groupValues[1].trim() to (q * 1000.0).roundToInt().coerceAtLeast(1)
                    }
                    spaceQty != null -> {
                        val q = spaceQty.groupValues[2].toIntOrNull() ?: 1
                        val unitMinor = parseAmountMinor(spaceQty.groupValues[3])
                        if (q in 2..30 && unitMinor != null && abs(q * unitMinor - abs(parsedAmount)) <= 2L) {
                            spaceQty.groupValues[1].trim() to (q * 1000)
                        } else {
                            rawLeft.trimEnd('=', '-', '—', ':') to 1000
                        }
                    }
                    else -> {
                        rawLeft.trimEnd('=', '-', '—', ':') to 1000
                    }
                }
                val cleanName = ReceiptTextCorrector.cleanItemName(stripTaxAndFormulaTail(rawName))
                if (cleanName.any { it.isLetter() }) {
                    addClassifiedEntry(
                        name = cleanName,
                        quantityMillis = qtyMillis,
                        amountMinor = parsedAmount,
                        items = items,
                        adjustments = adjustments,
                    )
                }
            } else if (line.any { it.isLetter() } && line.length >= 2) {
                // Если строка выше содержала цену-сироту ("HAC 16 163") — приклеиваем её к этому названию!
                if (pendingOrphanPriceMinor != null) {
                    addClassifiedEntry(
                        name = ReceiptTextCorrector.cleanItemName(stripTaxAndFormulaTail(line)),
                        quantityMillis = 1000,
                        amountMinor = pendingOrphanPriceMinor,
                        items = items,
                        adjustments = adjustments,
                    )
                    pendingOrphanPriceMinor = null
                    pendingItemName = null
                } else if (startIdx >= 0 && items.isNotEmpty() && pendingItemName == null && line.first().isLowerCase()) {
                    // Перенос продолжения названия на следующую строку ("лимона 0,5 л" -> к "Черный чай Липтон со вкусом")
                    val last = items.removeAt(items.lastIndex)
                    items += last.copy(name = "${last.name} $line")
                } else if (startIdx < 0 && merchantName.isEmpty() && items.isEmpty() && adjustments.isEmpty() && pendingItemName == null) {
                    pendingItemName = line
                    merchantName = cleanMerchantName(line)
                } else {
                    pendingItemName = if (pendingItemName != null && pendingItemName != merchantName) {
                        "$pendingItemName $line"
                    } else {
                        line
                    }
                }
            }
        }

        if (items.isNotEmpty() && merchantName.equals(items.first().name, ignoreCase = true)) {
            merchantName = ""
        }

        val expectedTotal = qrData?.totalMinor ?: detectedTotalMinor
        // Если OCR склеил префикс формулы с ценой ("1*163" -> "16163"), чиним строго при точном совпадении суммы с QR/ИТОГ
        if (expectedTotal != null && expectedTotal > 0L) {
            val rawSum = items.sumOf { it.totalMinor } + adjustments.sumOf { it.amountMinor }
            if (rawSum > expectedTotal) {
                for (i in items.indices) {
                    val item = items[i]
                    if (item.totalMinor <= expectedTotal) continue
                    val neededMinor = item.totalMinor - (rawSum - expectedTotal)
                    if (neededMinor <= 0L) continue
                    val fullStr = item.totalMinor.toString()
                    val neededStr = neededMinor.toString()
                    if (fullStr.endsWith(neededStr) && fullStr.length - neededStr.length in 1..3) {
                        items[i] = item.copy(totalMinor = neededMinor)
                        break
                    }
                }
            }
        }

        val computedTotal = items.sumOf { it.totalMinor } + adjustments.sumOf { it.amountMinor }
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
                val avgY = row.map { it.yCenter }.average().toFloat()
                val avgH = row.map { it.height }.average().toFloat()
                if (abs(box.yCenter - avgY) <= min(box.height, avgH) * 0.55f) {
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

    private fun normalizeLine(raw: String): String {
        var s = raw.trim().replace(Regex("\\s+"), " ")
        s = SPACE_BEFORE_DOT_REGEX.replace(s, "$1$2")
        s = SPLIT_DECIMAL_END_REGEX.replace(s, "$1.$2")
        return s
    }

    private fun stripTaxAndFormulaTail(name: String): String {
        var cur = name.trim()
        repeat(3) {
            val next = INLINE_TAX_AND_CALC_TAIL_REGEX.replace(cur, "").trimEnd('=', '-', '—', ':', ' ')
            if (next == cur) return cur
            cur = next
        }
        return cur
    }

    /**
     * В термочеках знак '=' часто распознаётся как '-' (например "1*147.00 -147.00").
     * Отрицательной ценой считаем только явную скидку/бонус/промокод, иначе '=' / '-' — это разделитель итога строки.
     */
    private fun parseTrailingPriceMinor(rawPriceToken: String, leftText: String): Long? {
        val lowerLeft = leftText.lowercase()
        val isDiscount = lowerLeft.contains("скидк") || lowerLeft.contains("промокод") || lowerLeft.contains("бонус")
        val cleanedToken = if (rawPriceToken.startsWith("=")) {
            rawPriceToken.removePrefix("=")
        } else if ((rawPriceToken.startsWith("-") || rawPriceToken.startsWith("−")) && !isDiscount) {
            rawPriceToken.drop(1)
        } else {
            rawPriceToken
        }
        return parseAmountMinor(cleanedToken)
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
