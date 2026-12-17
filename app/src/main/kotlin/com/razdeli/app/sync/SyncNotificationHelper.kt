package com.razdeli.app.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.razdeli.app.MainActivity
import com.razdeli.app.R
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.ReceiptState
import com.razdeli.domain.crdt.SettlementState
import com.razdeli.domain.money.MoneyMath

/**
 * Локальные уведомления о новых чеках и переводах от друзей (100% без бэкенда, по итогам E2EE-синка).
 */
object SyncNotificationHelper {

    const val CHANNEL_ID = "razdeli_sync_updates"
    const val EXTRA_OPEN_GROUP_ID = "razdeli_open_group_id"
    const val EXTRA_OPEN_RECEIPT_ID = "razdeli_open_receipt_id"
    const val EXTRA_OPEN_SETTLE = "razdeli_open_settle"
    const val ACTION_QUICK_SCAN = "com.razdeli.app.ACTION_QUICK_SCAN"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Обновления комнат",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Новые чеки и отмеченные переводы от друзей в «Весёлом перекусе»"
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyNewReceipt(context: Context, state: GroupState, receipt: ReceiptState) {
        if (!hasPermission(context)) return
        ensureChannel(context)
        val payer = state.members[receipt.paidByMemberId]?.displayName ?: "Друг"
        val title = "Новый чек в «${state.name.ifBlank { "Весёлом перекусе" }}»"
        val text = "$payer добавил(а) «${receipt.merchantName.ifBlank { "Чек" }}» на ${MoneyMath.formatRubles(receipt.totalMinor)}"

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_GROUP_ID, state.groupId)
            putExtra(EXTRA_OPEN_RECEIPT_ID, receipt.receiptId)
        }
        val pi = PendingIntent.getActivity(
            context,
            receipt.receiptId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        post(context, receipt.receiptId.hashCode(), title, text, pi)
    }

    fun notifyNewSettlement(context: Context, state: GroupState, settlement: SettlementState) {
        if (!hasPermission(context)) return
        ensureChannel(context)
        val from = state.members[settlement.fromMemberId]?.displayName ?: "Участник"
        val to = state.members[settlement.toMemberId]?.displayName ?: "Участник"
        val title = "Перевод в «${state.name.ifBlank { "Весёлом перекусе" }}»"
        val text = "$from → $to: ${MoneyMath.formatRubles(settlement.amountMinor)}"

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_GROUP_ID, state.groupId)
            putExtra(EXTRA_OPEN_SETTLE, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            settlement.settlementId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        post(context, settlement.settlementId.hashCode(), title, text, pi)
    }

    private fun post(
        context: Context,
        id: Int,
        title: String,
        text: String,
        contentIntent: PendingIntent,
    ) {
        runCatching {
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(contentIntent)
                .build()
            NotificationManagerCompat.from(context).notify(id, notif)
        }
    }
}
