package com.razdeli.domain.balance

import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.ReceiptState
import kotlin.math.exp

data class ItemHabitPrediction(
    val itemId: String,
    val suggestedMemberIds: Set<String>,
    val isSharedForAll: Boolean,
    val confidence: Float,
    val reason: String,
)

/**
 * Умный офлайн-предиктор «кто обычно берёт это блюдо» на основе локальной истории чеков группы.
 * Использует нормализацию названий, Jaccard-сходство токенов и экспоненциальное затухание по давности.
 */
object HabitPredictor {

    private val NOISE_TOKENS = setOf(
        "шт", "мл", "л", "кг", "гр", "г", "см", "порц", "порция",
        "станд", "больш", "мал", "средн", "мини", "ориг", "со", "без", "для", "по",
    )

    private val SHARED_KEYWORDS = listOf(
        "пицц", "сет ", "ассорти", "на компанию", "графин", "кувшин", "лимонад 1", "чайник",
    )

    fun predictForReceipt(
        state: GroupState,
        targetReceipt: ReceiptState,
        presentMemberIds: Set<String> = emptySet(),
    ): List<ItemHabitPrediction> {
        val activePool = if (presentMemberIds.isNotEmpty()) {
            presentMemberIds.filter { it in state.members }.toSet()
        } else {
            state.members.keys
        }
        if (activePool.isEmpty()) return emptyList()

        val pastReceipts = state.receipts.values
            .filter { it.receiptId != targetReceipt.receiptId }
            .sortedByDescending { it.purchasedAtMs }

        if (pastReceipts.isEmpty()) return emptyList()

        data class HistoricalDish(
            val normalized: String,
            val tokens: Set<String>,
            val sharers: Set<String>,
            val recencyWeight: Double,
        )

        val history = mutableListOf<HistoricalDish>()
        pastReceipts.forEachIndexed { idx, rec ->
            // Свежие чеки имеют больший вес, старые плавно затухают
            val weight = exp(-idx * 0.12)
            for (item in rec.items) {
                val sharers = rec.sharesByItemId[item.itemId]
                    .orEmpty()
                    .filterValues { it > 0 }
                    .keys
                    .filter { it in activePool }
                    .toSet()
                if (sharers.isEmpty()) continue
                val norm = normalizeDishName(item.name)
                val tokens = tokenize(norm)
                if (tokens.isEmpty()) continue
                history += HistoricalDish(norm, tokens, sharers, weight)
            }
        }

        if (history.isEmpty()) return emptyList()

        val predictions = mutableListOf<ItemHabitPrediction>()
        for (item in targetReceipt.items) {
            val alreadyAssigned = targetReceipt.sharesByItemId[item.itemId]
                .orEmpty()
                .any { it.value > 0 }
            if (alreadyAssigned) continue

            val norm = normalizeDishName(item.name)
            val tokens = tokenize(norm)
            if (tokens.isEmpty()) continue

            val memberScores = HashMap<String, Double>()
            var sharedVotes = 0.0
            var soloVotes = 0.0
            var matchWeightSum = 0.0
            var matchCount = 0

            for (h in history) {
                val sim = similarity(norm, tokens, h.normalized, h.tokens)
                if (sim < 0.45) continue
                val w = sim * h.recencyWeight
                matchWeightSum += w
                matchCount++
                if (h.sharers.size >= 2 && h.sharers.size >= (activePool.size + 1) / 2) {
                    sharedVotes += w
                } else {
                    soloVotes += w
                }
                val perPerson = w / h.sharers.size
                for (mId in h.sharers) {
                    memberScores[mId] = (memberScores[mId] ?: 0.0) + perPerson
                }
            }

            if (matchCount == 0 || matchWeightSum < 0.45) {
                // Подсказка по ключевым словам для заведомо общих блюд
                val low = item.name.lowercase()
                if (activePool.size >= 2 && SHARED_KEYWORDS.any { low.contains(it) }) {
                    predictions += ItemHabitPrediction(
                        itemId = item.itemId,
                        suggestedMemberIds = activePool,
                        isSharedForAll = true,
                        confidence = 0.62f,
                        reason = "Похоже на общее блюдо",
                    )
                }
                continue
            }

            // Если исторически это блюдо чаще брали на компанию
            if (sharedVotes > soloVotes * 1.15 && activePool.size >= 2) {
                predictions += ItemHabitPrediction(
                    itemId = item.itemId,
                    suggestedMemberIds = activePool,
                    isSharedForAll = true,
                    confidence = (sharedVotes / (sharedVotes + soloVotes)).toFloat().coerceIn(0.55f, 0.96f),
                    reason = "Обычно берёте на всех",
                )
                continue
            }

            val topEntry = memberScores.entries.maxByOrNull { it.value } ?: continue
            val totalScore = memberScores.values.sum().coerceAtLeast(0.001)
            val dominance = (topEntry.value / totalScore).toFloat()
            if (dominance >= 0.58f) {
                val memberName = state.members[topEntry.key]?.displayName ?: "Участник"
                predictions += ItemHabitPrediction(
                    itemId = item.itemId,
                    suggestedMemberIds = setOf(topEntry.key),
                    isSharedForAll = false,
                    confidence = dominance.coerceIn(0.58f, 0.98f),
                    reason = "$memberName обычно берёт это",
                )
            }
        }

        return predictions
    }

    internal fun normalizeDishName(raw: String): String = raw
        .lowercase()
        .replace('ё', 'е')
        .replace(Regex("""\b\d+(?:[.,]\d+)?\s*(?:шт|мл|л|кг|гр|г|см)\b"""), " ")
        .replace(Regex("""[^а-яa-z0-9\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    internal fun tokenize(normalized: String): Set<String> = normalized
        .split(' ')
        .asSequence()
        .filter { it.length >= 3 && it !in NOISE_TOKENS && !it.all(Char::isDigit) }
        .map { if (it.length > 5) it.substring(0, it.length - 1) else it }
        .toSet()

    private fun similarity(n1: String, t1: Set<String>, n2: String, t2: Set<String>): Double {
        if (n1 == n2) return 1.0
        val inter = t1.intersect(t2).size
        if (inter == 0) return 0.0
        val union = t1.union(t2).size
        return inter.toDouble() / union.toDouble()
    }
}
