package com.razdeli.domain.ocr

import com.razdeli.domain.crdt.AdjustmentKind
import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.SplitMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Парсер строгого JSON-ответа от локальной мультимодальной модели (Gemma 4 E2B / VLM).
 * Все денежные суммы переводятся в целые копейки через BigDecimal без float-погрешностей.
 */
object VlmReceiptJsonParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** JSON Schema для constrained decoding (ResponseFormat.json) в LiteRT-LM. */
    const val RECEIPT_JSON_SCHEMA: String = """{
  "type": "object",
  "properties": {
    "merchant": { "type": "string" },
    "items": {
      "type": "array",
      "items": {
        "type": "object",
        "properties": {
          "name": { "type": "string" },
          "qty": { "type": "number" },
          "total": { "type": "number" }
        },
        "required": ["name", "total"]
      }
    },
    "adjustments": {
      "type": "array",
      "items": {
        "type": "object",
        "properties": {
          "name": { "type": "string" },
          "kind": { "type": "string", "enum": ["DELIVERY", "SERVICE_FEE", "TIP", "DISCOUNT"] },
          "amount": { "type": "number" }
        },
        "required": ["name", "amount"]
      }
    },
    "total": { "type": "number" }
  },
  "required": ["merchant", "items"]
}"""

    fun parse(
        rawModelOutput: String,
        qrData: FnsQrData? = null,
        rawOcrLines: List<String> = emptyList(),
    ): ParsedReceipt? {
        val jsonText = extractJsonObject(rawModelOutput) ?: return null
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null

        val merchant = root.stringField("merchant")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: "Чек"

        val items = mutableListOf<ReceiptItemData>()
        val itemsArr = root["items"] as? JsonArray
        itemsArr?.forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val name = obj.stringField("name")?.trim().orEmpty()
            val totalMinor = obj.moneyMinorField("total")
                ?: obj.moneyMinorField("price")
                ?: obj.moneyMinorField("sum")
                ?: return@forEach
            if (name.isEmpty() || totalMinor <= 0L) return@forEach
            val qty = obj.doubleField("qty")
                ?: obj.doubleField("quantity")
                ?: 1.0
            var qtyMillis = (qty * 1000.0).roundToInt().coerceAtLeast(1)
            var cleanName = name
            // Страховка: если VLM забыла вытащить qty и оставила "×2" или "(2 шт)" в названии
            if (qtyMillis == 1000) {
                val (extracted, inferredQty) = HeuristicReceiptParser.extractNameAndQuantity(name, totalMinor)
                if (inferredQty > 1000 && extracted.any { it.isLetter() }) {
                    cleanName = extracted
                    qtyMillis = inferredQty
                }
            }
            items += ReceiptItemData(
                itemId = UUID.randomUUID().toString(),
                name = cleanName,
                quantityMillis = qtyMillis,
                totalMinor = totalMinor,
            )
        }

        val adjustments = mutableListOf<ReceiptAdjustmentData>()
        val adjArr = root["adjustments"] as? JsonArray
        adjArr?.forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val name = obj.stringField("name")?.trim().orEmpty().ifEmpty { "Сбор / скидка" }
            val rawMinor = obj.moneyMinorField("amount") ?: obj.moneyMinorField("total") ?: return@forEach
            if (rawMinor == 0L) return@forEach
            val kindStr = obj.stringField("kind")?.uppercase().orEmpty()
            val kind = when {
                kindStr.contains("DISCOUNT") || name.lowercase().contains("скидк") || name.lowercase().contains("промо") || rawMinor < 0L -> AdjustmentKind.DISCOUNT
                kindStr.contains("TIP") || name.lowercase().contains("чаев") -> AdjustmentKind.TIP
                kindStr.contains("SERVICE") || name.lowercase().contains("сервис") || name.lowercase().contains("обслуж") -> AdjustmentKind.SERVICE_FEE
                else -> AdjustmentKind.DELIVERY
            }
            val signedMinor = if (kind == AdjustmentKind.DISCOUNT) -abs(rawMinor) else abs(rawMinor)
            adjustments += ReceiptAdjustmentData(
                adjustmentId = UUID.randomUUID().toString(),
                kind = kind,
                title = name,
                amountMinor = signedMinor,
                splitMode = SplitMode.PROPORTIONAL,
            )
        }

        if (items.isEmpty() && adjustments.isEmpty()) return null

        val modelTotalMinor = root.moneyMinorField("total")?.takeIf { it > 0L }
        val computedTotal = items.sumOf { it.totalMinor } + adjustments.sumOf { it.amountMinor }
        val expectedTotal = qrData?.totalMinor ?: modelTotalMinor
        val discrepancy = expectedTotal?.let { it - computedTotal }

        return ParsedReceipt(
            merchantName = merchant,
            purchasedAtMs = qrData?.purchasedAtMs,
            items = items,
            adjustments = adjustments,
            detectedTotalMinor = modelTotalMinor,
            qrTotalMinor = qrData?.totalMinor,
            expectedTotalMinor = expectedTotal,
            computedTotalMinor = computedTotal,
            discrepancyMinor = discrepancy,
            rawLines = rawOcrLines,
        )
    }

    /** Извлекает первый сбалансированный JSON-объект `{ ... }` из вывода модели (убирая markdown-блоки и пояснения). */
    internal fun extractJsonObject(raw: String): String? {
        val cleaned = raw
            .replace(Regex("""```(?:json)?\s*""", RegexOption.IGNORE_CASE), "")
            .replace("```", "")
            .trim()
        val start = cleaned.indexOf('{')
        if (start < 0) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until cleaned.length) {
            val c = cleaned[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return cleaned.substring(start, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun JsonObject.stringField(key: String): String? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return prim.contentOrNull
    }

    private fun JsonObject.doubleField(key: String): Double? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return prim.contentOrNull?.replace(',', '.')?.trim()?.toDoubleOrNull()
    }

    private fun JsonObject.moneyMinorField(key: String): Long? {
        val elem: JsonElement = this[key] ?: return null
        val prim = elem as? JsonPrimitive ?: return null
        val raw = prim.contentOrNull
            ?.replace('\u00A0', ' ')
            ?.replace(" ", "")
            ?.replace('−', '-')
            ?.replace(',', '.')
            ?.replace(Regex("""[₽рp]""", RegexOption.IGNORE_CASE), "")
            ?.trim()
            ?: return null
        if (raw.isEmpty()) return null
        return runCatching {
            BigDecimal(raw)
                .multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }.getOrNull()
    }
}
