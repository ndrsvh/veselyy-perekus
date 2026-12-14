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
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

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
 * Децентрализованная E2EE-синхронизация в реальном времени через открытые Nostr-релеи (NIP-01 + NIP-78).
 *
 * - На активном экране держит постоянные прогретые WebSocket-подписки (`REQ` по анонимным тегам `#t`):
 *   входящие изменения друзей прилетают за доли секунды без нажатия кнопок, а исходящие уходят
 *   в уже открытый сокет через 180 мс без повторного TLS-рукопожатия.
 * - В фоне сокеты аккуратно закрываются (нулевой расход батареи), а редкую подкачку делает
 *   [BackgroundSyncWorker] через короткий burst (`syncAllNow`).
 */
class NostrRelaySyncManager(
    private val repository: RazdeliRepository,
    private val preferences: AppPreferences,
    private val client: OkHttpClient = defaultOkHttpClient(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val applyMutex = Mutex()
    private val pushMutex = Mutex()

    private val pendingResyncRequested = AtomicBoolean(false)
    private var debouncedPushJob: Job? = null
    private var toastCoalesceJob: Job? = null

    @Volatile
    private var liveActive = false

    private val liveSlots = ConcurrentHashMap<String, LiveRelaySlot>()
    private val inFlightPublishes = ConcurrentHashMap<String, PendingGroupPublish>()
    private val seenNostrIds = Collections.synchronizedSet(LinkedHashSet<String>())
    private val pendingImportedByGroup = ConcurrentHashMap<String, Int>()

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
                scheduleFastPush()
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

    /**
     * Запускает постоянные live WebSocket-подписки на все настроенные релеи (вызывается в `onAppForeground`).
     */
    fun startLive() {
        val cfg = preferences.settings.value
        if (!cfg.relaySyncEnabled || cfg.relayUrls.isEmpty()) {
            stopLive()
            _state.value = _state.value.copy(
                enabled = cfg.relaySyncEnabled,
                totalRelays = cfg.relayUrls.size,
                reachableRelays = 0,
                syncing = false,
            )
            return
        }

        liveActive = true
        val desiredRelays = cfg.relayUrls.toSet()

        // Закрываем сокеты релеев, которые пользователь удалил из списка
        for (existingUrl in liveSlots.keys.toList()) {
            if (existingUrl !in desiredRelays) {
                closeLiveSlot(existingUrl)
            }
        }

        _state.value = _state.value.copy(
            enabled = true,
            totalRelays = cfg.relayUrls.size,
            lastError = null,
        )

        val currentTags = collectAllChannelTags()
        if (currentTags.isEmpty()) {
            return
        }

        for (relayUrl in cfg.relayUrls) {
            val slot = liveSlots[relayUrl]
            if (slot == null || (!slot.connected && !slot.connecting)) {
                connectLiveRelay(relayUrl, backoffMs = INITIAL_RECONNECT_MS)
            } else if (slot.connected && slot.subscribedTags != currentTags) {
                resubscribeSlot(slot, currentTags, forceFull = true)
            }
        }

        // Сразу проталкиваем накопленные локальные события, если сокеты уже прогреты
        scope.launch {
            pushPendingOverLive()
        }
    }

    /**
     * Останавливает live WebSocket-подписки (вызывается в `onAppBackground` или при выключении синка).
     */
    fun stopLive() {
        liveActive = false
        debouncedPushJob?.cancel()
        for (url in liveSlots.keys.toList()) {
            closeLiveSlot(url)
        }
        _state.value = _state.value.copy(syncing = false)
    }

    /**
     * Обновляет подписки на открытых сокетах при создании, вступлении или удалении комнаты.
     */
    fun refreshLiveSubscriptions(forceFullPull: Boolean = true) {
        if (!liveActive || !preferences.settings.value.relaySyncEnabled) return
        val currentTags = collectAllChannelTags()
        if (currentTags.isEmpty()) return

        val relays = preferences.settings.value.relayUrls
        for (relayUrl in relays) {
            val slot = liveSlots[relayUrl]
            if (slot == null || (!slot.connected && !slot.connecting)) {
                connectLiveRelay(relayUrl, backoffMs = INITIAL_RECONNECT_MS)
            } else if (slot.connected) {
                resubscribeSlot(slot, currentTags, forceFull = forceFullPull)
            }
        }

        scope.launch {
            pushPendingOverLive()
        }
    }

    fun triggerSyncAsync() {
        if (liveActive) {
            refreshLiveSubscriptions(forceFullPull = false)
        } else {
            scope.launch { syncAllNow() }
        }
    }

    private fun scheduleFastPush() {
        debouncedPushJob?.cancel()
        debouncedPushJob = scope.launch {
            delay(FAST_PUSH_DEBOUNCE_MS)
            val anyLiveOpen = liveActive && liveSlots.values.any { it.connected }
            if (anyLiveOpen) {
                pushPendingOverLive()
            } else {
                syncAllNow()
            }
        }
    }

    private fun collectAllChannelTags(): Set<String> {
        val out = LinkedHashSet<String>()
        for (gid in repository.getAllGroupIds()) {
            val key = repository.getGroupKey(gid) ?: continue
            out += NostrSyncProtocol.deriveChannelTag(key)
        }
        return out
    }

    private fun computeSinceEpochSec(forceFull: Boolean): Long? {
        if (forceFull) return null
        val groupIds = repository.getAllGroupIds()
        var minCursor = Long.MAX_VALUE
        for (gid in groupIds) {
            val c = preferences.getRelayCursorSec(gid)
            if (c <= 0L) return null
            if (c < minCursor) minCursor = c
        }
        return if (minCursor == Long.MAX_VALUE) null else maxOf(0L, minCursor - CURSOR_OVERLAP_SEC)
    }

    private fun connectLiveRelay(relayUrl: String, backoffMs: Long) {
        if (!liveActive || !preferences.settings.value.relaySyncEnabled) return

        val old = liveSlots.remove(relayUrl)
        old?.reconnectJob?.cancel()
        old?.webSocket?.let { ws ->
            runCatching {
                old.subId?.let { ws.send(NostrSyncProtocol.buildCloseFrame(it)) }
                ws.close(1000, "reconnect")
            }
        }

        val request = runCatching { Request.Builder().url(relayUrl).build() }.getOrNull() ?: return
        val slot = LiveRelaySlot(relayUrl = relayUrl, connecting = true, backoffMs = backoffMs)
        liveSlots[relayUrl] = slot

        val ws = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (!liveActive || liveSlots[relayUrl] !== slot) {
                        runCatching { webSocket.close(1000, "stale") }
                        return
                    }
                    slot.webSocket = webSocket
                    slot.connecting = false
                    slot.connected = true
                    slot.backoffMs = INITIAL_RECONNECT_MS
                    updateLiveReachableState()

                    val tags = collectAllChannelTags()
                    if (tags.isNotEmpty()) {
                        resubscribeSlot(slot, tags, forceFull = false)
                    }

                    // Сразу досылаем неподтверждённые локальные события через прогретый сокет
                    scope.launch {
                        pushPendingOverLive()
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (liveSlots[relayUrl] !== slot) return
                    when (val msg = NostrSyncProtocol.parseRelayMessage(text)) {
                        is NostrSyncProtocol.RelayMessage.Event -> {
                            scope.launch {
                                applySingleNostrEventLive(msg.event)
                            }
                        }
                        is NostrSyncProtocol.RelayMessage.Ok -> {
                            handlePublishAck(msg.eventId, msg.accepted)
                        }
                        is NostrSyncProtocol.RelayMessage.Eose -> {
                            if (msg.subscriptionId == slot.subId) {
                                slot.eoseReceived = true
                                slot.eoseSignal?.complete(true)
                                val now = System.currentTimeMillis()
                                preferences.setLastRelaySyncAtMs(now)
                                _state.value = _state.value.copy(
                                    lastSyncAtMs = now,
                                    lastError = null,
                                )
                            }
                        }
                        else -> Unit
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    handleLiveDisconnect(slot)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    handleLiveDisconnect(slot)
                }
            },
        )
        slot.webSocket = ws
    }

    private fun handleLiveDisconnect(slot: LiveRelaySlot) {
        if (liveSlots[slot.relayUrl] !== slot) return
        slot.connected = false
        slot.connecting = false
        slot.eoseSignal?.complete(false)
        updateLiveReachableState()

        if (!liveActive || !preferences.settings.value.relaySyncEnabled) return

        val nextDelay = slot.backoffMs
        val nextBackoff = (nextDelay * 2L).coerceAtMost(MAX_RECONNECT_MS)
        slot.reconnectJob?.cancel()
        slot.reconnectJob = scope.launch {
            delay(nextDelay)
            if (liveActive && preferences.settings.value.relaySyncEnabled) {
                connectLiveRelay(slot.relayUrl, backoffMs = nextBackoff)
            }
        }
    }

    private fun closeLiveSlot(relayUrl: String) {
        val slot = liveSlots.remove(relayUrl) ?: return
        slot.reconnectJob?.cancel()
        slot.connected = false
        slot.connecting = false
        slot.eoseSignal?.complete(false)
        slot.webSocket?.let { ws ->
            runCatching {
                slot.subId?.let { ws.send(NostrSyncProtocol.buildCloseFrame(it)) }
                ws.close(1000, "stop_live")
            }
        }
    }

    private fun resubscribeSlot(slot: LiveRelaySlot, tags: Set<String>, forceFull: Boolean): CompletableDeferred<Boolean> {
        val ws = slot.webSocket ?: return CompletableDeferred(false)
        val oldSub = slot.subId
        if (oldSub != null) {
            runCatching { ws.send(NostrSyncProtocol.buildCloseFrame(oldSub)) }
        }
        val newSub = "rz-live-" + UUID.randomUUID().toString().take(8)
        val signal = CompletableDeferred<Boolean>()
        slot.subId = newSub
        slot.subscribedTags = tags
        slot.eoseReceived = false
        slot.eoseSignal = signal

        val sinceSec = computeSinceEpochSec(forceFull = forceFull)
        val req = NostrSyncProtocol.buildReqFrame(
            subscriptionId = newSub,
            channelTags = tags.toList(),
            sinceEpochSec = sinceSec,
            limit = 250,
        )
        runCatching { ws.send(req) }.onFailure { signal.complete(false) }
        return signal
    }

    private fun updateLiveReachableState() {
        val cfg = preferences.settings.value
        val connectedCount = liveSlots.values.count { it.connected }
        val now = System.currentTimeMillis()
        if (connectedCount > 0) {
            preferences.setLastRelaySyncAtMs(now)
        }
        _state.value = _state.value.copy(
            enabled = cfg.relaySyncEnabled,
            reachableRelays = connectedCount,
            totalRelays = cfg.relayUrls.size,
            lastSyncAtMs = if (connectedCount > 0) now else _state.value.lastSyncAtMs,
            lastError = if (connectedCount > 0) null else _state.value.lastError,
        )
    }

    /**
     * Мгновенно отправляет все неотправленные локальные события по уже открытым live WebSocket-соединениям.
     */
    private suspend fun pushPendingOverLive(): Int = pushMutex.withLock {
        val openSockets = liveSlots.values.filter { it.connected && it.webSocket != null }
        if (openSockets.isEmpty()) return 0

        val groupIds = repository.getAllGroupIds()
        var pushedEventsTotal = 0

        for (gid in groupIds) {
            val key = repository.getGroupKey(gid) ?: continue
            val pushedPrefixes = preferences.getPushedRelayEventPrefixes(gid)
            val allEvents = repository.getGroupEvents(gid)
            val unpushed = allEvents.filter { it.eventId.take(16) !in pushedPrefixes }
            if (unpushed.isEmpty()) continue

            val bundleBytes = SyncBundleCodec.encode(gid, unpushed, key)
            val nostrEvent = NostrSyncProtocol.createSignedSyncEvent(
                groupKey = key,
                bundleBytes = bundleBytes,
            )
            // Помечаем собственный пакет как уже увиденный, чтобы не переприменять эхо от релеев
            markNostrEventSeen(nostrEvent.id)

            val pending = PendingGroupPublish(
                groupId = gid,
                nostrEvent = nostrEvent,
                eventPrefixes = unpushed.map { it.eventId.take(16) },
            )
            inFlightPublishes[nostrEvent.id] = pending
            val frame = NostrSyncProtocol.buildPublishFrame(nostrEvent)
            for (slot in openSockets) {
                runCatching { slot.webSocket?.send(frame) }
            }
            pushedEventsTotal += unpushed.size
        }

        return pushedEventsTotal
    }

    private fun handlePublishAck(nostrEventId: String, accepted: Boolean) {
        if (!accepted) return
        val pub = inFlightPublishes.remove(nostrEventId) ?: return
        preferences.addPushedRelayEventPrefixes(pub.groupId, pub.eventPrefixes)
        preferences.setRelayCursorSec(pub.groupId, pub.nostrEvent.createdAt)
        val now = System.currentTimeMillis()
        preferences.setLastRelaySyncAtMs(now)
        _state.value = _state.value.copy(
            pushedEventsCount = _state.value.pushedEventsCount + pub.eventPrefixes.size,
            lastSyncAtMs = now,
            lastError = null,
        )
    }

    private fun markNostrEventSeen(id: String): Boolean {
        synchronized(seenNostrIds) {
            if (id in seenNostrIds) return false
            if (seenNostrIds.size > 2000) {
                val iter = seenNostrIds.iterator()
                repeat(400) {
                    if (iter.hasNext()) {
                        iter.next()
                        iter.remove()
                    }
                }
            }
            seenNostrIds.add(id)
            return true
        }
    }

    private suspend fun applySingleNostrEventLive(nostrEv: NostrEvent): Int {
        if (!markNostrEventSeen(nostrEv.id)) return 0
        val bundleBytes = NostrSyncProtocol.extractBundleBytes(nostrEv) ?: return 0
        val groupId = runCatching { SyncBundleCodec.peekGroupId(bundleBytes) }.getOrNull() ?: return 0

        val added: List<GroupEvent> = applyMutex.withLock {
            runCatching {
                repository.applyRemoteBundle(bundleBytes)
            }.getOrDefault(emptyList())
        }

        val prevCursor = preferences.getRelayCursorSec(groupId)
        if (nostrEv.createdAt > prevCursor) {
            preferences.setRelayCursorSec(groupId, nostrEv.createdAt)
        }

        if (added.isNotEmpty()) {
            preferences.addPushedRelayEventPrefixes(groupId, added.map { it.eventId.take(16) })
            val now = System.currentTimeMillis()
            preferences.setLastRelaySyncAtMs(now)
            _state.value = _state.value.copy(
                importedEventsCount = _state.value.importedEventsCount + added.size,
                lastSyncAtMs = now,
                lastError = null,
            )
            pendingImportedByGroup.merge(groupId, added.size) { a, b -> a + b }
            scheduleCoalescedImportNotify()
        }
        return added.size
    }

    private fun scheduleCoalescedImportNotify() {
        toastCoalesceJob?.cancel()
        toastCoalesceJob = scope.launch {
            delay(180L)
            val snapshot = LinkedHashMap<String, Int>()
            for (gid in pendingImportedByGroup.keys.toList()) {
                val cnt = pendingImportedByGroup.remove(gid) ?: 0
                if (cnt > 0) snapshot[gid] = cnt
            }
            for ((gid, cnt) in snapshot) {
                onRemoteEventsImported?.invoke(gid, cnt)
            }
        }
    }

    /**
     * Выполняет быстрый полный цикл pull + push по всем комнатам.
     * - Если открыты live-сокеты и не требуется пересоздание, мгновенно обновляет подписки и пушит дельты (< 0.5 с).
     * - Иначе (в фоне через [BackgroundSyncWorker] или при старте) делает параллельный burst с потоковым применением
     *   событий (не ждёт самый медленный/мёртвый релей).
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

        // Быстрый путь по уже прогретым live-сокетам (кнопка «Синхронизировать сейчас» в UI)
        val connectedLive = liveSlots.values.filter { it.connected && it.webSocket != null }
        if (liveActive && connectedLive.isNotEmpty()) {
            _state.value = _state.value.copy(syncing = true, lastError = null)
            val beforeImported = _state.value.importedEventsCount
            val tags = collectAllChannelTags()
            val signals = if (tags.isNotEmpty()) {
                connectedLive.map { resubscribeSlot(it, tags, forceFull = forceFullPull) }
            } else emptyList()

            val pushed = pushPendingOverLive()
            withTimeoutOrNull(LIVE_MANUAL_WAIT_MS) {
                signals.forEach { it.await() }
            }
            // Подключаем отвалившиеся релеи на фоне, если какие-то не в сети
            for (relayUrl in relays) {
                val s = liveSlots[relayUrl]
                if (s == null || (!s.connected && !s.connecting)) {
                    connectLiveRelay(relayUrl, backoffMs = INITIAL_RECONNECT_MS)
                }
            }
            val now = System.currentTimeMillis()
            val importedDelta = (_state.value.importedEventsCount - beforeImported).coerceAtLeast(0)
            val reachableNow = liveSlots.values.count { it.connected }
            _state.value = _state.value.copy(
                syncing = false,
                reachableRelays = reachableNow,
                totalRelays = relays.size,
                lastSyncAtMs = if (reachableNow > 0) now else _state.value.lastSyncAtMs,
            )
            return RelaySyncOutcome(
                reachableRelays = reachableNow,
                totalRelays = relays.size,
                importedEvents = importedDelta,
                pushedEvents = pushed,
            )
        }

        if (!syncMutex.tryLock()) {
            // Не теряем локальные правки: помечаем, что нужен мгновенный повторный проход сразу после текущего!
            pendingResyncRequested.set(true)
            val cur = _state.value
            return RelaySyncOutcome(cur.reachableRelays, cur.totalRelays, 0, 0)
        }

        var lastOutcome = RelaySyncOutcome(0, relays.size, 0, 0)
        try {
            do {
                pendingResyncRequested.set(false)
                lastOutcome = runBurstSyncLocked(relays, forceFullPull)
            } while (pendingResyncRequested.getAndSet(false))
            return lastOutcome
        } finally {
            syncMutex.unlock()
        }
    }

    private suspend fun runBurstSyncLocked(relays: List<String>, forceFullPull: Boolean): RelaySyncOutcome {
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

        val beforeImported = _state.value.importedEventsCount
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

        var totalPushed = 0
        for (pub in pendingPublishes) {
            if (pub.nostrEvent.id in confirmedNostrIds) {
                preferences.addPushedRelayEventPrefixes(pub.groupId, pub.eventPrefixes)
                preferences.setRelayCursorSec(pub.groupId, pub.nostrEvent.createdAt)
                totalPushed += pub.eventPrefixes.size
            }
        }

        val totalImported = (_state.value.importedEventsCount - beforeImported).coerceAtLeast(0)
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
            pushedEventsCount = _state.value.pushedEventsCount + totalPushed,
            lastError = errorMsg,
        )

        return RelaySyncOutcome(
            reachableRelays = reachableCount,
            totalRelays = relays.size,
            importedEvents = totalImported,
            pushedEvents = totalPushed,
            error = errorMsg,
        )
    }

    private class LiveRelaySlot(
        val relayUrl: String,
        @Volatile var webSocket: WebSocket? = null,
        @Volatile var subId: String? = null,
        @Volatile var subscribedTags: Set<String> = emptySet(),
        @Volatile var connecting: Boolean = false,
        @Volatile var connected: Boolean = false,
        @Volatile var eoseReceived: Boolean = false,
        @Volatile var eoseSignal: CompletableDeferred<Boolean>? = null,
        @Volatile var reconnectJob: Job? = null,
        @Volatile var backoffMs: Long = INITIAL_RECONNECT_MS,
    )

    private data class PendingGroupPublish(
        val groupId: String,
        val nostrEvent: NostrEvent,
        val eventPrefixes: List<String>,
    )

    private data class SingleRelayResult(
        val relayUrl: String,
        val reachable: Boolean,
        val acceptedEventIds: Set<String>,
    )

    private suspend fun syncWithSingleRelay(
        relayUrl: String,
        channelTags: List<String>,
        sinceSec: Long?,
        eventsToPublish: List<NostrEvent>,
    ): SingleRelayResult {
        val subId = "rz-" + UUID.randomUUID().toString().take(8)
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
        }.getOrNull() ?: return SingleRelayResult(relayUrl, false, emptySet())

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
                                // Применяем событие сразу по приходу, не дожидаясь медленных релеев!
                                scope.launch { applySingleNostrEventLive(msg.event) }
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
            acceptedEventIds = acceptedIds.toSet(),
        )
    }

    companion object {
        private const val FAST_PUSH_DEBOUNCE_MS = 180L
        private const val SINGLE_RELAY_TIMEOUT_MS = 4_000L
        private const val LIVE_MANUAL_WAIT_MS = 1_800L
        private const val INITIAL_RECONNECT_MS = 1_500L
        private const val MAX_RECONNECT_MS = 12_000L
        private const val CURSOR_OVERLAP_SEC = 120L

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(4, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }
}
