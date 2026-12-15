package com.razdeli.app.sync

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent

/**
 * Умный запуск банковского приложения для быстрого СБП-перевода:
 * сначала копирует телефон получателя в буфер, затем пытается открыть банк отправителя,
 * банк получателя или любое установленное российское банковское приложение.
 */
object BankAppLauncher {

    data class BankEntry(
        val displayName: String,
        val keywords: List<String>,
        val packageNames: List<String>,
    )

    val KNOWN_BANKS: List<BankEntry> = listOf(
        BankEntry("Т-Банк", listOf("т-банк", "тбанк", "тиньк", "tbank", "tinkoff"), listOf("com.idamob.tinkoff.android")),
        BankEntry("Сбер", listOf("сбер", "sber"), listOf("ru.sberbankmobile")),
        BankEntry("Альфа", listOf("альфа", "alfa"), listOf("ru.alfabank.mobile.android")),
        BankEntry("ВТБ", listOf("втб", "vtb"), listOf("ru.vtb24.mobilebanking.android")),
        BankEntry("Озон Банк", listOf("озон", "ozon"), listOf("ru.ozon.fintech.finance")),
        BankEntry("Яндекс Пэй", listOf("яндекс", "yandex"), listOf("com.yandex.bank")),
        BankEntry("Райффайзен", listOf("райф", "raif"), listOf("ru.raiffeisennews")),
        BankEntry("Газпромбанк", listOf("газпром", "gpb"), listOf("ru.gazprombank.android.mobilebank.app")),
        BankEntry("Совкомбанк", listOf("совком", "халва", "halva"), listOf("ru.sovcomcard.halva.v1")),
    )

    data class LaunchResult(
        val launched: Boolean,
        val bankName: String?,
    )

    fun copyAndOpenBank(
        context: Context,
        phoneOrBadge: String,
        recipientName: String,
        preferredSenderBank: String?,
        recipientBank: String?,
    ): LaunchResult {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("СБП $recipientName", phoneOrBadge))

        val pm = context.packageManager
        val candidates = LinkedHashSet<BankEntry>()

        // 1. Сначала банк самого отправителя (откуда он обычно переводит по СБП)
        findBankEntry(preferredSenderBank)?.let { candidates += it }
        // 2. Затем банк получателя (удобно для внутрибанковского перевода)
        findBankEntry(recipientBank)?.let { candidates += it }
        // 3. Затем любые установленные банки из списка
        candidates.addAll(KNOWN_BANKS)

        for (bank in candidates) {
            for (pkg in bank.packageNames) {
                val launch = pm.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val ok = runCatching { context.startActivity(launch) }.isSuccess
                    if (ok) {
                        return LaunchResult(launched = true, bankName = bank.displayName)
                    }
                }
            }
        }
        return LaunchResult(launched = false, bankName = null)
    }

    private fun findBankEntry(bankName: String?): BankEntry? {
        val norm = bankName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return KNOWN_BANKS.firstOrNull { entry ->
            entry.keywords.any { kw -> norm.contains(kw) }
        }
    }
}
