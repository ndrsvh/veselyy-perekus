package com.razdeli.domain.money

import java.math.BigDecimal
import java.math.RoundingMode

data class TravelCurrency(
    val code: String,
    val symbol: String,
    val labelRu: String,
    val defaultRateToRub: Double,
)

/**
 * Точная конвертация сумм иностранных чеков (поездки в Грузию, Турцию, Европу, Азию)
 * в целые копейки RUB через BigDecimal без float-погрешностей.
 */
object CurrencyConverter {

    val SUPPORTED: List<TravelCurrency> = listOf(
        TravelCurrency("RUB", "₽", "Рубли", 1.0),
        TravelCurrency("GEL", "₾", "Лари", 34.5),
        TravelCurrency("TRY", "₺", "Лиры", 2.7),
        TravelCurrency("EUR", "€", "Евро", 102.0),
        TravelCurrency("USD", "$", "Доллары", 94.0),
        TravelCurrency("THB", "฿", "Баты", 2.8),
        TravelCurrency("RSD", "дин", "Динары", 0.88),
        TravelCurrency("KZT", "₸", "Тенге", 0.19),
        TravelCurrency("AED", "AED", "Дирхамы", 25.6),
    )

    fun byCode(code: String): TravelCurrency =
        SUPPORTED.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SUPPORTED.first()

    /**
     * Переводит сумму в минорных единицах исходной валюты (`foreignMinor`, например 12000 = 120.00 ₾)
     * в целые копейки RUB по заданному курсу `rateToRub` (например 34.5).
     */
    fun convertMinorToRubMinor(foreignMinor: Long, rateToRub: Double): Long {
        if (foreignMinor == 0L || rateToRub <= 0.0) return 0L
        if (rateToRub == 1.0) return foreignMinor
        val amount = BigDecimal.valueOf(foreignMinor)
        val rate = BigDecimal.valueOf(rateToRub)
        return amount.multiply(rate).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    fun formatForeignAmount(foreignMinor: Long, currency: TravelCurrency): String {
        val rub = kotlin.math.abs(foreignMinor) / 100L
        val kop = kotlin.math.abs(foreignMinor) % 100L
        val sign = if (foreignMinor < 0L) "−" else ""
        val grouped = rub.toString().reversed().chunked(3).joinToString("\u00A0").reversed()
        val num = if (kop == 0L) grouped else "$grouped,${kop.toString().padStart(2, '0')}"
        return "$sign$num\u00A0${currency.symbol}"
    }
}
