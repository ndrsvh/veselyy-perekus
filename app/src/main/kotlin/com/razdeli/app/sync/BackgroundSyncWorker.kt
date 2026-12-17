package com.razdeli.app.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.razdeli.app.data.AppPreferences
import com.razdeli.app.data.RazdeliDatabaseHelper
import com.razdeli.app.data.RazdeliRepository
import com.razdeli.app.widget.RazdeliWidgetProvider
import com.razdeli.domain.crdt.GroupStateReducer
import java.util.concurrent.TimeUnit

/**
 * Батареебережный фоновый синк через WorkManager (раз в 2 часа при наличии интернета).
 * Не требует постоянного уведомления и подтягивает отложенные отметки друзей,
 * пока приложение закрыто.
 */
class BackgroundSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = AppPreferences(applicationContext)
        if (!prefs.settings.value.relaySyncEnabled) {
            return Result.success()
        }
        val db = RazdeliDatabaseHelper(applicationContext)
        return try {
            val repo = RazdeliRepository(db)
            if (repo.getAllGroupIds().isEmpty()) {
                return Result.success()
            }
            val myId = repo.profile.value?.memberId
            val beforeReceipts = HashMap<String, Set<String>>()
            val beforeSettlements = HashMap<String, Set<String>>()
            for (gid in repo.getAllGroupIds()) {
                val st = GroupStateReducer.reduce(gid, repo.getGroupEvents(gid))
                beforeReceipts[gid] = st.receipts.keys.toSet()
                beforeSettlements[gid] = st.settlements.keys.toSet()
            }

            val relaySync = NostrRelaySyncManager(repo, prefs)
            val outcome = relaySync.syncAllNow()
            if (outcome.importedEvents > 0) {
                if (prefs.settings.value.notificationsEnabled) {
                    for (gid in repo.getAllGroupIds()) {
                        val st = GroupStateReducer.reduce(gid, repo.getGroupEvents(gid))
                        val prevR = beforeReceipts[gid].orEmpty()
                        val prevS = beforeSettlements[gid].orEmpty()
                        st.receipts.values
                            .filter { it.receiptId !in prevR && it.paidByMemberId != myId }
                            .take(3)
                            .forEach { SyncNotificationHelper.notifyNewReceipt(applicationContext, st, it) }
                        st.settlements.values
                            .filter { it.settlementId !in prevS && it.fromMemberId != myId }
                            .take(3)
                            .forEach { SyncNotificationHelper.notifyNewSettlement(applicationContext, st, it) }
                    }
                }
                RazdeliWidgetProvider.requestUpdate(applicationContext)
            }
            if (outcome.reachableRelays > 0 || outcome.totalRelays == 0) {
                Result.success()
            } else {
                Result.retry()
            }
        } catch (_: Exception) {
            Result.retry()
        } finally {
            db.close()
        }
    }

    companion object {
        private const val WORK_NAME = "razdeli_nostr_periodic_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<BackgroundSyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request,
                )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(WORK_NAME)
        }
    }
}
