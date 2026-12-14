package com.razdeli.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.razdeli.domain.ocr.FnsQrData
import com.razdeli.domain.ocr.FnsQrParser
import com.razdeli.domain.ocr.HeuristicReceiptParser
import com.razdeli.domain.ocr.ParsedReceipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max

data class ReceiptScanOutcome(
    val parsed: ParsedReceipt,
    val qrFound: Boolean,
    val ocrModelsInstalled: Boolean,
    val usedLocalVlm: Boolean,
    val statusNote: String,
)

/**
 * Координатор 100% офлайн-сканирования чека на устройстве:
 * 1) Декодирует изображение с учётом EXIF-поворота камеры.
 * 2) Считывает QR ФНС через ML Kit Barcode (контрольная сумма до копейки).
 * 3) Снимает черновые строки через встроенный PaddleOCR (ONNX).
 * 4) Если загружена локальная VLM (Gemma 4 E2B, LiteRT-LM) — прогоняет фото + OCR-подсказку + QR
 *    прямо на устройстве, получая чистые русские названия и точную структуру чека.
 */
class ReceiptScanCoordinator(
    private val context: Context,
    private val modelManager: LocalModelManager? = null,
    private val vlmEngine: LocalVlmReceiptEngine? = null,
) {

    private val ocrEngine = PaddleOcrEngine(context)
    private val barcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
    )

    fun createCaptureUri(): Uri {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun scanImageUri(
        uri: Uri,
        preferVlm: Boolean = true,
        onProgress: (String) -> Unit = {},
    ): ReceiptScanOutcome = withContext(Dispatchers.Default) {
        onProgress("Открываю фото чека…")
        val bitmap = decodeScaledBitmap(uri, maxDimension = 1800)
            ?: return@withContext ReceiptScanOutcome(
                parsed = HeuristicReceiptParser.parse(emptyList(), null),
                qrFound = false,
                ocrModelsInstalled = ocrEngine.hasModels(),
                usedLocalVlm = false,
                statusNote = "Не удалось открыть изображение",
            )

        try {
            onProgress("Ищу QR-код ФНС…")
            val qrData = scanFnsQr(bitmap)

            onProgress("Считываю текст с чека…")
            val ocrRes = ocrEngine.recognize(bitmap)
            val heuristicParsed = when (ocrRes) {
                is OcrRunResult.Success -> HeuristicReceiptParser.parse(ocrRes.boxes, qrData)
                else -> HeuristicReceiptParser.parse(emptyList(), qrData)
            }
            val rawLines = heuristicParsed.rawLines

            // Если установлена и включена локальная VLM (Gemma 4 E2B) — разбираем фото нейросетью на устройстве
            val vlmState = modelManager?.state?.value
            val modelPath = vlmState?.installedFilePath
            if (preferVlm && vlmEngine != null && vlmState != null && vlmState.isReadyAndEnabled && !modelPath.isNullOrBlank()) {
                when (val vlmRes = vlmEngine.parseReceipt(modelPath, bitmap, qrData, rawLines, onProgress)) {
                    is VlmRunResult.Success -> {
                        val sec = String.format(java.util.Locale.US, "%.1f", vlmRes.elapsedMs / 1000.0)
                        val note = when {
                            qrData != null && vlmRes.parsed.discrepancyMinor == 0L ->
                                "${vlmState.modelName} (${vlmRes.backendLabel}, ${sec} с) и QR ФНС сошлись до копейки"
                            qrData != null ->
                                "${vlmState.modelName} (${vlmRes.backendLabel}, ${sec} с) разобрала чек, проверьте расхождение с QR"
                            else ->
                                "Разобрано локально через ${vlmState.modelName} (${vlmRes.backendLabel}, ${sec} с)"
                        }
                        return@withContext ReceiptScanOutcome(
                            parsed = vlmRes.parsed,
                            qrFound = qrData != null,
                            ocrModelsInstalled = ocrRes is OcrRunResult.Success,
                            usedLocalVlm = true,
                            statusNote = note,
                        )
                    }

                    is VlmRunResult.Error -> {
                        val fallbackNote = "Локальный ИИ не сработал (${vlmRes.message}), показан быстрый OCR"
                        return@withContext ReceiptScanOutcome(
                            parsed = heuristicParsed,
                            qrFound = qrData != null,
                            ocrModelsInstalled = ocrRes is OcrRunResult.Success,
                            usedLocalVlm = false,
                            statusNote = fallbackNote,
                        )
                    }
                }
            }

            when (ocrRes) {
                is OcrRunResult.Success -> {
                    val note = when {
                        qrData != null && heuristicParsed.discrepancyMinor == 0L ->
                            "Быстрый OCR и QR ФНС сошлись до копейки"
                        qrData != null ->
                            "QR ФНС найден, проверьте строки (для чистых названий загрузите Gemma 4)"
                        heuristicParsed.items.isNotEmpty() ->
                            "Распознано быстрым OCR (для лучшего качества загрузите Gemma 4)"
                        else -> "Текст не распознан, введите позиции вручную"
                    }
                    ReceiptScanOutcome(
                        parsed = heuristicParsed,
                        qrFound = qrData != null,
                        ocrModelsInstalled = true,
                        usedLocalVlm = false,
                        statusNote = note,
                    )
                }

                is OcrRunResult.ModelsMissing -> {
                    val note = if (qrData != null) {
                        "QR ФНС считан (итог зафиксирован). Загрузите Gemma 4 для точного разбора."
                    } else {
                        "QR ФНС не найден. Загрузите локальную модель Gemma 4 для авточтения."
                    }
                    ReceiptScanOutcome(
                        parsed = heuristicParsed,
                        qrFound = qrData != null,
                        ocrModelsInstalled = false,
                        usedLocalVlm = false,
                        statusNote = note,
                    )
                }

                is OcrRunResult.Error -> {
                    ReceiptScanOutcome(
                        parsed = heuristicParsed,
                        qrFound = qrData != null,
                        ocrModelsInstalled = ocrEngine.hasModels(),
                        usedLocalVlm = false,
                        statusNote = if (qrData != null) "QR ФНС считан, но OCR вернул ошибку: ${ocrRes.message}" else ocrRes.message,
                    )
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun scanFnsQr(bitmap: Bitmap): FnsQrData? = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        barcodeScanner.process(image)
            .addOnSuccessListener { barcodes ->
                val fns = barcodes.firstNotNullOfOrNull { code ->
                    code.rawValue?.let(FnsQrParser::parse)
                }
                if (cont.isActive) cont.resume(fns)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
    }

    private fun decodeScaledBitmap(uri: Uri, maxDimension: Int): Bitmap? = runCatching {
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

        // Учитываем EXIF-поворот камеры, чтобы вертикальный чек не лежал на боку
        val rotationDegrees = context.contentResolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        if (rotationDegrees == 0f) {
            rawBitmap
        } else {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
            if (rotated != rawBitmap) rawBitmap.recycle()
            rotated
        }
    }.getOrNull()
}
