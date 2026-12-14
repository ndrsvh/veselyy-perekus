package com.razdeli.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

data class AvatarSpec(
    val colorHex: String,
    val emoji: String? = null,
) {
    fun encode(): String = if (emoji.isNullOrBlank()) colorHex else "$colorHex|$emoji"

    companion object {
        fun parse(raw: String): AvatarSpec {
            val parts = raw.split('|', limit = 2)
            val color = parts.getOrNull(0).orEmpty().ifBlank { "#1A73E8" }
            val emoji = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            return AvatarSpec(colorHex = color, emoji = emoji)
        }
    }
}

val AvatarEmojiOptions = listOf(
    "🍕", "🍔", "🍣", "🌮", "🍜", "🍩", "☕", "🥤",
    "🐱", "🦊", "🐼", "🐸", "🔥", "⚡", "👽", "😎",
)

/**
 * Локальное хранилище квадратных фото-аватарок участников (256x256 JPEG).
 * Аватарки-эмодзи кодируются прямо в avatarColorHex ("#HEX|🍕") и синхронизируются по Nearby/CRDT.
 */
class AvatarPhotoStore(private val context: Context) {

    private val dir = File(context.filesDir, "avatars").apply { mkdirs() }
    private val cache = LinkedHashMap<String, Bitmap>()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun fileFor(memberId: String): File = File(dir, "$memberId.jpg")

    fun hasPhoto(memberId: String): Boolean = fileFor(memberId).let { it.exists() && it.length() > 512L }

    fun saveFromUri(memberId: String, uri: Uri): Boolean = runCatching {
        val raw = ReceiptPhotoStore.decodeOrientedBitmap(context, uri, maxDimension = 512) ?: return@runCatching false
        val side = min(raw.width, raw.height)
        val x = (raw.width - side) / 2
        val y = (raw.height - side) / 2
        val square = Bitmap.createBitmap(raw, x, y, side, side)
        val scaled = Bitmap.createScaledBitmap(square, 256, 256, true)
        if (square !== raw) square.recycle()
        raw.recycle()

        FileOutputStream(fileFor(memberId)).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        synchronized(cache) {
            cache[memberId] = scaled
        }
        _revision.value++
        true
    }.getOrDefault(false)

    fun loadBitmap(memberId: String): Bitmap? {
        synchronized(cache) {
            cache[memberId]?.let { if (!it.isRecycled) return it }
        }
        val file = fileFor(memberId)
        if (!file.exists()) return null
        val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        synchronized(cache) {
            cache[memberId] = bmp
        }
        return bmp
    }

    fun deletePhoto(memberId: String) {
        synchronized(cache) {
            cache.remove(memberId)
        }
        runCatching { fileFor(memberId).delete() }
        _revision.value++
    }
}

val LocalAvatarPhotoStore = staticCompositionLocalOf<AvatarPhotoStore?> { null }
