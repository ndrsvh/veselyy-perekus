package com.razdeli.domain.balance

import com.razdeli.domain.crdt.ReceiptState

enum class ReceiptCategory(val emoji: String, val label: String) {
    FOOD("🍽️", "Кафе и еда"),
    BAR("🍻", "Бар и напитки"),
    GROCERIES("🛒", "Магазин и продукты"),
    TRANSPORT("🚕", "Такси и дорога"),
    STAY("🏠", "Жильё и аренда"),
    FUN("🎳", "Развлечения"),
    OTHER("🧾", "Прочее"),
}

data class CategorySpendingStat(
    val category: ReceiptCategory,
    val totalMinor: Long,
    val receiptsCount: Int,
    val percent: Int,
)

/**
 * 100% офлайн-классификатор чеков по названию заведения и позициям
 * для аналитики «Итоги компании» (без облаков и словарей в сети).
 */
object ReceiptCategorizer {

    private val TRANSPORT_KEYS = listOf(
        "такси", "taxi", "яндекс go", "uber", "бензин", "азс", "лукойл", "газпромнефть",
        "роснефть", "заправк", "билет", "ржд", "авиа", "поезд", "парковк", "проезд", "метро", "каршеринг", "делимобиль",
    )
    private val STAY_KEYS = listOf(
        "отель", "гостиниц", "хостел", "апартам", "квартир", "домик", "аренд", "бронь",
        "жиль", "кемпинг", "база отдыха", "саун", "бан", "hotel", "airbnb", "суточно",
    )
    private val FUN_KEYS = listOf(
        "кино", "театр", "боулинг", "бильярд", "каток", "квест", "концерт", "музей",
        "аквапарк", "билеты", "караоке", "кальян", "ps5", "клуб", "экскурс", "скипасс",
    )
    private val GROCERY_KEYS = listOf(
        "пятёрочк", "пятерочк", "магнит", "перекрёст", "перекрест", "лента", "вкусвилл",
        "ашан", "дикси", "самокат", "окей", "метро кэш", "красное", "к&б", "бристоль",
        "азбука вкуса", "спар", "spar", "супермаркет", "продукты", "рынок", "магазин", "fix price",
    )
    private val BAR_KEYS = listOf(
        "бар", "паб", "pub", "пив", "вино", "коктейл", "виски", "ром", "джин", "текил",
        "сидр", "эли", "крафт", "наливк", "рюмочн", "винотек", "кальянн", "алко",
    )
    private val FOOD_KEYS = listOf(
        "кафе", "ресторан", "пицц", "суши", "ролл", "хинкал", "хачапур", "шашлык", "бургер",
        "кофе", "кофейн", "столов", "пекарн", "кондитер", "rostic", "ростикс", "kfc",
        "вкусно", "мак", "додо", "шоколадниц", "теремок", "крошка", "шаурм", "доставк",
        "яндекс еда", "обед", "ужин", "завтрак", "бистро", "гриль", "стейк", "чай", "латте",
        "капучино", "салат", "суп", "паста", "десерт", "соус", "стрипс", "картофель",
    )

    fun categorize(receipt: ReceiptState): ReceiptCategory {
        val merchantText = receipt.merchantName.lowercase()
        val itemsText = receipt.items.joinToString(" ") { it.name.lowercase() }
        val combined = "$merchantText $itemsText"

        // Сначала проверяем специфические категории по названию заведения (самый точный сигнал)
        if (TRANSPORT_KEYS.any { merchantText.contains(it) }) return ReceiptCategory.TRANSPORT
        if (STAY_KEYS.any { merchantText.contains(it) }) return ReceiptCategory.STAY
        if (FUN_KEYS.any { merchantText.contains(it) }) return ReceiptCategory.FUN
        if (GROCERY_KEYS.any { merchantText.contains(it) }) return ReceiptCategory.GROCERIES
        if (BAR_KEYS.any { merchantText.contains(it) }) return ReceiptCategory.BAR
        if (FOOD_KEYS.any { merchantText.contains(it) }) return ReceiptCategory.FOOD

        // Если по названию не определилось — смотрим на содержимое позиций
        if (TRANSPORT_KEYS.any { combined.contains(it) }) return ReceiptCategory.TRANSPORT
        if (STAY_KEYS.any { combined.contains(it) }) return ReceiptCategory.STAY
        if (FUN_KEYS.any { combined.contains(it) }) return ReceiptCategory.FUN
        if (BAR_KEYS.any { combined.contains(it) }) return ReceiptCategory.BAR
        if (GROCERY_KEYS.any { combined.contains(it) }) return ReceiptCategory.GROCERIES
        if (FOOD_KEYS.any { combined.contains(it) }) return ReceiptCategory.FOOD

        return ReceiptCategory.OTHER
    }

    fun summarizeByCategory(receipts: Collection<ReceiptState>): List<CategorySpendingStat> {
        if (receipts.isEmpty()) return emptyList()
        val totalAll = receipts.sumOf { it.totalMinor }.coerceAtLeast(1L)
        return receipts
            .groupBy(::categorize)
            .map { (cat, list) ->
                val sum = list.sumOf { it.totalMinor }
                val pct = ((sum * 100.0) / totalAll).toInt().coerceIn(1, 100)
                CategorySpendingStat(
                    category = cat,
                    totalMinor = sum,
                    receiptsCount = list.size,
                    percent = pct,
                )
            }
            .sortedByDescending { it.totalMinor }
    }
}
