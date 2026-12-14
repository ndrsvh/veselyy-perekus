package com.razdeli.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyMathTest {

    @Test
    fun `split 100 rubles equally among three preserves every kopeck`() {
        val weights = mapOf("andrey" to 1L, "dima" to 1L, "katya" to 1L)
        val result = MoneyMath.splitByWeights(10_000L, weights, salt = "r1:i1")

        assertEquals(3, result.size)
        assertEquals(10_000L, result.values.sum())
        assertEquals(listOf(3_333L, 3_333L, 3_334L), result.values.sorted())
    }

    @Test
    fun `split is deterministic regardless of map insertion order`() {
        val w1 = linkedMapOf("a" to 1L, "b" to 1L, "c" to 1L, "d" to 1L)
        val w2 = linkedMapOf("d" to 1L, "b" to 1L, "a" to 1L, "c" to 1L)

        val r1 = MoneyMath.splitByWeights(10_003L, w1, salt = "receipt:item")
        val r2 = MoneyMath.splitByWeights(10_003L, w2, salt = "receipt:item")

        assertEquals(r1, r2)
        assertEquals(10_003L, r1.values.sum())
    }

    @Test
    fun `negative discount splits accurately and sums to original`() {
        val weights = mapOf("andrey" to 2L, "dima" to 1L, "katya" to 1L)
        val result = MoneyMath.splitByWeights(-10_001L, weights, salt = "discount")

        assertEquals(-10_001L, result.values.sum())
        assertTrue(result.values.all { it < 0L })
    }

    @Test
    fun `large amounts do not overflow long multiplication`() {
        val weights = mapOf("a" to 10_000_000_000L, "b" to 20_000_000_000L)
        val result = MoneyMath.splitByWeights(900_000_000_000L, weights, salt = "big")

        assertEquals(300_000_000_000L, result["a"])
        assertEquals(600_000_000_000L, result["b"])
    }

    @Test
    fun `formatRubles formats whole and fractional kopecks cleanly`() {
        assertEquals("0\u00A0₽", MoneyMath.formatRubles(0))
        assertEquals("1\u00A0850\u00A0₽", MoneyMath.formatRubles(185_000))
        assertEquals("+1\u00A0850\u00A0₽", MoneyMath.formatRubles(185_000, withSign = true))
        assertEquals("−2\u00A0430,50\u00A0₽", MoneyMath.formatRubles(-243_050, withSign = true))
    }
}
