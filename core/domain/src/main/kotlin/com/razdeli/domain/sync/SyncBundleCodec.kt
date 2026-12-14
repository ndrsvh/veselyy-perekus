package com.razdeli.domain.sync

import com.razdeli.domain.crdt.GroupEvent
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

data class DecodedSyncBundle(
    val groupId: String,
    val events: List<GroupEvent>,
)

/**
 * Кодирование/декодирование единого транспортного пакета SyncBundle
 * для Nearby Connections (P2P_STAR: плательщик-хост <-> друзья) и резервных файлов .razdeli.
 *
 * Бинарный формат:
 * [MAGIC "RZDL" (4B)] [VERSION=1 (1B)] [groupIdLen (2B)] [groupId UTF-8]
 * [nonce (12B)] [AES-256-GCM ciphertext over Deflate(CBOR(List<GroupEvent>))]
 */
object SyncBundleCodec {
    private val MAGIC = byteArrayOf('R'.code.toByte(), 'Z'.code.toByte(), 'D'.code.toByte(), 'L'.code.toByte())
    private const val FORMAT_VERSION: Byte = 1

    @OptIn(ExperimentalSerializationApi::class)
    fun encode(
        groupId: String,
        events: List<GroupEvent>,
        groupKey: ByteArray,
    ): ByteArray {
        val cborBytes = Cbor.Default.encodeToByteArray(events)
        val compressed = deflate(cborBytes)
        val groupIdBytes = groupId.toByteArray(Charsets.UTF_8)
        val (nonce, ciphertext) = AesGcmGroupCipher.encrypt(
            plaintext = compressed,
            groupKey = groupKey,
            aad = groupIdBytes,
        )

        val baos = ByteArrayOutputStream(MAGIC.size + 1 + 2 + groupIdBytes.size + nonce.size + ciphertext.size)
        DataOutputStream(baos).use { out ->
            out.write(MAGIC)
            out.writeByte(FORMAT_VERSION.toInt())
            out.writeShort(groupIdBytes.size)
            out.write(groupIdBytes)
            out.write(nonce)
            out.write(ciphertext)
        }
        return baos.toByteArray()
    }

    /** Извлекает groupId из заголовка пакета без расшифровки (чтобы выбрать нужный ключ группы). */
    fun peekGroupId(bundleBytes: ByteArray): String {
        val dis = DataInputStream(ByteArrayInputStream(bundleBytes))
        val magic = ByteArray(4)
        dis.readFully(magic)
        require(magic.contentEquals(MAGIC)) { "Invalid SyncBundle magic header" }
        val version = dis.readByte()
        require(version == FORMAT_VERSION) { "Unsupported SyncBundle version: $version" }
        val groupIdLen = dis.readUnsignedShort()
        val groupIdBytes = ByteArray(groupIdLen)
        dis.readFully(groupIdBytes)
        return String(groupIdBytes, Charsets.UTF_8)
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun decode(bundleBytes: ByteArray, groupKey: ByteArray): DecodedSyncBundle {
        val dis = DataInputStream(ByteArrayInputStream(bundleBytes))
        val magic = ByteArray(4)
        dis.readFully(magic)
        require(magic.contentEquals(MAGIC)) { "Invalid SyncBundle magic header" }
        val version = dis.readByte()
        require(version == FORMAT_VERSION) { "Unsupported SyncBundle version: $version" }
        val groupIdLen = dis.readUnsignedShort()
        val groupIdBytes = ByteArray(groupIdLen)
        dis.readFully(groupIdBytes)
        val groupId = String(groupIdBytes, Charsets.UTF_8)

        val nonce = ByteArray(AesGcmGroupCipher.NONCE_BYTES)
        dis.readFully(nonce)
        val ciphertext = dis.readAllBytes()

        val compressed = AesGcmGroupCipher.decrypt(
            ciphertext = ciphertext,
            nonce = nonce,
            groupKey = groupKey,
            aad = groupIdBytes,
        )
        val cborBytes = inflate(compressed)
        val events = Cbor.Default.decodeFromByteArray<List<GroupEvent>>(cborBytes)
        return DecodedSyncBundle(groupId = groupId, events = events)
    }

    /**
     * Вычисляет события, которых нет у собеседника по 8-байтным (16 hex-символов) префиксам eventId.
     * Используется при подключении гостя к хосту в Nearby для передачи только недостающей дельты.
     */
    fun diffMissingEvents(
        localEvents: Collection<GroupEvent>,
        remoteEventIdPrefixes: Set<String>,
        prefixHexLen: Int = 16,
    ): List<GroupEvent> = localEvents.filter { event ->
        event.eventId.take(prefixHexLen) !in remoteEventIdPrefixes
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buffer = ByteArray(1024)
            while (!deflater.finished()) {
                val count = deflater.deflate(buffer)
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflate(input: ByteArray): ByteArray {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream(input.size * 2)
            val buffer = ByteArray(1024)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0 && inflater.needsInput()) break
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }
}
