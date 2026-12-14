package com.razdeli.domain.money

import java.math.BigInteger
import java.security.MessageDigest
import kotlin.math.abs

/**
 * Детерминированная денежная арифметика в целых копейках (Long).
 * Плавающая точка для денежных расчётов не используется нигде.
 */
object MoneyMath {

    /**
     * Делит [totalMinor] (в копейках, может быть отрицательным для скидок)
     * между участниками согласно их положительным весам [weights]
     * по методу наибольших остатков (Гамильтона).
     *
     * Сумма возвращённых значений строго равна [totalMinor] (при наличии хотя бы одного веса > 0).
     * При равных дробных остатках порядок детерминируется хэшем SHA-256("$salt:$memberId"),
     * поэтому результат совпадает до копейки на всех устройствах.
     */
    fun splitByWeights(
        totalMinor: Long,
        weights: Map<String, Long>,
        salt: String,
    ): Map<String, Long> {
        val active = weights.entries.filter { it.value > 0L }
        if (active.isEmpty() || totalMinor == 0L) return emptyMap()

        val sign = if (totalMinor < 0L) -1L else 1L
        val absTotal = BigInteger.valueOf(totalMinor).abs()
        val weightSum = active.fold(BigInteger.ZERO) { acc, e -> acc + BigInteger.valueOf(e.value) }

        data class ShareCalc(
            val memberId: String,
            var base: Long,
            val remainder: BigInteger,
            val tieBreaker: ByteArray,
        )

        val calcs = active.map { (memberId, weight) ->
            val numerator = absTotal * BigInteger.valueOf(weight)
            val divAndRem = numerator.divideAndRemainder(weightSum)
            ShareCalc(
                memberId = memberId,
                base = divAndRem[0].longValueExact(),
                remainder = divAndRem[1],
                tieBreaker = sha256("$salt:$memberId"),
            )
        }

        val distributed = calcs.sumOf { it.base }
        val leftover = (absTotal.longValueExact() - distributed).toInt()

        if (leftover > 0) {
            val ordered = calcs.sortedWith { a, b ->
                val remCmp = b.remainder.compareTo(a.remainder)
                if (remCmp != 0) remCmp else compareBytesUnsigned(a.tieBreaker, b.tieBreaker)
            }
            for (i in 0 until leftover) {
                ordered[i].base += 1L
            }
        }

        return calcs.associate { it.memberId to (it.base * sign) }
    }

    /**
     * Форматирует сумму в копейках в читаемую строку рублей (без дробной части, если копейки == 0).
     */
    fun formatRubles(minor: Long, withSign: Boolean = false): String {
        if (minor == 0L) return "0\u00A0₽"
        val neg = minor < 0L
        val absMinor = abs(minor)
        val rubles = absMinor / 100L
        val kopecks = absMinor % 100L
        val rubFormatted = rubles.toString().reversed().chunked(3).joinToString("\u00A0").reversed()
        val body = if (kopecks == 0L) {
            "$rubFormatted\u00A0₽"
        } else {
            "$rubFormatted,${kopecks.toString().padStart(2, '0')}\u00A0₽"
        }
        return when {
            neg -> "−$body"
            withSign -> "+$body"
            else -> body
        }
    }

    internal fun sha256(input: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))

    internal fun sha256(input: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(input)

    private fun compareBytesUnsigned(a: ByteArray, b: ByteArray): Int {
        val minLen = minOf(a.size, b.size)
        for (i in 0 until minLen) {
            val ai = a[i].toInt() and 0xFF
            val bi = b[i].toInt() and 0xFF
            if (ai != bi) return ai - bi
        }
        return a.size - b.size
    }
}
