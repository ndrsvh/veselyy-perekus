package com.razdeli.domain.ocr

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

data class FnsQrData(
    val totalMinor: Long,
    val purchasedAtMs: Long?,
    val fiscalDrive: String?,
    val fiscalDocument: String?,
    val fiscalSign: String?,
)

/**
 * Парсер российского фискального QR-кода ФНС.
 * Пример строки: t=20261214T1920&s=3450.00&fn=7281440500001234&i=12345&fp=987654321&n=1
 */
object FnsQrParser {
    private val FMT_WITH_SECONDS = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val FMT_NO_SECONDS = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm")

    fun parse(raw: String): FnsQrData? {
        if (!raw.contains("s=") || !raw.contains("fn=")) return null
        val params = raw.trim()
            .split('&')
            .mapNotNull { part ->
                val eq = part.indexOf('=')
                if (eq <= 0) null else part.substring(0, eq).lowercase() to part.substring(eq + 1)
            }
            .toMap()

        val sumStr = params["s"]?.replace(',', '.') ?: return null
        val sumRubles = sumStr.toDoubleOrNull() ?: return null
        val totalMinor = (sumRubles * 100.0).roundToLong()
        if (totalMinor <= 0L) return null

        val purchasedAtMs = params["t"]?.let(::parseFnsTimestamp)
        return FnsQrData(
            totalMinor = totalMinor,
            purchasedAtMs = purchasedAtMs,
            fiscalDrive = params["fn"],
            fiscalDocument = params["i"],
            fiscalSign = params["fp"],
        )
    }

    private fun parseFnsTimestamp(raw: String): Long? {
        val clean = raw.trim().uppercase()
        val ldt = runCatching { LocalDateTime.parse(clean, FMT_WITH_SECONDS) }
            .recoverCatching { LocalDateTime.parse(clean, FMT_NO_SECONDS) }
            .getOrNull() ?: return null
        return ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
