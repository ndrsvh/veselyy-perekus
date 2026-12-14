package com.razdeli.domain.ocr

import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData

/**
 * Распознанный текстовый блок с координатами на изображении чека.
 */
data class OcrBox(
    val text: String,
    val xMin: Float,
    val yMin: Float,
    val xMax: Float,
    val yMax: Float,
    val confidence: Float = 1f,
) {
    val height: Float get() = (yMax - yMin).coerceAtLeast(1f)
    val yCenter: Float get() = (yMin + yMax) * 0.5f
}

data class ParsedReceipt(
    val merchantName: String,
    val purchasedAtMs: Long?,
    val items: List<ReceiptItemData>,
    val adjustments: List<ReceiptAdjustmentData>,
    val detectedTotalMinor: Long?,
    val qrTotalMinor: Long?,
    val expectedTotalMinor: Long?,
    val computedTotalMinor: Long,
    val discrepancyMinor: Long?,
    val rawLines: List<String>,
)

/**
 * Абстракция парсера чеков.
 * На старте используется чистая детерминированная реализация [HeuristicReceiptParser];
 * позже без изменения UI/домена можно подключить опциональный AI-fallback.
 */
interface ReceiptParser {
    fun parse(boxes: List<OcrBox>, qrData: FnsQrData? = null): ParsedReceipt
}
