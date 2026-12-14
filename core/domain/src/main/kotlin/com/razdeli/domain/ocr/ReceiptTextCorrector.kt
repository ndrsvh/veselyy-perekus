package com.razdeli.domain.ocr

/**
 * Умный пост-процессор кириллического OCR для российских чеков:
 * 1) Чинит смешанные латинские/кириллические омоглифы внутри русских слов (C/A/H/P/O/T/E/M/K/X/B).
 * 2) Чинит типичные сбои термопринтера («000» -> «ООО», «3 т» -> «3 шт», «3вервесс» -> «Эвервесс»).
 * 3) Срезает хвостовой налоговый/формульный мусор («22 00», «С А 33», одиночные висячие цифры).
 */
object ReceiptTextCorrector {

    private val LATIN_TO_CYRILLIC = mapOf(
        'A' to 'А', 'a' to 'а',
        'B' to 'В',
        'C' to 'С', 'c' to 'с',
        'E' to 'Е', 'e' to 'е',
        'H' to 'Н',
        'K' to 'К', 'k' to 'к',
        'M' to 'М',
        'O' to 'О', 'o' to 'о',
        'P' to 'Р', 'p' to 'р',
        'T' to 'Т',
        'X' to 'Х', 'x' to 'х',
        'y' to 'у',
    )

    private val WORD_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        Regex("""^\s*000\b""") to "ООО",
        Regex("""\b(\d+)\s+[тн]т?\b""", RegexOption.IGNORE_CASE) to "$1 шт",
        Regex("""\b[лп]?риг\b""", RegexOption.IGNORE_CASE) to "ОРИГ",
        Regex("""\bо\.5\b""", RegexOption.IGNORE_CASE) to "0.5",
        Regex("""\b[3з]вервесс\b""", RegexOption.IGNORE_CASE) to "Эвервесс",
        Regex("""^\s*5\s+Эвервесс""", RegexOption.IGNORE_CASE) to "0.5 Эвервесс",
        Regex("""\bстана\b""", RegexOption.IGNORE_CASE) to "Станд",
        Regex("""\bкарто[ое]ль\b""", RegexOption.IGNORE_CASE) to "Картофель",
        Regex("""\bври\b""", RegexOption.IGNORE_CASE) to "фри",
        Regex("""\bкрыл[нй][иы]к?и?\b""", RegexOption.IGNORE_CASE) to "крылышки",
        Regex("""\b(?:срнй|гирни)\b""", RegexOption.IGNORE_CASE) to "Сырный",
        Regex("""\b(?:еролл|шеролл)\b""", RegexOption.IGNORE_CASE) to "Шефролл",
        Regex("""\bдхуниор\b""", RegexOption.IGNORE_CASE) to "Джуниор",
        Regex("""\bчерний\b""", RegexOption.IGNORE_CASE) to "Чёрный",
        Regex("""\bстрипс\b""", RegexOption.IGNORE_CASE) to "Стрипсы",
        Regex("""\bкур\s+фил\b""", RegexOption.IGNORE_CASE) to "кур. филе",
    )

    // Хвостовой мусор от колонки НДС/формул ("22 00", "С А 33", "C A 33", "АС 10", одиночная цифра)
    private val TRAILING_JUNK_REGEX = Regex(
        """(?:\s+(?:[cс]\s+[aа]|[aа]\s+[cс]|сл\s+[aа]|[aа][cс]|[hн][cс]|ндс|hac|hdc)\s*\d*|\s+(?:10|20|22)\s+00|\s+\d{1,2}\s*)$""",
        RegexOption.IGNORE_CASE,
    )

    fun cleanItemName(raw: String): String {
        var s = raw.trim().replace(Regex("""\s+"""), " ")
        if (s.isEmpty()) return s

        // 1. Заменяем латинские омоглифы внутри слов, содержащих кириллицу
        s = s.split(' ').joinToString(" ") { token ->
            fixTokenHomoglyphs(token)
        }

        // 2. Типичные исправления термопринтера
        for ((pattern, replacement) in WORD_REPLACEMENTS) {
            s = pattern.replace(s, replacement)
        }

        // 3. Срезаем случайный хвостовой мусор от НДС/количеств (но не трогаем "0,5 л", "6 шт", "№ 1")
        repeat(2) {
            val lower = s.lowercase()
            if (!lower.endsWith(" шт") && !lower.endsWith(" л") && !lower.endsWith(" мл") && !lower.endsWith(" г") && !lower.contains("№")) {
                val next = TRAILING_JUNK_REGEX.replace(s, "").trim()
                if (next.length >= 4 && next.any { it.isLetter() }) {
                    s = next
                }
            }
        }

        // 4. Выравниваем случайный смешанный регистр внутри слова ("кУр" -> "кур", "Фил" -> "фил")
        s = s.split(' ').mapIndexed { idx, word ->
            if (word.length >= 3 && word.any { it.isLowerCase() } && word.drop(1).any { it.isUpperCase() }) {
                if (idx == 0) word.lowercase().replaceFirstChar { it.uppercase() } else word.lowercase()
            } else {
                word
            }
        }.joinToString(" ")

        return s.trim(' ', '-', '—', '=', ':', ';', ',')
    }

    fun normalizeHeaderLine(raw: String): String {
        var s = raw.trim().replace(Regex("""\s+"""), " ")
        if (s.startsWith("000 ") || s.startsWith("О00 ") || s.startsWith("0О0 ")) {
            s = "ООО " + s.substring(4)
        }
        return s
    }

    private fun fixTokenHomoglyphs(token: String): String {
        val hasCyrillic = token.any { it in 'А'..'я' || it == 'Ё' || it == 'ё' }
        if (!hasCyrillic) return token
        val sb = StringBuilder(token.length)
        for (i in token.indices) {
            val c = token[i]
            val mapped = LATIN_TO_CYRILLIC[c]
            if (mapped != null) {
                sb.append(mapped)
            } else if (c == '3' && i == 0 && token.length >= 4 && token[1] in 'а'..'я') {
                sb.append('Э')
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }
}
