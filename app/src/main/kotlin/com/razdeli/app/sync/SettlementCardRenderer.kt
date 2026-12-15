package com.razdeli.app.sync

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.razdeli.app.data.AvatarSpec
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.balance.ShareSummaryFormatter
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.money.MoneyMath
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Генерирует красивую высококонтрастную PNG-карточку итогов взаиморасчётов в стиле Apple Wallet × Revolut Ultra
 * для отправки картинкой в Telegram / WhatsApp вместо сухого текста.
 */
object SettlementCardRenderer {

    fun renderAndShare(
        context: Context,
        state: GroupState,
        summary: BalanceSummary,
        roundTo10: Boolean,
        darkTheme: Boolean,
    ) {
        val uri = renderToShareUri(context, state, summary, roundTo10, darkTheme) ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "Итоги комнаты «${state.name.ifBlank { "Весёлый перекус" }}»",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Отправить карточку итогов"))
    }

    fun renderToShareUri(
        context: Context,
        state: GroupState,
        summary: BalanceSummary,
        roundTo10: Boolean,
        darkTheme: Boolean,
    ): Uri? = runCatching {
        val transfers = summary.minimalTransfers
        val width = 1080
        val pad = 64f
        val rowH = 148f
        val headerH = 340f
        val footerH = 110f
        val rowsBlockH = if (transfers.isEmpty()) 180f else transfers.size * rowH + 24f
        val height = (headerH + rowsBlockH + footerH + 64f).toInt().coerceIn(640, 2600)

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val bgColor = if (darkTheme) Color.parseColor("#000000") else Color.parseColor("#F4F4F6")
        val cardColor = if (darkTheme) Color.parseColor("#111113") else Color.parseColor("#FFFFFF")
        val borderColor = if (darkTheme) Color.argb(36, 255, 255, 255) else Color.argb(24, 9, 9, 11)
        val fgColor = if (darkTheme) Color.parseColor("#FAFAFA") else Color.parseColor("#09090B")
        val mutedColor = if (darkTheme) Color.parseColor("#A1A1AA") else Color.parseColor("#64646E")
        val accentPos = if (darkTheme) Color.parseColor("#22C55E") else Color.parseColor("#15803D")

        c.drawColor(bgColor)

        val boldType = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val normalType = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 30f
            typeface = boldType
            letterSpacing = 0.08f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            textSize = 56f
            typeface = boldType
        }
        val bigSumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            textSize = 74f
            typeface = boldType
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 32f
            typeface = normalType
        }

        val dateStr = SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru")).format(Date())
        val totalSpent = state.receipts.values.sumOf { it.totalMinor }
        val totalTransfersMinor = transfers.sumOf { t ->
            if (roundTo10) ShareSummaryFormatter.roundMinorTo10Rubles(t.amountMinor) else t.amountMinor
        }

        var y = 104f
        c.drawText("ВЕСЁЛЫЙ ПЕРЕКУС", pad, y, labelPaint)
        val dateW = subPaint.measureText(dateStr)
        c.drawText(dateStr, width - pad - dateW, y, subPaint)

        y += 72f
        c.drawText(state.name.ifBlank { "Наша компания" }, pad, y, titlePaint)

        y += 96f
        val heroText = if (transfers.isEmpty()) "Все в расчёте" else MoneyMath.formatRubles(totalTransfersMinor)
        c.drawText(heroText, pad, y, bigSumPaint)

        y += 46f
        val metaLine = "Всего чеков: ${state.receipts.size}, бюджет ${MoneyMath.formatRubles(totalSpent)}"
        c.drawText(metaLine, pad, y, subPaint)

        y += 54f
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardColor }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            textSize = 38f
            typeface = boldType
        }
        val amtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            textSize = 42f
            typeface = boldType
            textAlign = Paint.Align.RIGHT
        }
        val sbpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentPos
            textSize = 28f
            typeface = normalType
        }

        if (transfers.isEmpty()) {
            val rect = RectF(pad, y, width - pad, y + 150f)
            c.drawRoundRect(rect, 36f, 36f, cardPaint)
            c.drawRoundRect(rect, 36f, 36f, strokePaint)
            c.drawText("Никто никому ничего не должен", pad + 36f, y + 90f, namePaint)
            y += 180f
        } else {
            for (t in transfers) {
                val from = state.members[t.fromMemberId]
                val to = state.members[t.toMemberId]
                val fromName = from?.displayName ?: "Участник"
                val toName = to?.displayName ?: "Участник"
                val amt = if (roundTo10) ShareSummaryFormatter.roundMinorTo10Rubles(t.amountMinor) else t.amountMinor
                val sbpInfo = to?.avatarColorHex?.let { AvatarSpec.parse(it).formatSbpBadge() }

                val rect = RectF(pad, y, width - pad, y + rowH - 22f)
                c.drawRoundRect(rect, 34f, 34f, cardPaint)
                c.drawRoundRect(rect, 34f, 34f, strokePaint)

                val lineY = if (sbpInfo != null) y + 58f else y + 76f
                c.drawText("$fromName → $toName", pad + 34f, lineY, namePaint)
                c.drawText(MoneyMath.formatRubles(amt), width - pad - 34f, lineY + 2f, amtPaint)
                if (sbpInfo != null) {
                    c.drawText("СБП: $sbpInfo", pad + 34f, lineY + 42f, sbpPaint)
                }
                y += rowH
            }
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 26f
            typeface = normalType
        }
        val footerText = if (roundTo10) {
            "Суммы округлены до 10 ₽, минимальное число переводов"
        } else {
            "Точный расчёт до копейки, минимальное число переводов"
        }
        c.drawText(footerText, pad, height - 52f, footerPaint)

        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
        val file = File(dir, "perekus_summary_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()

        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
}
