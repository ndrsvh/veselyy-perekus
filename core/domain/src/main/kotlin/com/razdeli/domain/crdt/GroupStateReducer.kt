package com.razdeli.domain.crdt

data class MemberState(
    val memberId: String,
    val displayName: String,
    val avatarColorHex: String,
    val publicKeyDer: ByteArray = ByteArray(0),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MemberState) return false
        return memberId == other.memberId &&
            displayName == other.displayName &&
            avatarColorHex == other.avatarColorHex &&
            publicKeyDer.contentEquals(other.publicKeyDer)
    }

    override fun hashCode(): Int {
        var result = memberId.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + avatarColorHex.hashCode()
        result = 31 * result + publicKeyDer.contentHashCode()
        return result
    }
}

data class ReceiptState(
    val receiptId: String,
    val paidByMemberId: String,
    val merchantName: String,
    val purchasedAtMs: Long,
    val items: List<ReceiptItemData>,
    val adjustments: List<ReceiptAdjustmentData>,
    /** Карта itemId -> (memberId -> weight > 0). */
    val sharesByItemId: Map<String, Map<String, Int>>,
    val updatedAt: Hlc,
) {
    val totalMinor: Long
        get() = items.sumOf { it.totalMinor } + adjustments.sumOf { it.amountMinor }
}

data class SettlementState(
    val settlementId: String,
    val fromMemberId: String,
    val toMemberId: String,
    val amountMinor: Long,
    val note: String,
    val settledAtMs: Long,
)

data class GroupState(
    val groupId: String,
    val name: String,
    val currency: String,
    val members: Map<String, MemberState>,
    val receipts: Map<String, ReceiptState>,
    val settlements: Map<String, SettlementState>,
    val knownEventIds: Set<String>,
)

/**
 * Детерминированный редьюсер CRDT-лога событий в состояние группы.
 * Не зависит от порядка поступления событий и безопасно пропускает дубликаты.
 */
object GroupStateReducer {

    /** Маркер объединённого (скрытого) дубля участника без изменения CBOR-схемы. */
    const val MERGED_MEMBER_PREFIX = "__merged__:"

    private data class ShareKey(val receiptId: String, val itemId: String, val memberId: String)
    private data class Lww<T>(val hlc: Hlc, val eventId: String, val value: T) {
        fun isNewerThan(other: Lww<*>?): Boolean {
            if (other == null) return true
            val cmp = hlc.compareTo(other.hlc)
            return if (cmp != 0) cmp > 0 else eventId > other.eventId
        }
    }

    fun reduce(groupId: String, events: Collection<GroupEvent>): GroupState {
        val uniqueEvents = LinkedHashMap<String, GroupEvent>(events.size)
        for (e in events) {
            if (e.groupId == groupId) {
                uniqueEvents[e.eventId] = e
            }
        }

        val ordered = uniqueEvents.values.sortedWith(
            compareBy<GroupEvent> { it.hlc }.thenBy { it.eventId }
        )

        var groupMeta: Lww<EventPayload.GroupCreated>? = null
        val membersLww = LinkedHashMap<String, Lww<MemberState>>()
        val receiptsLww = LinkedHashMap<String, Lww<EventPayload.ReceiptUpserted?>>()
        val sharesLww = LinkedHashMap<ShareKey, Lww<Int>>()
        val settlementsLww = LinkedHashMap<String, Lww<SettlementState?>>()

        for (event in ordered) {
            when (val p = event.payload) {
                is EventPayload.GroupCreated -> {
                    val candidate = Lww(event.hlc, event.eventId, p)
                    if (candidate.isNewerThan(groupMeta)) groupMeta = candidate
                }

                is EventPayload.MemberUpserted -> {
                    val candidate = Lww(
                        event.hlc,
                        event.eventId,
                        MemberState(p.memberId, p.displayName, p.avatarColorHex, p.publicKeyDer),
                    )
                    if (candidate.isNewerThan(membersLww[p.memberId])) {
                        membersLww[p.memberId] = candidate
                    }
                }

                is EventPayload.ReceiptUpserted -> {
                    val candidate = Lww<EventPayload.ReceiptUpserted?>(event.hlc, event.eventId, p)
                    if (candidate.isNewerThan(receiptsLww[p.receiptId])) {
                        receiptsLww[p.receiptId] = candidate
                    }
                }

                is EventPayload.ReceiptDeleted -> {
                    val candidate = Lww<EventPayload.ReceiptUpserted?>(event.hlc, event.eventId, null)
                    if (candidate.isNewerThan(receiptsLww[p.receiptId])) {
                        receiptsLww[p.receiptId] = candidate
                    }
                }

                is EventPayload.ItemShareSet -> {
                    val key = ShareKey(p.receiptId, p.itemId, p.memberId)
                    val candidate = Lww(event.hlc, event.eventId, maxOf(0, p.weight))
                    if (candidate.isNewerThan(sharesLww[key])) {
                        sharesLww[key] = candidate
                    }
                }

                is EventPayload.SettlementRecorded -> {
                    val candidate = Lww<SettlementState?>(
                        event.hlc,
                        event.eventId,
                        SettlementState(
                            settlementId = p.settlementId,
                            fromMemberId = p.fromMemberId,
                            toMemberId = p.toMemberId,
                            amountMinor = p.amountMinor,
                            note = p.note,
                            settledAtMs = p.settledAtMs,
                        ),
                    )
                    if (candidate.isNewerThan(settlementsLww[p.settlementId])) {
                        settlementsLww[p.settlementId] = candidate
                    }
                }

                is EventPayload.SettlementVoided -> {
                    val candidate = Lww<SettlementState?>(event.hlc, event.eventId, null)
                    if (candidate.isNewerThan(settlementsLww[p.settlementId])) {
                        settlementsLww[p.settlementId] = candidate
                    }
                }
            }
        }

        // Собираем активные доли по чекам и позициям
        val sharesByReceipt = HashMap<String, HashMap<String, LinkedHashMap<String, Int>>>()
        for ((key, reg) in sharesLww) {
            if (reg.value > 0) {
                sharesByReceipt
                    .getOrPut(key.receiptId) { HashMap() }
                    .getOrPut(key.itemId) { LinkedHashMap() }[key.memberId] = reg.value
            }
        }

        val activeReceipts = LinkedHashMap<String, ReceiptState>()
        for ((receiptId, reg) in receiptsLww) {
            val data = reg.value ?: continue
            val validItemIds = data.items.map { it.itemId }.toSet()
            val rawShares = sharesByReceipt[receiptId].orEmpty()
            val filteredShares = rawShares.filterKeys { it in validItemIds }
            activeReceipts[receiptId] = ReceiptState(
                receiptId = receiptId,
                paidByMemberId = data.paidByMemberId,
                merchantName = data.merchantName,
                purchasedAtMs = data.purchasedAtMs,
                items = data.items,
                adjustments = data.adjustments,
                sharesByItemId = filteredShares,
                updatedAt = reg.hlc,
            )
        }

        val activeSettlements = LinkedHashMap<String, SettlementState>()
        for ((id, reg) in settlementsLww) {
            val value = reg.value ?: continue
            activeSettlements[id] = value
        }

        val activeMembers = LinkedHashMap<String, MemberState>()
        for ((id, reg) in membersLww) {
            val m = reg.value
            if (m.displayName.isNotBlank() && !m.avatarColorHex.startsWith(MERGED_MEMBER_PREFIX)) {
                activeMembers[id] = m
            }
        }

        return GroupState(
            groupId = groupId,
            name = groupMeta?.value?.name ?: "",
            currency = groupMeta?.value?.currency ?: "RUB",
            members = activeMembers,
            receipts = activeReceipts,
            settlements = activeSettlements,
            knownEventIds = uniqueEvents.keys.toSet(),
        )
    }
}
