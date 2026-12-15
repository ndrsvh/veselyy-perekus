package com.razdeli.domain.crdt

import com.razdeli.domain.money.MoneyMath
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.encodeToByteArray

@Serializable
enum class AdjustmentKind {
    DELIVERY,
    TIP,
    SERVICE_FEE,
    DISCOUNT,
}

@Serializable
enum class SplitMode {
    PROPORTIONAL,
    EQUAL,
}

@Serializable
data class ReceiptItemData(
    val itemId: String,
    val name: String,
    val quantityMillis: Int = 1000,
    val totalMinor: Long,
) {
    /** Целое число штук для дискретных позиций (`2000` -> `2`, `1000` или весовые `1500` -> `1`). */
    val discreteUnits: Int
        get() = if (quantityMillis >= 2000 && quantityMillis % 1000 == 0) quantityMillis / 1000 else 1

    /** `true`, если в строке больше 1 целой штуки (например, `2 шт`, `3 шт`). */
    val isMultiUnit: Boolean
        get() = discreteUnits > 1

    /** Цена за 1 шт (в копейках), округлённая для подсказки в UI. */
    val unitPriceMinor: Long
        get() = if (discreteUnits > 1) {
            (totalMinor + discreteUnits / 2L) / discreteUnits
        } else {
            totalMinor
        }

    fun formatQuantityShort(): String = when {
        quantityMillis == 1000 -> "1 шт"
        quantityMillis % 1000 == 0 -> "${quantityMillis / 1000} шт"
        else -> {
            val whole = quantityMillis / 1000
            val frac = (quantityMillis % 1000).toString().padStart(3, '0').trimEnd('0')
            "$whole,$frac"
        }
    }
}

@Serializable
data class ReceiptAdjustmentData(
    val adjustmentId: String,
    val kind: AdjustmentKind,
    val title: String,
    val amountMinor: Long,
    val splitMode: SplitMode = SplitMode.PROPORTIONAL,
)

@Serializable
sealed interface EventPayload {

    @Serializable
    @SerialName("group_created")
    data class GroupCreated(
        val name: String,
        val currency: String = "RUB",
    ) : EventPayload

    @Serializable
    @SerialName("member_upserted")
    data class MemberUpserted(
        val memberId: String,
        val displayName: String,
        val avatarColorHex: String,
        val publicKeyDer: ByteArray = ByteArray(0),
    ) : EventPayload {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is MemberUpserted) return false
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

    @Serializable
    @SerialName("receipt_upserted")
    data class ReceiptUpserted(
        val receiptId: String,
        val paidByMemberId: String,
        val merchantName: String,
        val purchasedAtMs: Long,
        val items: List<ReceiptItemData>,
        val adjustments: List<ReceiptAdjustmentData> = emptyList(),
    ) : EventPayload

    @Serializable
    @SerialName("receipt_deleted")
    data class ReceiptDeleted(
        val receiptId: String,
    ) : EventPayload

    @Serializable
    @SerialName("item_share_set")
    data class ItemShareSet(
        val receiptId: String,
        val itemId: String,
        val memberId: String,
        val weight: Int,
    ) : EventPayload

    @Serializable
    @SerialName("settlement_recorded")
    data class SettlementRecorded(
        val settlementId: String,
        val fromMemberId: String,
        val toMemberId: String,
        val amountMinor: Long,
        val note: String = "",
        val settledAtMs: Long,
    ) : EventPayload

    @Serializable
    @SerialName("settlement_voided")
    data class SettlementVoided(
        val settlementId: String,
    ) : EventPayload
}

@Serializable
data class UnsignedGroupEvent(
    val groupId: String,
    val authorId: String,
    val hlc: Hlc,
    val payload: EventPayload,
) {
    @OptIn(ExperimentalSerializationApi::class)
    fun canonicalBytes(): ByteArray = Cbor.Default.encodeToByteArray(this)

    fun computeEventId(): String = MoneyMath.sha256(canonicalBytes()).toHex()
}

@Serializable
data class GroupEvent(
    val eventId: String,
    val groupId: String,
    val authorId: String,
    val hlc: Hlc,
    val payload: EventPayload,
    val signature: ByteArray = ByteArray(0),
) {
    fun toUnsigned(): UnsignedGroupEvent = UnsignedGroupEvent(
        groupId = groupId,
        authorId = authorId,
        hlc = hlc,
        payload = payload,
    )

    fun hasValidEventId(): Boolean = eventId == toUnsigned().computeEventId()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GroupEvent) return false
        return eventId == other.eventId &&
            groupId == other.groupId &&
            authorId == other.authorId &&
            hlc == other.hlc &&
            payload == other.payload &&
            signature.contentEquals(other.signature)
    }

    override fun hashCode(): Int {
        var result = eventId.hashCode()
        result = 31 * result + groupId.hashCode()
        result = 31 * result + authorId.hashCode()
        result = 31 * result + hlc.hashCode()
        result = 31 * result + payload.hashCode()
        result = 31 * result + signature.contentHashCode()
        return result
    }

    companion object {
        fun createUnsigned(
            groupId: String,
            authorId: String,
            hlc: Hlc,
            payload: EventPayload,
            signature: ByteArray = ByteArray(0),
        ): GroupEvent {
            val unsigned = UnsignedGroupEvent(groupId, authorId, hlc, payload)
            return GroupEvent(
                eventId = unsigned.computeEventId(),
                groupId = groupId,
                authorId = authorId,
                hlc = hlc,
                payload = payload,
                signature = signature,
            )
        }
    }
}

internal fun ByteArray.toHex(): String = buildString(size * 2) {
    for (b in this@toHex) {
        val v = b.toInt() and 0xFF
        append(HEX_CHARS[v ushr 4])
        append(HEX_CHARS[v and 0x0F])
    }
}

private val HEX_CHARS = "0123456789abcdef".toCharArray()
