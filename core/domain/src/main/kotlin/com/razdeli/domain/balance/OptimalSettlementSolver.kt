package com.razdeli.domain.balance

/**
 * Точный алгоритм минимизации числа переводов в группе.
 *
 * Теорема: если разбить N участников с ненулевыми балансами на максимальное число K
 * непересекающихся подмножеств с нулевой суммой, то минимально возможное число
 * переводов во всей группе равно строго N − K.
 *
 * Для N <= 16 решает задачу точно через битовую маску DP (O(N * 2^N), < 1 мс),
 * для больших групп откатывается к детерминированному жадному сопоставлению.
 */
object OptimalSettlementSolver {

    private const val EXACT_LIMIT = 16

    fun solve(balances: Map<String, Long>): List<TransferSuggestion> {
        val nonZero = balances.entries
            .filter { it.value != 0L }
            .sortedWith(compareByDescending<Map.Entry<String, Long>> { kotlin.math.abs(it.value) }.thenBy { it.key })

        if (nonZero.size <= 1) return emptyList()
        if (nonZero.size > EXACT_LIMIT) {
            return solveGreedy(nonZero.associate { it.key to it.value })
        }

        val n = nonZero.size
        val ids = Array(n) { nonZero[it].key }
        val vals = LongArray(n) { nonZero[it].value }
        val totalMasks = 1 shl n

        // Сумма балансов для каждого подмножества
        val subsetSum = LongArray(totalMasks)
        for (mask in 1 until totalMasks) {
            val lsb = mask and -mask
            val bit = Integer.numberOfTrailingZeros(lsb)
            subsetSum[mask] = subsetSum[mask xor lsb] + vals[bit]
        }

        // Инвариант: полная сумма должна быть 0; если по какой-то причине нет — жадный фоллбэк
        val fullMask = totalMasks - 1
        if (subsetSum[fullMask] != 0L) {
            return solveGreedy(nonZero.associate { it.key to it.value })
        }

        // Находим минимальные (неразложимые) подмножества с нулевой суммой
        // dp[mask] = макс. число непересекающихся нулевых подмножеств, покрывающих mask (-1 если нельзя)
        val dp = IntArray(totalMasks) { -1 }
        val parentSub = IntArray(totalMasks) { 0 }
        dp[0] = 0

        for (mask in 1 until totalMasks) {
            if (subsetSum[mask] != 0L) continue
            // По умолчанию само множество mask — 1 нулевое подмножество
            var bestCount = 1
            var bestSub = mask

            // Фиксируем младший бит, чтобы не перебирать симметричные разбиения дважды
            val lsb = mask and -mask
            var sub = (mask - 1) and mask
            while (sub > 0) {
                if ((sub and lsb) != 0 && subsetSum[sub] == 0L) {
                    val rest = mask xor sub
                    val restCount = dp[rest]
                    if (restCount > 0 && 1 + restCount > bestCount) {
                        bestCount = 1 + restCount
                        bestSub = sub
                    }
                }
                sub = (sub - 1) and mask
            }
            dp[mask] = bestCount
            parentSub[mask] = bestSub
        }

        // Восстанавливаем оптимальные непересекающиеся нулевые подгруппы и внутри каждой строим дерево переводов
        val result = mutableListOf<TransferSuggestion>()
        var cur = fullMask
        while (cur > 0) {
            val sub = parentSub[cur].takeIf { it != 0 } ?: cur
            val subMap = LinkedHashMap<String, Long>()
            for (i in 0 until n) {
                if ((sub and (1 shl i)) != 0) {
                    subMap[ids[i]] = vals[i]
                }
            }
            result += solveGreedy(subMap)
            cur = cur xor sub
        }

        return result.sortedWith(
            compareByDescending<TransferSuggestion> { it.amountMinor }
                .thenBy { it.fromMemberId }
                .thenBy { it.toMemberId }
        )
    }

    internal fun solveGreedy(balances: Map<String, Long>): List<TransferSuggestion> {
        data class Entry(val memberId: String, var amount: Long)

        val debtors = balances.entries
            .filter { it.value < 0L }
            .map { Entry(it.key, -it.value) }
            .sortedWith(compareByDescending<Entry> { it.amount }.thenBy { it.memberId })

        val creditors = balances.entries
            .filter { it.value > 0L }
            .map { Entry(it.key, it.value) }
            .sortedWith(compareByDescending<Entry> { it.amount }.thenBy { it.memberId })

        val result = mutableListOf<TransferSuggestion>()
        var i = 0
        var j = 0
        while (i < debtors.size && j < creditors.size) {
            val d = debtors[i]
            val c = creditors[j]
            val amount = minOf(d.amount, c.amount)
            if (amount > 0L) {
                result += TransferSuggestion(
                    fromMemberId = d.memberId,
                    toMemberId = c.memberId,
                    amountMinor = amount,
                )
            }
            d.amount -= amount
            c.amount -= amount
            if (d.amount == 0L) i++
            if (c.amount == 0L) j++
        }
        return result
    }
}
