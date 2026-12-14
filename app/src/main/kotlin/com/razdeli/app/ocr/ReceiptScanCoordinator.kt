package com.razdeli.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
    val statusNote: String,
)

/**
 * Координатор офлайн-сканирования чека:
 * 1) Декодирует изображение из камеры / галереи / системного Share Intent.
 * 2) Ищет QR ФНС через ML Kit Barcode (полностью офлайн).
 * 3) Прогоняет локальный PaddleOCR (ONNX Runtime), если модели установлены.
 * 4) Парсит строки через [HeuristicReceiptParser] и сверяет контрольную сумму.
 */
class ReceiptScanCoordinator(private val context: Context) {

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

    suspend fun scanImageUri(uri: Uri): ReceiptScanOutcome = withContext(Dispatchers.Default) {
        val bitmap = decodeScaledBitmap(uri, maxDimension = 1800)
            ?: return@withContext ReceiptScanOutcome(
                parsed = HeuristicReceiptParser.parse(emptyList(), null),
                qrFound = false,
                ocrModelsInstalled = ocrEngine.hasModels(),
                statusNote = "Не удалось открыть изображение",
            )

        try {
            val qrData = scanFnsQr(bitmap)
            when (val ocrRes = ocrEngine.recognize(bitmap)) {
                is OcrRunResult.Success -> {
                    val parsed = HeuristicReceiptParser.parse(ocrRes.boxes, qrData)
                    val note = when {
                        qrData != null && parsed.discrepancyMinor == 0L -> "QR ФНС и OCR сошлись до копейки"
                        qrData != null -> "QR ФНС найден, проверьте распознанные строки"
                        parsed.items.isNotEmpty() -> "Распознано локально (PaddleOCR)"
                        else -> "Текст не распознан, введите позиции вручную"
                    }
                    ReceiptScanOutcome(
                        parsed = parsed,
                        qrFound = qrData != null,
                        ocrModelsInstalled = true,
                        statusNote = note,
                    )
                }

                is OcrRunResult.ModelsMissing -> {
                    val parsed = HeuristicReceiptParser.parse(emptyList(), qrData)
                    val note = if (qrData != null) {
                        "QR ФНС считан (итог зафиксирован). Для авточтения строк добавьте ONNX-модели PaddleOCR."
                    } else {
                        "QR ФНС не найден. Для авточтения текста без QR нужны ONNX-модели PaddleOCR."
                    }
                    ReceiptScanOutcome(
                        parsed = parsed,
                        qrFound = qrData != null,
                        ocrModelsInstalled = false,
                        statusNote = note,
                    )
                }

                is OcrRunResult.Error -> {
                    val parsed = HeuristicReceiptParser.parse(emptyList(), qrData)
                    ReceiptScanOutcome(
                        parsed = parsed,
                        qrFound = qrData != null,
                        ocrModelsInstalled = ocrEngine.hasModels(),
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
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }.getOrNull()
}
