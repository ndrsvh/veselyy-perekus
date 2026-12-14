package com.razdeli.app.sync

import com.razdeli.app.data.AppPreferences
import com.razdeli.app.data.RazdeliRepository
import com.razdeli.domain.crdt.GroupEvent
import com.razdeli.domain.sync.NostrEvent
import com.razdeli.domain.sync.NostrSyncProtocol
import com.razdeli.domain.sync.SyncBundleCodec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.Collections
import java.util.UUID
import java.util.concurrent.TimeUnit

data class RelaySyncState(
    val enabled: Boolean = true,
    val syncing: Boolean = false,
    val reachableRelays: Int = 0,
    val totalRelays: Int = 0,
    val lastSyncAtMs: Long = 0L,
    val importedEventsCount: Int = 0,
    val pushedEventsCount: Int = 0,
    val lastError: String? = null,
)

data class RelaySyncOutcome(
    val reachableRelays: Int,
    val totalRelays: Int,
    val importedEvents: Int,
    val pushedEvents: Int,
    val error: String? = null,
)

/**
 * Децентрализованная асинхронная E2EE-синхронизация через открытые Nostr-релеи (NIP-01 + NIP-78).
 *
 * Позволяет друзьям отмечать блюда и добавлять чеки даже когда остальные телефоны офлайн:
 * сжатые и зашифрованные ключом комнаты (`AES-256-GCM`) пакеты `SyncBundle` публикуются
 * с анонимным тегом канала `SHA-256(groupKey)` и автоматически подтягиваются при открытии
 * приложения или фоновым WorkManager.
 */
class NostrRelaySyncManager(
    private val repository: RazdeliRepository,
    private val preferences: AppPreferences,
    private val client: OkHttpClient = defaultOkHttpClient(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private var debouncedPushJob: Job? = null

    private val _state = MutableStateFlow(
        RelaySyncState(
            enabled = preferences.settings.value.relaySyncEnabled,
            totalRelays = preferences.settings.value.relayUrls.size,
            lastSyncAtMs = preferences.getLastRelaySyncAtMs(),
        )
    )
    val state: StateFlow<RelaySyncState> = _state.asStateFlow()

    var onRemoteEventsImported: ((groupId: String, addedCount: Int) -> Unit)? = null

    init {
        repository.addLocalEventsListener { _, _ ->
            if (preferences.settings.value.relaySyncEnabled) {
                scheduleDebouncedSync()
            }
        }
    }

    fun refreshConfigState() {
        val cfg = preferences.settings.value
        _state.value = _state.value.copy(
            enabled = cfg.relaySyncEnabled,
            totalRelays = cfg.relayUrls.size,
        )
    }

    fun triggerSyncAsync() {
        scope.launch {
            syncAllNow()
        }
    }

    private fun scheduleDebouncedSync() {
        debouncedPushJob?.cancel()
        debouncedPushJob = scope.launch {
            delay(PUSH_DEBOUNCE_MS)
            syncAllNow()
        }
    }

    /**
     * Выполняет полный цикл pull + push по всем комнатам параллельно через все настроенные релеи.
     * Безопасен для вызова как из UI, так и из фонового [BackgroundSyncWorker].
     */
    suspend fun syncAllNow(forceFullPull: Boolean = false): RelaySyncOutcome {
        val cfg = preferences.settings.value
        if (!cfg.relaySyncEnabled) {
            _state.value = _state.value.copy(
                enabled = false,
                syncing = false,
                totalRelays = cfg.relayUrls.size,
            )
            return RelaySyncOutcome(0, cfg.relayUrls.size, 0, 0)
        }
        val relays = cfg.relayUrls
        if (relays.isEmpty()) {
            return RelaySyncOutcome(0, 0, 0, 0, "Не указан ни один релей")
        }

        if (!syncMutex.tryLock()) {
            val cur = _state.value
            return RelaySyncOutcome(cur.reachableRelays, cur.totalRelays, 0, 0)
        }

        try {
            val groupIds = repository.getAllGroupIds()
            if (groupIds.isEmpty()) {
                _state.value = _state.value.copy(
                    enabled = true,
                    syncing = false,
                    totalRelays = relays.size,
                )
                return RelaySyncOutcome(0, relays.size, 0, 0)
            }

            _state.value = _state.value.copy(
                enabled = true,
                syncing = true,
                totalRelays = relays.size,
                lastError = null,
            )

            // 1. Готовим каналы подписки и локальные неподтверждённые дельты для каждой комнаты
            val channelTags = mutableListOf<String>()
            val pendingPublishes = mutableListOf<PendingGroupPublish>()
            var minCursorSec = Long.MAX_VALUE
            var anyMissingCursor = forceFullPull

            for (gid in groupIds) {
                val key = repository.getGroupKey(gid) ?: continue
                channelTags += NostrSyncProtocol.deriveChannelTag(key)

                val cursor = preferences.getRelayCursorSec(gid)
                if (cursor <= 0L) {
                    anyMissingCursor = true
                } else {
                    minCursorSec = minOf(minCursorSec, cursor)
                }

                val pushedPrefixes = preferences.getPushedRelayEventPrefixes(gid)
                val allEvents = repository.getGroupEvents(gid)
                val unpushed = allEvents.filter { it.eventId.take(16) !in pushedPrefixes }
                if (unpushed.isNotEmpty()) {
                    val bundleBytes = SyncBundleCodec.encode(gid, unpushed, key)
                    val nostrEvent = NostrSyncProtocol.createSignedSyncEvent(
                        groupKey = key,
                        bundleBytes = bundleBytes,
                    )
                    pendingPublishes += PendingGroupPublish(
                        groupId = gid,
                        nostrEvent = nostrEvent,
                        eventPrefixes = unpushed.map { it.eventId.take(16) },
                    )
                }
            }

            if (channelTags.isEmpty()) {
                _state.value = _state.value.copy(syncing = false)
                return RelaySyncOutcome(0, relays.size, 0, 0)
            }

            val sinceSec = if (anyMissingCursor || minCursorSec == Long.MAX_VALUE) {
                null
            } else {
                maxOf(0L, minCursorSec - CURSOR_OVERLAP_SEC)
            }

            // 2. Параллельно общаемся со всеми релеями (short-lived WebSocket burst)
            val publishEvents = pendingPublishes.map { it.nostrEvent }
            val results = coroutineScope {
                relays.map { relayUrl ->
                    async(Dispatchers.IO) {
                        syncWithSingleRelay(
                            relayUrl = relayUrl,
                            channelTags = channelTags,
                            sinceSec = sinceSec,
                            eventsToPublish = publishEvents,
                        )
                    }
                }.awaitAll()
            }

            val reachableCount = results.count { it.reachable }
            val confirmedNostrIds = results.flatMap { it.acceptedEventIds }.toSet()
            val allReceived = LinkedHashMap<String, NostrEvent>()
            for (r in results) {
                for (ev in r.receivedEvents) {
                    allReceived.putIfAbsent(ev.id, ev)
                }
            }

            // 3. Применяем все скачанные и проверенные CRDT-пакеты
            var totalImported = 0
            val importedByGroup = LinkedHashMap<String, Int>()
            val maxCreatedByGroup = LinkedHashMap<String, Long>()

            // Сортируем по createdAt для предсказуемого порядка применения
            for (nostrEv in allReceived.values.sortedBy { it.createdAt }) {
                val bundleBytes = NostrSyncProtocol.extractBundleBytes(nostrEv) ?: continue
                val groupId = runCatching { SyncBundleCodec.peekGroupId(bundleBytes) }.getOrNull() ?: continue
                val added: List<GroupEvent> = runCatching {
                    repository.applyRemoteBundle(bundleBytes)
                }.getOrDefault(emptyList())

                if (added.isNotEmpty()) {
                    totalImported += added.size
                    importedByGroup[groupId] = (importedByGroup[groupId] ?: 0) + added.size
                    preferences.addPushedRelayEventPrefixes(groupId, added.map { it.eventId.take(16) })
                }
                val prevMax = maxCreatedByGroup[groupId] ?: 0L
                if (nostrEv.createdAt > prevMax) {
                    maxCreatedByGroup[groupId] = nostrEv.createdAt
                }
            }

            for ((gid, maxTs) in maxCreatedByGroup) {
                preferences.setRelayCursorSec(gid, maxTs)
            }

            // 4. Фиксируем успешно опубликованные на релеях локальные события
            var totalPushed = 0
            for (pub in pendingPublishes) {
                if (pub.nostrEvent.id in confirmedNostrIds) {
                    preferences.addPushedRelayEventPrefixes(pub.groupId, pub.eventPrefixes)
                    preferences.setRelayCursorSec(pub.groupId, pub.nostrEvent.createdAt)
                    totalPushed += pub.eventPrefixes.size
                }
            }

            val now = System.currentTimeMillis()
            if (reachableCount > 0) {
                preferences.setLastRelaySyncAtMs(now)
            }

            val errorMsg = if (reachableCount == 0) {
                "Нет связи с релеями, изменения ждут интернета"
            } else {
                null
            }

            _state.value = _state.value.copy(
                enabled = true,
                syncing = false,
                reachableRelays = reachableCount,
                totalRelays = relays.size,
                lastSyncAtMs = if (reachableCount > 0) now else _state.value.lastSyncAtMs,
                importedEventsCount = _state.value.importedEventsCount + totalImported,
                pushedEventsCount = _state.value.pushedEventsCount + totalPushed,
                lastError = errorMsg,
            )

            for ((gid, count) in importedByGroup) {
                onRemoteEventsImported?.invoke(gid, count)
            }

            return RelaySyncOutcome(
                reachableRelays = reachableCount,
                totalRelays = relays.size,
                importedEvents = totalImported,
                pushedEvents = totalPushed,
                error = errorMsg,
            )
        } finally {
            syncMutex.unlock()
        }
    }

    private data class PendingGroupPublish(
        val groupId: String,
        val nostrEvent: NostrEvent,
        val eventPrefixes: List<String>,
    )

    private data class SingleRelayResult(
        val relayUrl: String,
        val reachable: Boolean,
        val receivedEvents: List<NostrEvent>,
        val acceptedEventIds: Set<String>,
    )

    private suspend fun syncWithSingleRelay(
        relayUrl: String,
        channelTags: List<String>,
        sinceSec: Long?,
        eventsToPublish: List<NostrEvent>,
    ): SingleRelayResult {
        val subId = "rz-" + UUID.randomUUID().toString().take(8)
        val received = Collections.synchronizedList(mutableListOf<NostrEvent>())
        val acceptedIds = Collections.synchronizedSet(LinkedHashSet<String>())
        val pendingAckIds = Collections.synchronizedSet(eventsToPublish.mapTo(LinkedHashSet()) { it.id })
        val doneSignal = CompletableDeferred<Boolean>()
        var opened = false
        var eoseReceived = false

        fun checkComplete(ws: WebSocket) {
            if (eoseReceived && pendingAckIds.isEmpty() && !doneSignal.isCompleted) {
                ws.send(NostrSyncProtocol.buildCloseFrame(subId))
                ws.close(1000, "sync_complete")
                doneSignal.complete(true)
            }
        }

        val request = runCatching {
            Request.Builder().url(relayUrl).build()
        }.getOrNull() ?: return SingleRelayResult(relayUrl, false, emptyList(), emptySet())

        val ws = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    opened = true
                    webSocket.send(
                        NostrSyncProtocol.buildReqFrame(
                            subscriptionId = subId,
                            channelTags = channelTags,
                            sinceEpochSec = sinceSec,
                            limit = 250,
                        )
                    )
                    for (ev in eventsToPublish) {
                        webSocket.send(NostrSyncProtocol.buildPublishFrame(ev))
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    when (val msg = NostrSyncProtocol.parseRelayMessage(text)) {
                        is NostrSyncProtocol.RelayMessage.Event -> {
                            if (msg.subscriptionId == subId) {
                                received.add(msg.event)
                            }
                        }
                        is NostrSyncProtocol.RelayMessage.Ok -> {
                            if (msg.accepted) {
                                acceptedIds.add(msg.eventId)
                            }
                            pendingAckIds.remove(msg.eventId)
                            checkComplete(webSocket)
                        }
                        is NostrSyncProtocol.RelayMessage.Eose -> {
                            if (msg.subscriptionId == subId) {
                                eoseReceived = true
                                checkComplete(webSocket)
                            }
                        }
                        else -> Unit
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (!doneSignal.isCompleted) {
                        doneSignal.complete(opened)
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (!doneSignal.isCompleted) {
                        doneSignal.complete(opened)
                    }
                }
            },
        )

        val finished = withTimeoutOrNull(SINGLE_RELAY_TIMEOUT_MS) {
            doneSignal.await()
        } ?: opened

        if (!doneSignal.isCompleted) {
            runCatching {
                ws.send(NostrSyncProtocol.buildCloseFrame(subId))
                ws.close(1000, "timeout")
            }
        }

        return SingleRelayResult(
            relayUrl = relayUrl,
            reachable = finished || opened,
            receivedEvents = received.toList(),
            acceptedEventIds = acceptedIds.toSet(),
        )
    }

    companion object {
        private const val PUSH_DEBOUNCE_MS = 850L
        private const val SINGLE_RELAY_TIMEOUT_MS = 6_500L
        private const val CURSOR_OVERLAP_SEC = 120L

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }
}
