package com.razdeli.app.data

import com.razdeli.domain.balance.BalanceCalculator
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.balance.HabitPredictor
import com.razdeli.domain.crdt.AdjustmentKind
import com.razdeli.domain.crdt.EventPayload
import com.razdeli.domain.crdt.GroupEvent
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.GroupStateReducer
import com.razdeli.domain.crdt.Hlc
import com.razdeli.domain.crdt.HlcClock
import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.SplitMode
import com.razdeli.domain.sync.AesGcmGroupCipher
import com.razdeli.domain.sync.EcdsaP256Signer
import com.razdeli.domain.sync.SyncBundleCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import java.util.UUID

data class GroupListItem(
    val groupId: String,
    val name: String,
    val memberCount: Int,
    val receiptCount: Int,
)

data class ImportOutcome(
    val groupId: String,
    val groupName: String,
    val addedEventsCount: Int,
    val joinedNewGroup: Boolean,
)

@Serializable
private data class RazdeliShareFileEnvelope(
    val formatVersion: Int = 1,
    val groupId: String,
    val groupKey: ByteArray,
    val bundleBytes: ByteArray,
)

class RazdeliRepository(
    private val db: RazdeliDatabaseHelper,
) {
    private val _profile = MutableStateFlow<LocalProfile?>(null)
    val profile: StateFlow<LocalProfile?> = _profile.asStateFlow()

    private val _groups = MutableStateFlow<List<GroupListItem>>(emptyList())
    val groups: StateFlow<List<GroupListItem>> = _groups.asStateFlow()

    private val _activeGroupId = MutableStateFlow<String?>(null)
    val activeGroupId: StateFlow<String?> = _activeGroupId.asStateFlow()

    private val _activeGroupState = MutableStateFlow<GroupState?>(null)
    val activeGroupState: StateFlow<GroupState?> = _activeGroupState.asStateFlow()

    private val _presentMemberIds = MutableStateFlow<Set<String>>(emptySet())
    val presentMemberIds: StateFlow<Set<String>> = _presentMemberIds.asStateFlow()

    private val _activeBalanceSummary = MutableStateFlow<BalanceSummary?>(null)
    val activeBalanceSummary: StateFlow<BalanceSummary?> = _activeBalanceSummary.asStateFlow()

    private val stateLock = Any()
    private var clock: HlcClock = HlcClock("device")
    private val storedGroups = LinkedHashMap<String, StoredGroup>()
    private val groupEventsCache = LinkedHashMap<String, MutableList<GroupEvent>>()

    /** Подписчики на новые локальные события (Nearby, Nostr-релеи, Wi-Fi LAN mDNS). */
    private val localEventListeners = java.util.concurrent.CopyOnWriteArrayList<(String, List<GroupEvent>) -> Unit>()

    fun addLocalEventsListener(listener: (groupId: String, newEvents: List<GroupEvent>) -> Unit) {
        localEventListeners.add(listener)
    }

    init {
        reloadFromDisk()
    }

    fun reloadFromDisk() {
        val loadedProfile = db.loadProfile()
        _profile.value = loadedProfile
        if (loadedProfile != null) {
            clock = HlcClock(loadedProfile.memberId)
        }

        storedGroups.clear()
        groupEventsCache.clear()
        val diskGroups = db.loadGroups()
        for (g in diskGroups) {
            storedGroups[g.groupId] = g
            val events = db.loadEvents(g.groupId).toMutableList()
            events.forEach { ev -> clock.observe(ev.hlc, System.currentTimeMillis()) }
            groupEventsCache[g.groupId] = events
        }

        refreshGroupList()
        val firstId = _activeGroupId.value?.takeIf { it in storedGroups } ?: diskGroups.firstOrNull()?.groupId
        selectGroup(firstId)
    }

    fun createOrUpdateProfile(displayName: String, avatarColorHex: String): LocalProfile {
        val existing = _profile.value
        val profile = if (existing != null) {
            existing.copy(displayName = displayName.trim(), avatarColorHex = avatarColorHex)
        } else {
            val (priv, pub) = EcdsaP256Signer.generateKeyPair()
            LocalProfile(
                memberId = UUID.randomUUID().toString(),
                displayName = displayName.trim(),
                avatarColorHex = avatarColorHex,
                privateKeyDer = priv,
                publicKeyDer = pub,
            )
        }
        db.saveProfile(profile)
        _profile.value = profile
        clock = HlcClock(profile.memberId)
        return profile
    }

    fun createGroup(name: String, seedDemoData: Boolean = false): String {
        val me = requireNotNull(_profile.value) { "Profile must be created first" }
        val groupId = UUID.randomUUID().toString()
        val groupKey = AesGcmGroupCipher.generateGroupKey()
        val stored = StoredGroup(groupId, groupKey, System.currentTimeMillis())
        db.upsertGroup(stored)
        storedGroups[groupId] = stored
        groupEventsCache[groupId] = mutableListOf()

        val initialEvents = mutableListOf<GroupEvent>()
        initialEvents += buildSignedEvent(groupId, me, EventPayload.GroupCreated(name = name.trim().ifEmpty { "Наша компания" }))
        initialEvents += buildSignedEvent(
            groupId,
            me,
            EventPayload.MemberUpserted(
                memberId = me.memberId,
                displayName = me.displayName,
                avatarColorHex = me.avatarColorHex,
                publicKeyDer = me.publicKeyDer,
            ),
        )

        if (seedDemoData) {
            initialEvents += buildDemoEvents(groupId, me)
        }

        appendEventsInternal(groupId, initialEvents, notifySync = false)
        selectGroup(groupId)
        return groupId
    }

    fun selectGroup(groupId: String?) {
        _activeGroupId.value = groupId
        if (groupId == null) {
            _activeGroupState.value = null
            _activeBalanceSummary.value = null
            _presentMemberIds.value = emptySet()
            return
        }
        storedGroups[groupId]?.let { g ->
            val updated = g.copy(lastOpenedAtMs = System.currentTimeMillis())
            storedGroups[groupId] = updated
            db.upsertGroup(updated)
        }
        recomputeActiveState(resetPresence = true)
    }

    fun togglePresence(memberId: String) {
        val current = _presentMemberIds.value
        val next = if (memberId in current) {
            if (current.size > 1) current - memberId else current
        } else {
            current + memberId
        }
        _presentMemberIds.value = next
        _activeGroupState.value?.let { state ->
            _activeBalanceSummary.value = BalanceCalculator.calculateGroupBalances(state, next)
        }
    }

    fun addManualMember(groupId: String, displayName: String, avatarColorHex: String) {
        val me = _profile.value ?: return
        val trimmed = displayName.trim()
        if (trimmed.isEmpty()) return
        val newId = UUID.randomUUID().toString()
        val ev = buildSignedEvent(
            groupId,
            me,
            EventPayload.MemberUpserted(
                memberId = newId,
                displayName = trimmed,
                avatarColorHex = avatarColorHex,
            ),
        )
        appendEventsInternal(groupId, listOf(ev), notifySync = true)
        _presentMemberIds.value = _presentMemberIds.value + newId
        recomputeActiveState(resetPresence = false)
    }

    fun addReceipt(
        groupId: String,
        paidByMemberId: String,
        merchantName: String,
        items: List<ReceiptItemData>,
        adjustments: List<ReceiptAdjustmentData>,
    ): String {
        val me = requireNotNull(_profile.value)
        val receiptId = UUID.randomUUID().toString()
        val ev = buildSignedEvent(
            groupId,
            me,
            EventPayload.ReceiptUpserted(
                receiptId = receiptId,
                paidByMemberId = paidByMemberId,
                merchantName = merchantName.trim().ifEmpty { "Новый чек" },
                purchasedAtMs = System.currentTimeMillis(),
                items = items,
                adjustments = adjustments,
            ),
        )
        appendEventsInternal(groupId, listOf(ev), notifySync = true)
        return receiptId
    }

    fun updateReceipt(
        groupId: String,
        receiptId: String,
        paidByMemberId: String,
        merchantName: String,
        items: List<ReceiptItemData>,
        adjustments: List<ReceiptAdjustmentData>,
    ) {
        val me = _profile.value ?: return
        val existing = _activeGroupState.value?.receipts?.get(receiptId)
        val ev = buildSignedEvent(
            groupId,
            me,
            EventPayload.ReceiptUpserted(
                receiptId = receiptId,
                paidByMemberId = paidByMemberId,
                merchantName = merchantName.trim().ifEmpty { "Чек" },
                purchasedAtMs = existing?.purchasedAtMs ?: System.currentTimeMillis(),
                items = items,
                adjustments = adjustments,
            ),
        )
        appendEventsInternal(groupId, listOf(ev), notifySync = true)
    }

    fun deleteReceipt(groupId: String, receiptId: String) {
        val me = _profile.value ?: return
        val ev = buildSignedEvent(groupId, me, EventPayload.ReceiptDeleted(receiptId = receiptId))
        appendEventsInternal(groupId, listOf(ev), notifySync = true)
    }

    fun renameGroup(groupId: String, newName: String) {
        val me = _profile.value ?: return
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val currency = _activeGroupState.value?.currency ?: "RUB"
        val ev = buildSignedEvent(groupId, me, EventPayload.GroupCreated(name = clean, currency = currency))
        appendEventsInternal(groupId, listOf(ev), notifySync = true)
    }

    fun deleteGroup(groupId: String): List<String> {
        val removedReceiptIds = groupEventsCache[groupId]
            ?.let { GroupStateReducer.reduce(groupId, it).receipts.keys.toList() }
            .orEmpty()
        db.deleteGroup(groupId)
        storedGroups.remove(groupId)
        groupEventsCache.remove(groupId)
        refreshGroupList()
        if (_activeGroupId.value == groupId) {
            selectGroup(storedGroups.keys.firstOrNull())
        }
        return removedReceiptIds
    }

    fun updateMember(groupId: String, memberId: String, displayName: String, avatarColorHex: String) {
        val me = _profile.value ?: return
        val clean = displayName.trim()
        if (clean.isEmpty()) return
        val existingPubKey = _activeGroupState.value?.members?.get(memberId)?.publicKeyDer ?: ByteArray(0)
        val ev = buildSignedEvent(
            groupId,
            me,
            EventPayload.MemberUpserted(
                memberId = memberId,
                displayName = clean,
                avatarColorHex = avatarColorHex,
                publicKeyDer = existingPubKey,
            ),
        )
        appendEventsInternal(groupId, listOf(ev), notifySync = true)
        if (memberId == me.memberId) {
            createOrUpdateProfile(clean, avatarColorHex)
        }
    }

    fun applyHabitPredictions(groupId: String, receiptId: String): Int {
        val me = _profile.value ?: return 0
        val state = _activeGroupState.value ?: return 0
        val receipt = state.receipts[receiptId] ?: return 0
        val predictions = HabitPredictor.predictForReceipt(state, receipt, _presentMemberIds.value)
        if (predictions.isEmpty()) return 0

        val newEvents = mutableListOf<GroupEvent>()
        for (pred in predictions) {
            for (memberId in pred.suggestedMemberIds) {
                newEvents += buildSignedEvent(
                    groupId,
                    me,
                    EventPayload.ItemShareSet(receiptId, pred.itemId, memberId, 1),
                )
            }
        }
        if (newEvents.isNotEmpty()) {
            appendEventsInternal(groupId, newEvents, notifySync = true)
        }
        return predictions.size
    }

    fun toggleItemShare(groupId: String, receiptId: String, itemId: String, memberId: String) {
        val state = _activeGroupState.value ?: return
        val currentWeight = state.receipts[receiptId]?.sharesByItemId?.get(itemId)?.get(memberId) ?: 0
        val nextWeight = if (currentWeight > 0) 0 else 1
        setItemShare(groupId, receiptId, itemId, memberId, nextWeight)
    }

    fun adjustItemShare(groupId: String, receiptId: String, itemId: String, memberId: String, delta: Int) {
        val state = _activeGroupState.value ?: return
        val currentWeight = state.receipts[receiptId]?.sharesByItemId?.get(itemId)?.get(memberId) ?: 0
        val nextWeight = maxOf(0, currentWeight + delta)
        setItemShare(groupId, receiptId, itemId, memberId, nextWeight)
    }

    fun setItemShare(groupId: String, receiptId: String, itemId: String, memberId: String, weight: Int) {
        val me = _profile.value ?: return
        val ev = buildSignedEvent(
            groupId,
            me,
            EventPayload.ItemShareSet(
                receiptId = receiptId,
                itemId = itemId,
                memberId = memberId,
                weight = maxOf(0, weight),
            ),
        )
        appendEventsInternal(groupId, listOf(ev), notifySync = true)
    }

    fun splitSingleItemEvenly(groupId: String, receiptId: String, itemId: String) {
        val me = _profile.value ?: return
        val state = _activeGroupState.value ?: return
        val present = _presentMemberIds.value.ifEmpty { state.members.keys }
        if (present.isEmpty()) return
        val newEvents = present.map { memberId ->
            buildSignedEvent(groupId, me, EventPayload.ItemShareSet(receiptId, itemId, memberId, 1))
        }
        appendEventsInternal(groupId, newEvents, notifySync = true)
    }

    fun splitUnassignedEvenly(groupId: String, receiptId: String): Int {
        val me = _profile.value ?: return 0
        val state = _activeGroupState.value ?: return 0
        val receipt = state.receipts[receiptId] ?: return 0
        val present = _presentMemberIds.value.ifEmpty { state.members.keys }
        if (present.isEmpty()) return 0

        val newEvents = mutableListOf<GroupEvent>()
        var itemsSplit = 0
        for (item in receipt.items) {
            val active = receipt.sharesByItemId[item.itemId].orEmpty().any { it.value > 0 }
            if (!active) {
                itemsSplit++
                for (memberId in present) {
                    newEvents += buildSignedEvent(
                        groupId,
                        me,
                        EventPayload.ItemShareSet(receiptId, item.itemId, memberId, 1),
                    )
                }
            }
        }
        if (newEvents.isNotEmpty()) {
            appendEventsInternal(groupId, newEvents, notifySync = true)
        }
        return itemsSplit
    }

    fun toggleAdjustmentMode(groupId: String, receiptId: String, adjustmentId: String) {
        val me = _profile.value ?: return
        val receipt = _activeGroupState.value?.receipts?.get(receiptId) ?: return
        val updatedAdjustments = receipt.adjustments.map { adj ->
            if (adj.adjustmentId == adjustmentId) {
                adj.copy(
                    splitMode = if (adj.splitMode == SplitMode.PROPORTIONAL) {
                        SplitMode.EQUAL
                    } else {
                        SplitMode.PROPORTIONAL
                    }
                )
            } else {
                adj
            }
        }
        val ev = buildSignedEvent(
            groupId,
            me,
            EventPayload.ReceiptUpserted(
                receiptId = receipt.receiptId,
                paidByMemberId = receipt.paidByMemberId,
                merchantName = receipt.merchantName,
                purchasedAtMs = receipt.purchasedAtMs,
                items = receipt.items,
                adjustments = updatedAdjustments,
            ),
        )
        appendEventsInternal(groupId, listOf(ev), notifySync = true)
    }

    fun recordSettlement(groupId: String, fromMemberId: String, toMemberId: String, amountMinor: Long, note: String = "") {
        val me = _profile.value ?: return
        if (amountMinor <= 0L) return
        val ev = buildSignedEvent(
            groupId,
            me,
            EventPayload.SettlementRecorded(
                settlementId = UUID.randomUUID().toString(),
                fromMemberId = fromMemberId,
                toMemberId = toMemberId,
                amountMinor = amountMinor,
                note = note,
                settledAtMs = System.currentTimeMillis(),
            ),
        )
        appendEventsInternal(groupId, listOf(ev), notifySync = true)
    }

    fun getAllGroupIds(): List<String> = synchronized(stateLock) {
        storedGroups.keys.toList()
    }

    fun getGroupKey(groupId: String): ByteArray? = synchronized(stateLock) {
        storedGroups[groupId]?.groupKey
    }

    fun getGroupEvents(groupId: String): List<GroupEvent> = synchronized(stateLock) {
        groupEventsCache[groupId].orEmpty().toList()
    }

    fun getKnownEventPrefixes(groupId: String): Set<String> = synchronized(stateLock) {
        groupEventsCache[groupId].orEmpty().map { it.eventId.take(16) }.toSet()
    }

    fun registerJoinedGroup(groupId: String, groupKey: ByteArray) {
        if (groupId !in storedGroups) {
            val stored = StoredGroup(groupId, groupKey, System.currentTimeMillis())
            storedGroups[groupId] = stored
            groupEventsCache[groupId] = mutableListOf()
            db.upsertGroup(stored)
        }
        val me = _profile.value ?: return
        val state = GroupStateReducer.reduce(groupId, groupEventsCache[groupId].orEmpty())
        if (me.memberId !in state.members) {
            val joinEv = buildSignedEvent(
                groupId,
                me,
                EventPayload.MemberUpserted(
                    memberId = me.memberId,
                    displayName = me.displayName,
                    avatarColorHex = me.avatarColorHex,
                    publicKeyDer = me.publicKeyDer,
                ),
            )
            appendEventsInternal(groupId, listOf(joinEv), notifySync = true)
        }
    }

    fun encodeDeltaBundle(groupId: String, events: List<GroupEvent>): ByteArray? = synchronized(stateLock) {
        val key = storedGroups[groupId]?.groupKey ?: return null
        SyncBundleCodec.encode(groupId, events, key)
    }

    fun encodeMissingBundle(groupId: String, remotePrefixes: Set<String>): ByteArray? = synchronized(stateLock) {
        val key = storedGroups[groupId]?.groupKey ?: return null
        val missing = SyncBundleCodec.diffMissingEvents(groupEventsCache[groupId].orEmpty(), remotePrefixes)
        if (missing.isEmpty()) return null
        SyncBundleCodec.encode(groupId, missing, key)
    }

    fun applyRemoteBundle(bundleBytes: ByteArray): List<GroupEvent> {
        val groupId = SyncBundleCodec.peekGroupId(bundleBytes)
        val key = getGroupKey(groupId) ?: return emptyList()
        val decoded = SyncBundleCodec.decode(bundleBytes, key)
        val valid = decoded.events.filter { it.groupId == groupId && it.hasValidEventId() }
        return appendEventsInternal(groupId, valid, notifySync = false)
    }

    /** Экспортирует резервный файл .razdeli (включает ключ группы, чтобы файл мог принять и новый друг). */
    @OptIn(ExperimentalSerializationApi::class)
    fun exportShareFileBytes(groupId: String): ByteArray {
        val key = requireNotNull(storedGroups[groupId]?.groupKey) { "Unknown group $groupId" }
        val bundle = SyncBundleCodec.encode(groupId, getGroupEvents(groupId), key)
        val envelope = RazdeliShareFileEnvelope(
            groupId = groupId,
            groupKey = key,
            bundleBytes = bundle,
        )
        return SHARE_FILE_MAGIC + Cbor.Default.encodeToByteArray(envelope)
    }

    /** Импортирует файл .razdeli (поддерживает и обёртку RZFL с ключом, и сырой пакет RZDL). */
    @OptIn(ExperimentalSerializationApi::class)
    fun importShareFileBytes(rawBytes: ByteArray): ImportOutcome {
        val hasEnvelope = rawBytes.size > SHARE_FILE_MAGIC.size &&
            rawBytes.copyOfRange(0, SHARE_FILE_MAGIC.size).contentEquals(SHARE_FILE_MAGIC)

        return if (hasEnvelope) {
            val env = Cbor.Default.decodeFromByteArray<RazdeliShareFileEnvelope>(
                rawBytes.copyOfRange(SHARE_FILE_MAGIC.size, rawBytes.size)
            )
            val wasNew = env.groupId !in storedGroups
            if (wasNew) {
                val stored = StoredGroup(env.groupId, env.groupKey, System.currentTimeMillis())
                storedGroups[env.groupId] = stored
                groupEventsCache[env.groupId] = mutableListOf()
                db.upsertGroup(stored)
            }
            val added = applyRemoteBundle(env.bundleBytes)
            if (wasNew) {
                registerJoinedGroup(env.groupId, env.groupKey)
                selectGroup(env.groupId)
            }
            val groupName = GroupStateReducer.reduce(env.groupId, getGroupEvents(env.groupId)).name.ifEmpty { "Группа" }
            ImportOutcome(
                groupId = env.groupId,
                groupName = groupName,
                addedEventsCount = added.size,
                joinedNewGroup = wasNew,
            )
        } else {
            val groupId = SyncBundleCodec.peekGroupId(rawBytes)
            val added = applyRemoteBundle(rawBytes)
            val groupName = GroupStateReducer.reduce(groupId, getGroupEvents(groupId)).name.ifEmpty { "Группа" }
            ImportOutcome(
                groupId = groupId,
                groupName = groupName,
                addedEventsCount = added.size,
                joinedNewGroup = false,
            )
        }
    }

    private fun appendEventsInternal(
        groupId: String,
        events: List<GroupEvent>,
        notifySync: Boolean,
    ): List<GroupEvent> {
        if (events.isEmpty()) return emptyList()
        val inserted = synchronized(stateLock) {
            val ins = db.insertEvents(events)
            if (ins.isEmpty()) return emptyList()

            val cache = groupEventsCache.getOrPut(groupId) { mutableListOf() }
            cache += ins
            ins.forEach { clock.observe(it.hlc, System.currentTimeMillis()) }

            refreshGroupList()
            if (_activeGroupId.value == groupId) {
                recomputeActiveState(resetPresence = false)
            }
            ins
        }
        if (notifySync) {
            localEventListeners.forEach { listener ->
                runCatching { listener(groupId, inserted) }
            }
        }
        return inserted
    }

    private fun refreshGroupList() {
        _groups.value = storedGroups.values
            .sortedByDescending { it.lastOpenedAtMs }
            .map { g ->
                val st = GroupStateReducer.reduce(g.groupId, groupEventsCache[g.groupId].orEmpty())
                GroupListItem(
                    groupId = g.groupId,
                    name = st.name.ifEmpty { "Без названия" },
                    memberCount = st.members.size,
                    receiptCount = st.receipts.size,
                )
            }
    }

    private fun recomputeActiveState(resetPresence: Boolean) {
        val gid = _activeGroupId.value ?: return
        val state = GroupStateReducer.reduce(gid, groupEventsCache[gid].orEmpty())
        _activeGroupState.value = state
        val nextPresence = if (resetPresence || _presentMemberIds.value.isEmpty()) {
            state.members.keys
        } else {
            val existing = _presentMemberIds.value.intersect(state.members.keys)
            existing.ifEmpty { state.members.keys }
        }
        _presentMemberIds.value = nextPresence
        _activeBalanceSummary.value = BalanceCalculator.calculateGroupBalances(state, nextPresence)
    }

    private fun buildSignedEvent(
        groupId: String,
        author: LocalProfile,
        payload: EventPayload,
        hlcOverride: Hlc? = null,
    ): GroupEvent {
        val hlc = hlcOverride ?: clock.tick(System.currentTimeMillis())
        val unsigned = GroupEvent.createUnsigned(groupId, author.memberId, hlc, payload)
        val sig = EcdsaP256Signer.sign(unsigned.toUnsigned().canonicalBytes(), author.privateKeyDer)
        return unsigned.copy(signature = sig)
    }

    private fun buildDemoEvents(groupId: String, me: LocalProfile): List<GroupEvent> {
        val now = System.currentTimeMillis()
        val dimaId = "demo-dima"
        val katyaId = "demo-katya"
        val sashaId = "demo-sasha"
        val out = mutableListOf<GroupEvent>()

        out += buildSignedEvent(groupId, me, EventPayload.MemberUpserted(dimaId, "Дима", "#E67E35"))
        out += buildSignedEvent(groupId, me, EventPayload.MemberUpserted(katyaId, "Катя", "#27AE8B"))
        out += buildSignedEvent(groupId, me, EventPayload.MemberUpserted(sashaId, "Саша", "#9061F9"))

        val r1 = "demo-r1"
        out += buildSignedEvent(
            groupId,
            me,
            EventPayload.ReceiptUpserted(
                receiptId = r1,
                paidByMemberId = me.memberId,
                merchantName = "Пицца и Бар",
                purchasedAtMs = now - 1000L * 60 * 35,
                items = listOf(
                    ReceiptItemData("i1", "Пицца Пепперони", 1000, 89_000),
                    ReceiptItemData("i2", "Пицца Четыре сыра", 1000, 94_000),
                    ReceiptItemData("i3", "Бургер классический", 1000, 62_000),
                    ReceiptItemData("i4", "Картофель фри большой", 1000, 34_000),
                    ReceiptItemData("i5", "Сидр грушевый (2 бокала)", 1000, 78_000),
                    ReceiptItemData("i6", "Крафтовый IPA", 1000, 45_000),
                    ReceiptItemData("i7", "Лимонад маракуйя", 1000, 32_000),
                ),
                adjustments = listOf(
                    ReceiptAdjustmentData("a1", AdjustmentKind.TIP, "Чаевые 10%", 43_400, SplitMode.PROPORTIONAL)
                ),
            ),
        )
        listOf(
            Triple("i1", me.memberId, 1), Triple("i1", dimaId, 1), Triple("i1", katyaId, 1),
            Triple("i2", katyaId, 1), Triple("i2", sashaId, 1),
            Triple("i3", dimaId, 1),
            Triple("i4", me.memberId, 1), Triple("i4", dimaId, 1),
            Triple("i5", katyaId, 1), Triple("i5", sashaId, 1),
        ).forEach { (itemId, memberId, w) ->
            out += buildSignedEvent(groupId, me, EventPayload.ItemShareSet(r1, itemId, memberId, w))
        }

        val r2 = "demo-r2"
        out += buildSignedEvent(
            groupId,
            me,
            EventPayload.ReceiptUpserted(
                receiptId = r2,
                paidByMemberId = katyaId,
                merchantName = "ВкусВилл",
                purchasedAtMs = now - 1000L * 60 * 60 * 24 * 2,
                items = listOf(
                    ReceiptItemData("j1", "Сыры и нарезка", 1000, 118_000),
                    ReceiptItemData("j2", "Вино красное сухое", 1000, 149_000),
                    ReceiptItemData("j3", "Фрукты и снеки", 1000, 76_000),
                    ReceiptItemData("j4", "Безалкогольное пиво", 1000, 42_000),
                ),
            ),
        )
        listOf(
            Triple("j1", me.memberId, 1), Triple("j1", dimaId, 1), Triple("j1", katyaId, 1), Triple("j1", sashaId, 1),
            Triple("j2", me.memberId, 1), Triple("j2", katyaId, 1), Triple("j2", sashaId, 1),
            Triple("j3", me.memberId, 1), Triple("j3", dimaId, 1), Triple("j3", katyaId, 1), Triple("j3", sashaId, 1),
            Triple("j4", dimaId, 2),
        ).forEach { (itemId, memberId, w) ->
            out += buildSignedEvent(groupId, me, EventPayload.ItemShareSet(r2, itemId, memberId, w))
        }

        return out
    }

    companion object {
        private val SHARE_FILE_MAGIC = byteArrayOf('R'.code.toByte(), 'Z'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte())
    }
}
