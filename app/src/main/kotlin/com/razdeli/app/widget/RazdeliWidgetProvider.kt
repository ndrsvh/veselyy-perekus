package com.razdeli.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.razdeli.app.MainActivity
import com.razdeli.app.R
import com.razdeli.app.data.RazdeliDatabaseHelper
import com.razdeli.app.sync.SyncNotificationHelper
import com.razdeli.domain.balance.BalanceCalculator
import com.razdeli.domain.crdt.GroupStateReducer
import com.razdeli.domain.money.MoneyMath

/**
 * Монохромный виджет рабочего стола Android в стиле Apple Wallet:
 * показывает активную комнату, баланс пользователя, следующего плательщика и кнопку «Скан» в один тап.
 */
class RazdeliWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val mgr = AppWidgetManager.getInstance(appContext)
                val ids = mgr.getAppWidgetIds(ComponentName(appContext, RazdeliWidgetProvider::class.java))
                if (ids.isEmpty()) return
                for (id in ids) {
                    updateWidget(appContext, mgr, id)
                }
            }
        }

        private fun updateWidget(context: Context, mgr: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_razdeli)

            var roomName = "Весёлый перекус"
            var balanceText = "Нет комнат"
            var balanceColor = Color.parseColor("#FAFAFA")
            var subtitle = "Откройте приложение и создайте первую комнату"

            runCatching {
                val db = RazdeliDatabaseHelper(context)
                try {
                    val profile = db.loadProfile()
                    val latestGroup = db.loadGroups().firstOrNull()
                    if (latestGroup != null) {
                        val events = db.loadEvents(latestGroup.groupId)
                        val state = GroupStateReducer.reduce(latestGroup.groupId, events)
                        val summary = BalanceCalculator.calculateGroupBalances(state)
                        roomName = state.name.ifBlank { "Весёлый перекус" }

                        val myBalance = profile?.memberId?.let { summary.memberBalancesMinor[it] } ?: 0L
                        when {
                            myBalance > 0L -> {
                                balanceText = MoneyMath.formatRubles(myBalance, withSign = true)
                                balanceColor = Color.parseColor("#4ADE80")
                            }
                            myBalance < 0L -> {
                                balanceText = MoneyMath.formatRubles(myBalance, withSign = true)
                                balanceColor = Color.parseColor("#F87171")
                            }
                            else -> {
                                balanceText = "Все в расчёте"
                                balanceColor = Color.parseColor("#FAFAFA")
                            }
                        }

                        val nextPayer = summary.suggestedPayerId?.let { state.members[it]?.displayName }
                        val nextBal = summary.suggestedPayerId?.let { summary.memberBalancesMinor[it] ?: 0L } ?: 0L
                        val totalSpent = state.receipts.values.sumOf { it.totalMinor }
                        subtitle = when {
                            nextPayer != null && nextBal < 0L -> "Следующим платит $nextPayer"
                            state.receipts.isNotEmpty() -> "Чеков: ${state.receipts.size}, всего ${MoneyMath.formatRubles(totalSpent)}"
                            else -> "Нажмите «Скан», чтобы сфотографировать чек"
                        }
                    }
                } finally {
                    db.close()
                }
            }

            views.setTextViewText(R.id.widget_room_name, roomName)
            views.setTextViewText(R.id.widget_balance, balanceText)
            views.setTextColor(R.id.widget_balance, balanceColor)
            views.setTextViewText(R.id.widget_subtitle, subtitle)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                1001,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            val scanIntent = Intent(context, MainActivity::class.java).apply {
                action = SyncNotificationHelper.ACTION_QUICK_SCAN
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val scanPi = PendingIntent.getActivity(
                context,
                1002,
                scanIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_scan_btn, scanPi)

            mgr.updateAppWidget(appWidgetId, views)
        }
    }
}
