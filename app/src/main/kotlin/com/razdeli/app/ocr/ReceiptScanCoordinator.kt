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
import com.razdeli.app.data.ReceiptPhotoStore
import com.razdeli.domain.ocr.FnsQrData
import com.razdeli.domain.ocr.FnsQrParser
import com.razdeli.domain.ocr.HeuristicReceiptParser
import com.razdeli.domain.ocr.MultiFrameReceiptMerger
import com.razdeli.domain.ocr.ParsedReceipt
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Нормализованная область интереса (0f..1f) на фото чека для ручного выделения списка позиций.
 */
data class NormalizedCropRect(
    val left: Float = 0.06f,
    val top: Float = 0.25f,
    val right: Float = 0.94f,
    val bottom: Float = 0.78f,
) {
    fun isFullImage(): Boolean = left <= 0.01f && top <= 0.01f && right >= 0.99f && bottom >= 0.99f
}

data class ReceiptScanOutcome(
    val parsed: ParsedReceipt,
    val qrFound: Boolean,
    val ocrModelsInstalled: Boolean,
    val usedLocalVlm: Boolean,
    val usedManualCrop: Boolean,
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

    fun createCaptureFile(): File {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        return File(dir, "receipt_${System.currentTimeMillis()}.jpg")
    }

    fun uriForCaptureFile(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun createCaptureUri(): Uri = uriForCaptureFile(createCaptureFile())

    suspend fun scanMultipleImageUris(
        uris: List<Uri>,
        preferVlm: Boolean = true,
        onProgress: (String) -> Unit = {},
    ): ReceiptScanOutcome {
        if (uris.isEmpty()) {
            return ReceiptScanOutcome(
                parsed = HeuristicReceiptParser.parse(emptyList(), null),
                qrFound = false,
                ocrModelsInstalled = ocrEngine.hasModels(),
                usedLocalVlm = false,
                usedManualCrop = false,
                statusNote = "Нет кадров для распознавания",
            )
        }
        if (uris.size == 1) {
            return scanImageUri(uris.first(), preferVlm = preferVlm, onProgress = onProgress)
        }
        val outcomes = mutableListOf<ReceiptScanOutcome>()
        uris.forEachIndexed { idx, u ->
            onProgress("Разбираю кадр ${idx + 1} из ${uris.size}…")
            outcomes += scanImageUri(
                uri = u,
                preferVlm = preferVlm,
                onProgress = { msg -> onProgress("Кадр ${idx + 1}/${uris.size}: $msg") },
            )
        }
        val merged = MultiFrameReceiptMerger.merge(outcomes.map { it.parsed })
        val qrFound = outcomes.any { it.qrFound }
        val usedVlm = outcomes.any { it.usedLocalVlm }
        val note = when {
            qrFound && merged.discrepancyMinor == 0L ->
                "Склеено кадров: ${uris.size}, сумма сошлась с QR ФНС до копейки"
            qrFound ->
                "Склеено кадров: ${uris.size}, проверьте стык с контрольной суммой QR ФНС"
            else ->
                "Склеено кадров: ${uris.size} (${merged.items.size} поз.)"
        }
        return ReceiptScanOutcome(
            parsed = merged,
            qrFound = qrFound,
            ocrModelsInstalled = outcomes.any { it.ocrModelsInstalled },
            usedLocalVlm = usedVlm,
            usedManualCrop = false,
            statusNote = note,
        )
    }

    suspend fun loadPreviewBitmap(uri: Uri, maxDimension: Int = 1400): Bitmap? = withContext(Dispatchers.IO) {
        ReceiptPhotoStore.decodeOrientedBitmap(context, uri, maxDimension)
    }

    suspend fun scanImageUri(
        uri: Uri,
        preferVlm: Boolean = true,
        cropRect: NormalizedCropRect? = null,
        onProgress: (String) -> Unit = {},
    ): ReceiptScanOutcome = withContext(Dispatchers.Default) {
        onProgress("Открываю фото чека…")
        val fullBitmap = ReceiptPhotoStore.decodeOrientedBitmap(context, uri, maxDimension = 1800)
            ?: return@withContext ReceiptScanOutcome(
                parsed = HeuristicReceiptParser.parse(emptyList(), null),
                qrFound = false,
                ocrModelsInstalled = ocrEngine.hasModels(),
                usedLocalVlm = false,
                usedManualCrop = false,
                statusNote = "Не удалось открыть изображение",
            )

        var croppedBitmap: Bitmap? = null
        try {
            // QR ФНС ВСЕГДА ищем на полном фото — даже если пользователь выделил только блок позиций!
            onProgress("Ищу QR-код ФНС…")
            val qrData = scanFnsQr(fullBitmap)

            val hasCrop = cropRect != null && !cropRect.isFullImage()
            val workBitmap = if (hasCrop) {
                cropNormalized(fullBitmap, cropRect).also { croppedBitmap = it }
            } else {
                fullBitmap
            }

            onProgress(if (hasCrop) "Считываю выделенную область (PP-OCRv5)…" else "Считываю текст с чека (PP-OCRv5)…")
            val ocrRes = ocrEngine.recognize(workBitmap)
            var heuristicParsed = when (ocrRes) {
                is OcrRunResult.Success -> HeuristicReceiptParser.parse(ocrRes.boxes, qrData)
                else -> HeuristicReceiptParser.parse(emptyList(), qrData)
            }

            // Второй проход с контрастной очисткой термочека, если 1-й проход не сошёлся с QR или пустой
            val shouldBoostRetry = ocrRes is OcrRunResult.Success &&
                ((qrData != null && (heuristicParsed.discrepancyMinor ?: 1L) != 0L) || heuristicParsed.items.isEmpty())
            if (shouldBoostRetry) {
                onProgress("Усиливаю контраст и перепроверяю чек…")
                val boostRes = ocrEngine.recognizeContrastBoosted(workBitmap)
                if (boostRes is OcrRunResult.Success) {
                    val boostParsed = HeuristicReceiptParser.parse(boostRes.boxes, qrData)
                    val curErr = heuristicParsed.discrepancyMinor?.let(::abs) ?: Long.MAX_VALUE
                    val newErr = boostParsed.discrepancyMinor?.let(::abs) ?: Long.MAX_VALUE
                    val isBetter = (newErr < curErr && boostParsed.items.isNotEmpty()) ||
                        (newErr == curErr && boostParsed.items.size > heuristicParsed.items.size)
                    if (isBetter) {
                        heuristicParsed = boostParsed
                    }
                }
            }
            val rawLines = heuristicParsed.rawLines

            // Если установлена и включена локальная VLM (Gemma 4 E2B) — разбираем область нейросетью на устройстве
            val vlmState = modelManager?.state?.value
            val modelPath = vlmState?.installedFilePath
            if (preferVlm && vlmEngine != null && vlmState != null && vlmState.isReadyAndEnabled && !modelPath.isNullOrBlank()) {
                when (val vlmRes = vlmEngine.parseReceipt(modelPath, workBitmap, qrData, rawLines, onProgress)) {
                    is VlmRunResult.Success -> {
                        val sec = String.format(java.util.Locale.US, "%.1f", vlmRes.elapsedMs / 1000.0)
                        val scopePrefix = if (hasCrop) "Область: " else ""
                        val note = when {
                            qrData != null && vlmRes.parsed.discrepancyMinor == 0L ->
                                "$scopePrefix${vlmState.modelName} (${vlmRes.backendLabel}, ${sec} с) и QR ФНС сошлись до копейки"
                            qrData != null ->
                                "$scopePrefix${vlmState.modelName} (${vlmRes.backendLabel}, ${sec} с) разобрала чек, проверьте расхождение с QR"
                            else ->
                                "${scopePrefix}Разобрано локально через ${vlmState.modelName} (${vlmRes.backendLabel}, ${sec} с)"
                        }
                        return@withContext ReceiptScanOutcome(
                            parsed = vlmRes.parsed,
                            qrFound = qrData != null,
                            ocrModelsInstalled = ocrRes is OcrRunResult.Success,
                            usedLocalVlm = true,
                            usedManualCrop = hasCrop,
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
                            usedManualCrop = hasCrop,
                            statusNote = fallbackNote,
                        )
                    }
                }
            }

            when (ocrRes) {
                is OcrRunResult.Success -> {
                    val cropTag = if (hasCrop) "По выделенной области: " else ""
                    val note = when {
                        qrData != null && heuristicParsed.discrepancyMinor == 0L ->
                            "${cropTag}PP-OCRv5 и контрольная сумма QR сошлись до копейки"
                        qrData != null ->
                            "${cropTag}Контрольная сумма QR считана (PP-OCRv5), проверьте строки"
                        heuristicParsed.items.isNotEmpty() ->
                            "${cropTag}Распознано офлайн PP-OCRv5"
                        else -> "Текст не распознан, попробуйте «Умный скан» или выделите область"
                    }
                    ReceiptScanOutcome(
                        parsed = heuristicParsed,
                        qrFound = qrData != null,
                        ocrModelsInstalled = true,
                        usedLocalVlm = false,
                        usedManualCrop = hasCrop,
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
                        usedManualCrop = hasCrop,
                        statusNote = note,
                    )
                }

                is OcrRunResult.Error -> {
                    ReceiptScanOutcome(
                        parsed = heuristicParsed,
                        qrFound = qrData != null,
                        ocrModelsInstalled = ocrEngine.hasModels(),
                        usedLocalVlm = false,
                        usedManualCrop = hasCrop,
                        statusNote = if (qrData != null) "QR ФНС считан, но OCR вернул ошибку: ${ocrRes.message}" else ocrRes.message,
                    )
                }
            }
        } finally {
            croppedBitmap?.let { if (it !== fullBitmap) it.recycle() }
            fullBitmap.recycle()
        }
    }

    private fun cropNormalized(src: Bitmap, rect: NormalizedCropRect): Bitmap {
        val x = (rect.left.coerceIn(0f, 0.95f) * src.width).roundToInt().coerceIn(0, src.width - 1)
        val y = (rect.top.coerceIn(0f, 0.95f) * src.height).roundToInt().coerceIn(0, src.height - 1)
        val right = (rect.right.coerceIn(rect.left + 0.05f, 1f) * src.width).roundToInt().coerceIn(x + 1, src.width)
        val bottom = (rect.bottom.coerceIn(rect.top + 0.05f, 1f) * src.height).roundToInt().coerceIn(y + 1, src.height)
        return Bitmap.createBitmap(src, x, y, (right - x).coerceAtLeast(1), (bottom - y).coerceAtLeast(1))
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
