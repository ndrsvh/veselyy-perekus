package com.razdeli.domain.sync

import com.razdeli.domain.sync.Bip340Schnorr.hexToBytes
import com.razdeli.domain.sync.Bip340Schnorr.toHex
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.Base64

@Serializable
data class NostrEvent(
    val id: String,
    val pubkey: String,
    @SerialName("created_at") val createdAt: Long,
    val kind: Int,
    val tags: List<List<String>>,
    val content: String,
    val sig: String,
)

/**
 * Протокол децентрализованной E2EE-синхронизации поверх открытых Nostr-релеев (NIP-01 + NIP-78).
 *
 * - Каждый пакет — это уже сжатый и зашифрованный ключом комнаты `SyncBundle` (AES-256-GCM),
 *   обёрнутый в Base64 и опубликованный как Nostr event `kind = 30078` (NIP-78 Application Data).
 * - Идентификатор канала (`#t` тег) вычисляется как `SHA-256("razdeli:nostr:channel:v1:" || groupKey)`.
 *   Релеи не знают ни названия комнаты, ни участников, ни сумм, ни даже самого `groupId`.
 * - Каждый пакет подписывается одноразовым (ephemeral) secp256k1 ключом: релеи не могут
 *   связать два события одного и того же пользователя из разных комнат.
 */
object NostrSyncProtocol {
    /** NIP-78 Application-Specific Data — хранится и индексируется публичными релеями. */
    const val SYNC_EVENT_KIND = 30078

    /** Срок жизни события на релеях по NIP-40 (90 дней); локальная копия на телефонах вечна. */
    private const val EXPIRATION_SECONDS = 90L * 24L * 3600L

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Анонимный 64-символьный hex-тег канала комнаты, выводимый только из `groupKey`.
     */
    fun deriveChannelTag(groupKey: ByteArray): String {
        val prefix = "razdeli:nostr:channel:v1:".toByteArray(Charsets.UTF_8)
        val input = ByteArray(prefix.size + groupKey.size)
        System.arraycopy(prefix, 0, input, 0, prefix.size)
        System.arraycopy(groupKey, 0, input, prefix.size, groupKey.size)
        return Bip340Schnorr.sha256(input).toHex()
    }

    /**
     * Короткий 12-символьный анонимный хеш комнаты для LAN mDNS TXT-записей.
     */
    fun deriveLanDigest(groupKey: ByteArray): String {
        val prefix = "razdeli:lan:v1:".toByteArray(Charsets.UTF_8)
        val input = ByteArray(prefix.size + groupKey.size)
        System.arraycopy(prefix, 0, input, 0, prefix.size)
        System.arraycopy(groupKey, 0, input, prefix.size, groupKey.size)
        return Bip340Schnorr.sha256(input).toHex().take(12)
    }

    /**
     * Создаёт подписанное Nostr-событие с зашифрованным `SyncBundle` внутри.
     */
    fun createSignedSyncEvent(
        groupKey: ByteArray,
        bundleBytes: ByteArray,
        createdAtSec: Long = System.currentTimeMillis() / 1000L,
        ephemeralSecretKey: ByteArray = Bip340Schnorr.generatePrivateKey(),
    ): NostrEvent {
        val pubkeyHex = Bip340Schnorr.publicKey(ephemeralSecretKey).toHex()
        val channelTag = deriveChannelTag(groupKey)
        val contentB64 = Base64.getEncoder().encodeToString(bundleBytes)
        // Уникальный d-тег (хеш бандла), чтобы kind 30078 не перезаписывал предыдущие бандлы.
        val dTag = Bip340Schnorr.sha256(bundleBytes).toHex().take(24)
        val expiration = (createdAtSec + EXPIRATION_SECONDS).toString()

        val tags = listOf(
            listOf("d", dTag),
            listOf("t", channelTag),
            listOf("expiration", expiration),
        )

        val idBytes = computeEventIdBytes(pubkeyHex, createdAtSec, SYNC_EVENT_KIND, tags, contentB64)
        val idHex = idBytes.toHex()
        val sigHex = Bip340Schnorr.sign(idBytes, ephemeralSecretKey).toHex()

        return NostrEvent(
            id = idHex,
            pubkey = pubkeyHex,
            createdAt = createdAtSec,
            kind = SYNC_EVENT_KIND,
            tags = tags,
            content = contentB64,
            sig = sigHex,
        )
    }

    /** Проверяет целостность `id` и подписи `sig` входящего Nostr-события. */
    fun verifyEvent(event: NostrEvent): Boolean {
        return runCatching {
            val expectedId = computeEventIdBytes(
                event.pubkey,
                event.createdAt,
                event.kind,
                event.tags,
                event.content,
            )
            if (expectedId.toHex() != event.id.lowercase()) return false
            Bip340Schnorr.verify(
                msg32 = expectedId,
                pubkey32 = event.pubkey.hexToBytes(),
                sig64 = event.sig.hexToBytes(),
            )
        }.getOrDefault(false)
    }

    /** Извлекает сырые байты `SyncBundle` из проверенного Nostr-события. */
    fun extractBundleBytes(event: NostrEvent): ByteArray? {
        if (event.kind != SYNC_EVENT_KIND) return null
        if (!verifyEvent(event)) return null
        return runCatching { Base64.getDecoder().decode(event.content.trim()) }.getOrNull()
    }

    /** Формирует клиентское WebSocket-сообщение `["EVENT", <event>]`. */
    fun buildPublishFrame(event: NostrEvent): String {
        val eventEl = json.encodeToJsonElement(NostrEvent.serializer(), event)
        return buildJsonArray {
            add(JsonPrimitive("EVENT"))
            add(eventEl)
        }.toString()
    }

    /** Формирует подписку `["REQ", subId, {"kinds":[30078], "#t":[...], "since":...}]`. */
    fun buildReqFrame(
        subscriptionId: String,
        channelTags: List<String>,
        sinceEpochSec: Long? = null,
        limit: Int = 200,
    ): String {
        val filter = buildJsonObject {
            put("kinds", buildJsonArray { add(JsonPrimitive(SYNC_EVENT_KIND)) })
            put("#t", buildJsonArray { channelTags.forEach { add(JsonPrimitive(it)) } })
            if (sinceEpochSec != null && sinceEpochSec > 0L) {
                put("since", sinceEpochSec)
            }
            put("limit", limit)
        }
        return buildJsonArray {
            add(JsonPrimitive("REQ"))
            add(JsonPrimitive(subscriptionId))
            add(filter)
        }.toString()
    }

    fun buildCloseFrame(subscriptionId: String): String = buildJsonArray {
        add(JsonPrimitive("CLOSE"))
        add(JsonPrimitive(subscriptionId))
    }.toString()

    sealed interface RelayMessage {
        data class Event(val subscriptionId: String, val event: NostrEvent) : RelayMessage
        data class Ok(val eventId: String, val accepted: Boolean, val message: String) : RelayMessage
        data class Eose(val subscriptionId: String) : RelayMessage
        data class Notice(val message: String) : RelayMessage
        data object Unknown : RelayMessage
    }

    fun parseRelayMessage(rawJson: String): RelayMessage {
        return runCatching {
            val arr = json.parseToJsonElement(rawJson).jsonArray
            val type = arr.getOrNull(0)?.jsonPrimitive?.content ?: return RelayMessage.Unknown
            when (type) {
                "EVENT" -> {
                    val subId = arr.getOrNull(1)?.jsonPrimitive?.content ?: return RelayMessage.Unknown
                    val evEl = arr.getOrNull(2)?.jsonObject ?: return RelayMessage.Unknown
                    val ev = json.decodeFromJsonElement(NostrEvent.serializer(), evEl)
                    RelayMessage.Event(subId, ev)
                }
                "OK" -> {
                    val evId = arr.getOrNull(1)?.jsonPrimitive?.content.orEmpty()
                    val ok = arr.getOrNull(2)?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                    val msg = arr.getOrNull(3)?.jsonPrimitive?.content.orEmpty()
                    RelayMessage.Ok(evId, ok, msg)
                }
                "EOSE" -> {
                    val subId = arr.getOrNull(1)?.jsonPrimitive?.content.orEmpty()
                    RelayMessage.Eose(subId)
                }
                "NOTICE" -> {
                    val msg = arr.getOrNull(1)?.jsonPrimitive?.content.orEmpty()
                    RelayMessage.Notice(msg)
                }
                else -> RelayMessage.Unknown
            }
        }.getOrDefault(RelayMessage.Unknown)
    }

    /** NIP-01 каноническая сериализация `[0, pubkey, created_at, kind, tags, content]`. */
    internal fun computeEventIdBytes(
        pubkey: String,
        createdAt: Long,
        kind: Int,
        tags: List<List<String>>,
        content: String,
    ): ByteArray {
        val canonical: JsonArray = buildJsonArray {
            add(JsonPrimitive(0))
            add(JsonPrimitive(pubkey))
            add(JsonPrimitive(createdAt))
            add(JsonPrimitive(kind))
            add(
                buildJsonArray {
                    tags.forEach { tag ->
                        add(buildJsonArray { tag.forEach { add(JsonPrimitive(it)) } })
                    }
                }
            )
            add(JsonPrimitive(content))
        }
        val serialized = json.encodeToString<JsonElement>(canonical)
        return Bip340Schnorr.sha256(serialized.toByteArray(Charsets.UTF_8))
    }
}
