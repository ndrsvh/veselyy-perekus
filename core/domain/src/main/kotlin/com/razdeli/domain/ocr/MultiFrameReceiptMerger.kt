package com.razdeli.domain.ocr

import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import kotlin.math.abs

/**
 * Склейка длинного чека, снятого в 2–4 последовательных кадра (сверху вниз).
 *
 * - Находит перекрывающийся стык между концом накопленного списка и началом нового кадра
 *   (учитывая мелкие опечатки OCR при совпадении цены и количества).
 * - Сохраняет контрольную сумму из QR ФНС / ИТОГ из любого кадра, где она нашлась.
 * - Аккуратно объединяет сборы/скидки без дублей.
 */
object MultiFrameReceiptMerger {

    fun merge(frames: List<ParsedReceipt>): ParsedReceipt {
        if (frames.isEmpty()) {
            return ParsedReceipt(
                merchantName = "Чек",
                purchasedAtMs = null,
                items = emptyList(),
                adjustments = emptyList(),
                detectedTotalMinor = null,
                qrTotalMinor = null,
                expectedTotalMinor = null,
                computedTotalMinor = 0L,
                discrepancyMinor = null,
                rawLines = emptyList(),
            )
        }
        if (frames.size == 1) return frames.first()

        var merchant = frames.firstNotNullOfOrNull { f ->
            f.merchantName.takeIf { it.isNotBlank() && !it.equals("Чек", ignoreCase = true) }
        } ?: "Чек"
        val purchasedAt = frames.firstNotNullOfOrNull { it.purchasedAtMs }
        val qrTotal = frames.firstNotNullOfOrNull { it.qrTotalMinor }
        val detectedTotal = frames.lastOrNull { it.detectedTotalMinor != null }?.detectedTotalMinor
            ?: frames.firstNotNullOfOrNull { it.detectedTotalMinor }

        val mergedItems = mutableListOf<ReceiptItemData>()
        val mergedAdjustments = mutableListOf<ReceiptAdjustmentData>()
        val allRawLines = mutableListOf<String>()

        for (frame in frames) {
            allRawLines += frame.rawLines
            if (mergedItems.isEmpty()) {
                mergedItems += frame.items
            } else if (frame.items.isNotEmpty()) {
                val overlap = findOverlapLength(mergedItems, frame.items)
                if (overlap > 0) {
                    // Берём более чистое (обычно более длинное) название на стыке и добавляем хвост
                    for (k in 0 until overlap) {
                        val existingIdx = mergedItems.size - overlap + k
                        val existing = mergedItems[existingIdx]
                        val incoming = frame.items[k]
                        val betterName = if (incoming.name.length > existing.name.length) incoming.name else existing.name
                        val betterQty = maxOf(existing.quantityMillis, incoming.quantityMillis)
                        mergedItems[existingIdx] = existing.copy(name = betterName, quantityMillis = betterQty)
                    }
                    mergedItems += frame.items.drop(overlap)
                } else {
                    // Проверяем одиночный дубль на самом стыке (если в середине нового кадра 1 строка пересеклась)
                    val tailWindow = mergedItems.takeLast(3)
                    for (cand in frame.items) {
                        val isDupAtBoundary = mergedItems.size == tailWindow.size.coerceAtLeast(mergedItems.size) &&
                            tailWindow.any { itemsMatch(it, cand) } &&
                            frame.items.indexOf(cand) == 0
                        if (!isDupAtBoundary) {
                            mergedItems += cand
                        }
                    }
                }
            }

            for (adj in frame.adjustments) {
                val alreadyExists = mergedAdjustments.any {
                    it.kind == adj.kind && abs(it.amountMinor - adj.amountMinor) <= 2L
                }
                if (!alreadyExists) {
                    mergedAdjustments += adj
                }
            }
        }

        val expectedTotal = qrTotal ?: detectedTotal
        val computedTotal = mergedItems.sumOf { it.totalMinor } + mergedAdjustments.sumOf { it.amountMinor }
        val discrepancy = expectedTotal?.let { it - computedTotal }

        return ParsedReceipt(
            merchantName = merchant,
            purchasedAtMs = purchasedAt,
            items = mergedItems,
            adjustments = mergedAdjustments,
            detectedTotalMinor = detectedTotal,
            qrTotalMinor = qrTotal,
            expectedTotalMinor = expectedTotal,
            computedTotalMinor = computedTotal,
            discrepancyMinor = discrepancy,
            rawLines = allRawLines,
        )
    }

    /**
     * Ищет максимальное перекрытие `k` (суффикс [acc] == префикс [next]).
     */
    internal fun findOverlapLength(acc: List<ReceiptItemData>, next: List<ReceiptItemData>): Int {
        val maxK = minOf(acc.size, next.size, 8)
        for (k in maxK downTo 1) {
            var allMatch = true
            for (i in 0 until k) {
                if (!itemsMatch(acc[acc.size - k + i], next[i])) {
                    allMatch = false
                    break
                }
            }
            if (allMatch) return k
        }
        return 0
    }

    internal fun itemsMatch(a: ReceiptItemData, b: ReceiptItemData): Boolean {
        if (abs(a.totalMinor - b.totalMinor) > 2L) return false
        val na = normalizeForMatch(a.name)
        val nb = normalizeForMatch(b.name)
        if (na == nb) return true
        if (na.length >= 4 && nb.length >= 4 && (na.contains(nb) || nb.contains(na))) return true
        // Сходство по биграммам (устойчиво к 1–2 опечаткам термопринтера)
        val sim = diceSimilarity(na, nb)
        return sim >= 0.62
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^a-zа-я0-9]"), "")

    private fun diceSimilarity(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) return if (a == b) 1.0 else 0.0
        val ba = HashSet<String>()
        for (i in 0 until a.length - 1) ba += a.substring(i, i + 2)
        val bb = HashSet<String>()
        for (i in 0 until b.length - 1) bb += b.substring(i, i + 2)
        val inter = ba.count { it in bb }
        return (2.0 * inter) / (ba.size + bb.size)
    }
}
