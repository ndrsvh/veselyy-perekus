package com.razdeli.domain.ocr

import com.razdeli.domain.crdt.AdjustmentKind
import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.money.MoneyMath
import kotlin.math.abs
import kotlin.math.roundToLong

sealed interface ReconciliationSuggestion {
    val label: String

    data class FixItemPrice(
        val itemId: String,
        val newTotalMinor: Long,
        override val label: String,
    ) : ReconciliationSuggestion

    data class ApplyAdjustment(
        val title: String,
        val kind: AdjustmentKind,
        val amountMinor: Long,
        override val label: String,
    ) : ReconciliationSuggestion
}

/**
 * Умный алгоритм сверки распознанного чека с контрольной суммой (QR ФНС / ИТОГ).
 * Ищет конкретную причину расхождения: склеенные цифры OCR, пропущенный множитель (x2/x3),
 * сдвиг десятичной точки, скрытый сервисный сбор (5–15%) или скидку (5–30%).
 */
object ReceiptReconciler {

    private val COMMON_FEE_PERCENTS = listOf(5, 7, 10, 12, 15)
    private val COMMON_DISCOUNT_PERCENTS = listOf(5, 10, 15, 20, 25, 30)

    fun diagnose(
        items: List<ReceiptItemData>,
        adjustments: List<ReceiptAdjustmentData>,
        expectedTotalMinor: Long?,
    ): ReconciliationSuggestion? {
        if (expectedTotalMinor == null || expectedTotalMinor <= 0L || items.isEmpty()) return null
        val itemsSum = items.sumOf { it.totalMinor }
        val adjSum = adjustments.sumOf { it.amountMinor }
        val currentTotal = itemsSum + adjSum
        val diff = expectedTotalMinor - currentTotal
        if (diff == 0L) return null

        // 1. Позиций вышло БОЛЬШЕ, чем в чеке (diff < 0): проверяем склейку цифр или сдвиг точки в 1 позиции
        if (diff < 0L) {
            val excess = -diff
            for (item in items) {
                val needed = item.totalMinor - excess
                if (needed <= 0L) continue

                // Проверка на склеенный префикс (16163 -> 163)
                val fullStr = item.totalMinor.toString()
                val neededStr = needed.toString()
                if (fullStr.endsWith(neededStr) && fullStr.length - neededStr.length in 1..3) {
                    return ReconciliationSuggestion.FixItemPrice(
                        itemId = item.itemId,
                        newTotalMinor = needed,
                        label = "Исправить «${item.name.take(22)}» на ${MoneyMath.formatRubles(needed)}",
                    )
                }

                // Проверка на потерю десятичной точки (14700 -> 147.00 или x10)
                if (item.totalMinor == needed * 100L || item.totalMinor == needed * 10L) {
                    return ReconciliationSuggestion.FixItemPrice(
                        itemId = item.itemId,
                        newTotalMinor = needed,
                        label = "Точка в «${item.name.take(22)}»: исправить на ${MoneyMath.formatRubles(needed)}",
                    )
                }
            }

            // Проверка на круглый процент скидки по чеку (5%, 10%, 15%, 20%...)
            if (itemsSum > 0L) {
                for (pct in COMMON_DISCOUNT_PERCENTS) {
                    val expectedDiscount = (itemsSum * pct / 100.0).roundToLong()
                    if (abs(expectedDiscount - excess) <= 100L) {
                        return ReconciliationSuggestion.ApplyAdjustment(
                            title = "Скидка $pct%",
                            kind = AdjustmentKind.DISCOUNT,
                            amountMinor = adjSum - excess,
                            label = "Добавить скидку $pct% (${MoneyMath.formatRubles(-excess)})",
                        )
                    }
                }
            }

            return ReconciliationSuggestion.ApplyAdjustment(
                title = "Скидка по чеку",
                kind = AdjustmentKind.DISCOUNT,
                amountMinor = adjSum - excess,
                label = "Записать скидку ${MoneyMath.formatRubles(-excess)}",
            )
        }

        // 2. Позиций вышло МЕНЬШЕ, чем в чеке (diff > 0): проверяем пропущенный множитель (x2 / x3)
        for (item in items) {
            for (mult in 2..4) {
                if (item.totalMinor * (mult - 1) == diff) {
                    val newTotal = item.totalMinor * mult
                    return ReconciliationSuggestion.FixItemPrice(
                        itemId = item.itemId,
                        newTotalMinor = newTotal,
                        label = "«${item.name.take(20)}» ×$mult (${MoneyMath.formatRubles(newTotal)})",
                    )
                }
            }
        }

        // Проверка на сервисный сбор / чаевые (5%, 7%, 10%, 12%, 15%)
        if (itemsSum > 0L) {
            for (pct in COMMON_FEE_PERCENTS) {
                val expectedFee = (itemsSum * pct / 100.0).roundToLong()
                if (abs(expectedFee - diff) <= 100L) {
                    return ReconciliationSuggestion.ApplyAdjustment(
                        title = "Сервисный сбор $pct%",
                        kind = AdjustmentKind.SERVICE_FEE,
                        amountMinor = adjSum + diff,
                        label = "Добавить сбор $pct% (${MoneyMath.formatRubles(diff)})",
                    )
                }
            }
        }

        return ReconciliationSuggestion.ApplyAdjustment(
            title = "Доставка или сбор",
            kind = AdjustmentKind.DELIVERY,
            amountMinor = adjSum + diff,
            label = "В сбор ${MoneyMath.formatRubles(diff)}",
        )
    }
}
