package com.razdeli.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Локальное хранилище сжатых превью фото чеков (filesDir/receipt_photos/<receiptId>.jpg),
 * чтобы на экране разметки в любой момент можно было открыть и приблизить оригинал чека.
 */
class ReceiptPhotoStore(private val context: Context) {

    private val dir = File(context.filesDir, "receipt_photos").apply { mkdirs() }

    fun fileFor(receiptId: String): File = File(dir, "$receiptId.jpg")

    fun hasPhoto(receiptId: String): Boolean = fileFor(receiptId).let { it.exists() && it.length() > 1024L }

    fun saveFromUri(receiptId: String, uri: Uri): Boolean = runCatching {
        val bmp = decodeOrientedBitmap(context, uri, maxDimension = 1600) ?: return@runCatching false
        try {
            FileOutputStream(fileFor(receiptId)).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            true
        } finally {
            bmp.recycle()
        }
    }.getOrDefault(false)

    fun loadBitmap(receiptId: String): Bitmap? = runCatching {
        val file = fileFor(receiptId)
        if (!file.exists()) return@runCatching null
        BitmapFactory.decodeFile(file.absolutePath)
    }.getOrNull()

    fun deletePhoto(receiptId: String) {
        runCatching { fileFor(receiptId).delete() }
    }

    companion object {
        fun decodeOrientedBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val maxSide = max(bounds.outWidth, bounds.outHeight)
            if (maxSide <= 0) return@runCatching null

            var sampleSize = 1
            while (maxSide / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@runCatching null

            val rotationDegrees = context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f

            val upright = if (rotationDegrees == 0f) {
                rawBitmap
            } else {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                if (rotated !== rawBitmap) rawBitmap.recycle()
                rotated
            }

            val upMax = max(upright.width, upright.height)
            if (upMax > maxDimension) {
                val scale = maxDimension.toFloat() / upMax.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    upright,
                    (upright.width * scale).roundToInt().coerceAtLeast(1),
                    (upright.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                )
                if (scaled !== upright) upright.recycle()
                scaled
            } else {
                upright
            }
        }.getOrNull()
    }
}
