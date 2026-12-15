package com.razdeli.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

data class AvatarSpec(
    val colorHex: String,
    val emoji: String? = null,
    val sbpPhone: String? = null,
    val sbpBank: String? = null,
    val photoBase64: String? = null,
) {
    val hasSbp: Boolean
        get() = !sbpPhone.isNullOrBlank() || !sbpBank.isNullOrBlank()

    val hasSyncedPhoto: Boolean
        get() = !photoBase64.isNullOrBlank()

    fun formatSbpBadge(): String? {
        val bank = sbpBank?.trim().orEmpty()
        val phone = sbpPhone?.trim().orEmpty()
        return when {
            bank.isNotEmpty() && phone.isNotEmpty() -> "$bank, $phone"
            bank.isNotEmpty() -> bank
            phone.isNotEmpty() -> phone
            else -> null
        }
    }

    fun encode(): String {
        val cleanEmoji = emoji?.replace("|", "")?.trim().orEmpty()
        val cleanPhone = sbpPhone?.replace("|", "")?.trim().orEmpty()
        val cleanBank = sbpBank?.replace("|", "")?.trim().orEmpty()
        val cleanPhoto = photoBase64?.replace("|", "")?.trim().orEmpty()
        return when {
            cleanPhoto.isNotEmpty() ->
                "$colorHex|$cleanEmoji|$cleanPhone|$cleanBank|$cleanPhoto"
            cleanPhone.isNotEmpty() || cleanBank.isNotEmpty() ->
                "$colorHex|$cleanEmoji|$cleanPhone|$cleanBank"
            cleanEmoji.isNotEmpty() -> "$colorHex|$cleanEmoji"
            else -> colorHex
        }
    }

    companion object {
        fun parse(raw: String): AvatarSpec {
            val parts = raw.split('|')
            val color = parts.getOrNull(0).orEmpty().ifBlank { "#1A73E8" }
            val emoji = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            val phone = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
            val bank = parts.getOrNull(3)?.trim()?.takeIf { it.isNotEmpty() }
            val photo = parts.getOrNull(4)?.trim()?.takeIf { it.length > 32 }
            return AvatarSpec(
                colorHex = color,
                emoji = emoji,
                sbpPhone = phone,
                sbpBank = bank,
                photoBase64 = photo,
            )
        }
    }
}

val SbpBankPresets = listOf(
    "Т-Банк",
    "Сбер",
    "Альфа",
    "ВТБ",
    "Озон Банк",
    "Яндекс Пэй",
)

val AvatarEmojiOptions = listOf(
    "🍕", "🍔", "🍣", "🌮", "🍜", "🍩", "☕", "🥤",
    "🐱", "🦊", "🐼", "🐸", "🔥", "⚡", "👽", "😎",
)

/**
 * Хранилище квадратных фото-аватарок участников:
 * - Локально хранит чёткую 256×256 JPEG-версию для владельца.
 * - Для синхронизации по Nostr / Wi-Fi LAN / Nearby / .razdeli сжимает миниатюру 96×96 JPEG (~2–3.5 КБ)
 *   в Base64 и кодирует в 5-е поле AvatarSpec внутри CRDT-события MemberUpserted.
 */
class AvatarPhotoStore(private val context: Context) {

    private val dir = File(context.filesDir, "avatars").apply { mkdirs() }
    private val localCache = LinkedHashMap<String, Bitmap>()
    private val localThumbB64Cache = LinkedHashMap<String, String>()
    private val syncedPhotoCache = object : LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 64
    }

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun fileFor(memberId: String): File = File(dir, "$memberId.jpg")
    private fun thumbMetaFileFor(memberId: String): File = File(dir, "$memberId.b64")

    fun hasPhoto(memberId: String): Boolean = fileFor(memberId).let { it.exists() && it.length() > 512L }

    /**
     * Сохраняет локальный HD-файл 256×256 и возвращает компактный Base64 миниатюры 96×96 (~2–3.5 КБ)
     * для немедленной синхронизации по CRDT со всеми участниками комнаты.
     */
    fun saveFromUriWithSyncBase64(memberId: String, uri: Uri): String? = runCatching {
        val raw = ReceiptPhotoStore.decodeOrientedBitmap(context, uri, maxDimension = 768) ?: return@runCatching null
        val side = min(raw.width, raw.height)
        val x = (raw.width - side) / 2
        val y = (raw.height - side) / 2
        val square = Bitmap.createBitmap(raw, x, y, side, side)
        val scaledHd = Bitmap.createScaledBitmap(square, 512, 512, true)
        if (square !== raw) square.recycle()
        raw.recycle()

        FileOutputStream(fileFor(memberId)).use { out ->
            scaledHd.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }

        val thumbB64 = compressBitmapToSyncBase64(scaledHd)
        runCatching { thumbMetaFileFor(memberId).writeText(thumbB64) }

        synchronized(localCache) {
            localCache[memberId] = scaledHd
            localThumbB64Cache[memberId] = thumbB64
        }
        _revision.value++
        thumbB64
    }.getOrNull()

    fun saveFromUri(memberId: String, uri: Uri): Boolean =
        saveFromUriWithSyncBase64(memberId, uri) != null

    /** Возвращает компактный Base64-снимок локальной аватарки (при необходимости генерирует из HD-файла). */
    fun loadSyncThumbnailBase64(memberId: String): String? {
        synchronized(localCache) {
            localThumbB64Cache[memberId]?.let { return it }
        }
        val metaFile = thumbMetaFileFor(memberId)
        if (metaFile.exists()) {
            val saved = runCatching { metaFile.readText().trim() }.getOrNull()?.takeIf { it.length > 32 }
            if (saved != null) {
                synchronized(localCache) { localThumbB64Cache[memberId] = saved }
                return saved
            }
        }
        val hd = loadBitmap(memberId) ?: return null
        val generated = compressBitmapToSyncBase64(hd)
        runCatching { metaFile.writeText(generated) }
        synchronized(localCache) { localThumbB64Cache[memberId] = generated }
        return generated
    }

    /**
     * Выбирает наилучший Bitmap для отрисовки аватарки:
     * - Если пришёл синхронизированный Base64 и он совпадает с локальным HD-файлом -> отдаём чёткий HD 256×256.
     * - Если пришёл синхронизированный Base64 от друга (или новее локального) -> декодируем и кешируем Base64.
     * - Если syncedPhotoBase64 == null -> фото удалено или не задано (отдаём null, чтобы показать эмодзи/инициалы).
     */
    fun resolveBitmap(memberId: String?, syncedPhotoBase64: String?): Bitmap? {
        if (syncedPhotoBase64.isNullOrBlank()) return null
        if (memberId != null && hasPhoto(memberId)) {
            val localThumb = loadSyncThumbnailBase64(memberId)
            if (localThumb == syncedPhotoBase64) {
                loadBitmap(memberId)?.let { return it }
            }
        }
        return decodeSyncedPhoto(syncedPhotoBase64)
    }

    fun decodeSyncedPhoto(photoBase64: String): Bitmap? {
        val cacheKey = "${photoBase64.length}_${photoBase64.hashCode()}"
        synchronized(syncedPhotoCache) {
            syncedPhotoCache[cacheKey]?.let { if (!it.isRecycled) return it }
        }
        val bmp = runCatching {
            val bytes = Base64.decode(photoBase64, Base64.URL_SAFE or Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull() ?: return null
        synchronized(syncedPhotoCache) {
            syncedPhotoCache[cacheKey] = bmp
        }
        return bmp
    }

    fun loadBitmap(memberId: String): Bitmap? {
        synchronized(localCache) {
            localCache[memberId]?.let { if (!it.isRecycled) return it }
        }
        val file = fileFor(memberId)
        if (!file.exists()) return null
        val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        synchronized(localCache) {
            localCache[memberId] = bmp
        }
        return bmp
    }

    fun deletePhoto(memberId: String) {
        synchronized(localCache) {
            localCache.remove(memberId)
            localThumbB64Cache.remove(memberId)
        }
        runCatching { fileFor(memberId).delete() }
        runCatching { thumbMetaFileFor(memberId).delete() }
        _revision.value++
    }

    private fun compressBitmapToSyncBase64(source: Bitmap): String {
        val thumb = if (source.width == 160 && source.height == 160) {
            source
        } else {
            Bitmap.createScaledBitmap(source, 160, 160, true)
        }
        val baos = ByteArrayOutputStream()
        var quality = 78
        var bytes: ByteArray
        do {
            baos.reset()
            thumb.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            bytes = baos.toByteArray()
            quality -= 10
        } while (bytes.size > 7200 && quality >= 38)
        if (thumb !== source) thumb.recycle()
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}

val LocalAvatarPhotoStore = staticCompositionLocalOf<AvatarPhotoStore?> { null }
