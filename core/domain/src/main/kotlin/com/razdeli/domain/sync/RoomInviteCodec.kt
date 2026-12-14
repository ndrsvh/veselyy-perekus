package com.razdeli.domain.sync

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import java.util.Base64

@Serializable
data class RoomInvitePayload(
    val v: Int = 1,
    val g: String,
    val k: ByteArray,
    val n: String = "",
)

data class DecodedRoomInvite(
    val groupId: String,
    val groupKey: ByteArray,
    val groupName: String,
)

/**
 * Компактный код-приглашение (`perekus://join?d=...`) для удалённого входа в комнату
 * без файлов `.razdeli` и без нахождения рядом по Bluetooth.
 *
 * Содержит только `groupId`, 32-байтный ключ шифрования `groupKey` и название комнаты.
 * После ввода кода или сканирования QR телефон сам подтягивает всю историю комнаты
 * с E2EE Nostr-релеев (или по локальному Wi-Fi mDNS).
 */
@OptIn(ExperimentalSerializationApi::class)
object RoomInviteCodec {
    const val SCHEME = "perekus"
    const val HOST = "join"
    const val PREFIX = "$SCHEME://$HOST?d="

    private val LINK_REGEX = Regex("""perekus://join\?d=([A-Za-z0-9_-]+)""")

    fun encodeLink(groupId: String, groupKey: ByteArray, groupName: String = ""): String {
        require(groupId.isNotBlank()) { "groupId cannot be blank" }
        require(groupKey.size == AesGcmGroupCipher.KEY_BYTES) { "groupKey must be 32 bytes" }
        val payload = RoomInvitePayload(
            v = 1,
            g = groupId,
            k = groupKey,
            n = groupName.trim().take(48),
        )
        val cbor = Cbor.Default.encodeToByteArray(payload)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(cbor)
        return "$PREFIX$encoded"
    }

    /**
     * Извлекает и проверяет приглашение из ссылки, QR-кода или целого сообщения из мессенджера.
     */
    fun decode(rawInput: String): DecodedRoomInvite? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val token = LINK_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            ?: trimmed.removePrefix(PREFIX).takeIf { it.matches(Regex("""^[A-Za-z0-9_-]{32,512}$""")) }
            ?: return null

        return runCatching {
            val cborBytes = Base64.getUrlDecoder().decode(token)
            val payload = Cbor.Default.decodeFromByteArray<RoomInvitePayload>(cborBytes)
            if (payload.v != 1) return null
            if (payload.g.isBlank() || payload.k.size != AesGcmGroupCipher.KEY_BYTES) return null
            DecodedRoomInvite(
                groupId = payload.g,
                groupKey = payload.k,
                groupName = payload.n.ifBlank { "Комната" },
            )
        }.getOrNull()
    }
}
