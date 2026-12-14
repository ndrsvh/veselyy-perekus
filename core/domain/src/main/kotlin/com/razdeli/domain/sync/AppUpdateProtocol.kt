package com.razdeli.domain.sync

import com.razdeli.domain.sync.Bip340Schnorr.toHex
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.InputStream
import java.security.MessageDigest

@Serializable
data class AppReleaseManifest(
    val versionCode: Int,
    val versionName: String,
    val changelog: String = "",
    val apkSha256: String,
    val apkSizeBytes: Long = 0L,
    val downloadUrls: List<String>,
    val publishedAtSec: Long = System.currentTimeMillis() / 1000L,
)

/**
 * Протокол децентрализованных обновлений приложения через открытые Nostr-релеи (NIP-78).
 *
 * - Разработчик публикует небольшой подписанный JSON-манифест (`kind = 30078`, `d = razdeli-app-release-v1`)
 *   с номером версии, списком изменений, ссылками на скачивание APK и его точным `SHA-256`.
 * - Приложение принимает манифест **только** если он подписан доверенным x-only ключом разработчика
 *   (BIP-340 Schnorr), и перед установкой сверяет `SHA-256` скачанного APK до последнего байта.
 */
object AppUpdateProtocol {
    const val RELEASE_D_TAG = "razdeli-app-release-v1"
    const val RELEASE_TOPIC_TAG = "razdeli-app-update-v1"

    /**
     * Зашитый публичный x-only ключ (secp256k1 / BIP-340) издателя релизов «Весёлого перекуса».
     * Приватный ключ хранится только у разработчика локально и никогда не попадает в репозиторий.
     */
    const val DEFAULT_PUBLISHER_PUBKEY = "48a6a5093aba25fdb4e25966a5a0bfacd1f02e665e0a188e16e78dd0fd8c0939"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun createSignedReleaseEvent(
        manifest: AppReleaseManifest,
        publisherSecretKey32: ByteArray,
        createdAtSec: Long = System.currentTimeMillis() / 1000L,
    ): NostrEvent {
        require(manifest.versionCode > 0) { "versionCode must be > 0" }
        require(manifest.apkSha256.length == 64) { "apkSha256 must be 64 hex chars" }
        require(manifest.downloadUrls.isNotEmpty()) { "downloadUrls must not be empty" }

        val pubkeyHex = Bip340Schnorr.publicKey(publisherSecretKey32).toHex()
        val content = json.encodeToString(manifest)
        val tags = listOf(
            listOf("d", RELEASE_D_TAG),
            listOf("t", RELEASE_TOPIC_TAG),
            listOf("v", manifest.versionCode.toString()),
        )
        val idBytes = NostrSyncProtocol.computeEventIdBytes(
            pubkey = pubkeyHex,
            createdAt = createdAtSec,
            kind = NostrSyncProtocol.SYNC_EVENT_KIND,
            tags = tags,
            content = content,
        )
        val sigHex = Bip340Schnorr.sign(idBytes, publisherSecretKey32).toHex()
        return NostrEvent(
            id = idBytes.toHex(),
            pubkey = pubkeyHex,
            createdAt = createdAtSec,
            kind = NostrSyncProtocol.SYNC_EVENT_KIND,
            tags = tags,
            content = content,
            sig = sigHex,
        )
    }

    /** Формирует Nostr REQ-фильтр для поиска последнего подписанного релиза от доверенного ключа. */
    fun buildReleaseQueryFrame(
        subscriptionId: String,
        publisherPubkey: String = DEFAULT_PUBLISHER_PUBKEY,
    ): String {
        val filter = buildJsonObject {
            put("kinds", buildJsonArray { add(JsonPrimitive(NostrSyncProtocol.SYNC_EVENT_KIND)) })
            put("authors", buildJsonArray { add(JsonPrimitive(publisherPubkey.lowercase())) })
            put("#d", buildJsonArray { add(JsonPrimitive(RELEASE_D_TAG)) })
            put("limit", 5)
        }
        return buildJsonArray {
            add(JsonPrimitive("REQ"))
            add(JsonPrimitive(subscriptionId))
            add(filter)
        }.toString()
    }

    /**
     * Проверяет, что событие подписано доверенным ключом разработчика и содержит валидный манифест.
     */
    fun verifyAndDecodeManifest(
        event: NostrEvent,
        trustedPublisherPubkeys: Set<String> = setOf(DEFAULT_PUBLISHER_PUBKEY),
    ): AppReleaseManifest? {
        if (event.kind != NostrSyncProtocol.SYNC_EVENT_KIND) return null
        val allowed = trustedPublisherPubkeys.map { it.lowercase() }.toSet()
        if (event.pubkey.lowercase() !in allowed) return null
        if (!NostrSyncProtocol.verifyEvent(event)) return null

        val manifest = runCatching {
            json.decodeFromString(AppReleaseManifest.serializer(), event.content)
        }.getOrNull() ?: return null

        if (manifest.versionCode <= 0) return null
        if (!manifest.apkSha256.matches(Regex("^[0-9a-fA-F]{64}$"))) return null
        val validUrls = manifest.downloadUrls.filter { it.startsWith("https://") || it.startsWith("http://") }
        if (validUrls.isEmpty()) return null
        return manifest.copy(
            apkSha256 = manifest.apkSha256.lowercase(),
            downloadUrls = validUrls,
        )
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    fun sha256Hex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            md.update(buf, 0, read)
        }
        return md.digest().toHex()
    }

    fun verifyApkIntegrity(actualSha256Hex: String, expectedSha256Hex: String): Boolean =
        actualSha256Hex.equals(expectedSha256Hex, ignoreCase = true)
}
