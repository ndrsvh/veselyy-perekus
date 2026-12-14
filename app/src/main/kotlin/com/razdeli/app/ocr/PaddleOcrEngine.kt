package com.razdeli.app.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.razdeli.domain.ocr.OcrBox
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface OcrRunResult {
    data class Success(val boxes: List<OcrBox>) : OcrRunResult
    data class ModelsMissing(val modelsDirPath: String) : OcrRunResult
    data class Error(val message: String) : OcrRunResult
}

/**
 * Офлайн-движок кириллического PaddleOCR (PP-OCRv3 mobile det + PP-OCRv5 eslav mobile rec)
 * поверх ONNX Runtime Mobile.
 * Автоматически распаковывает встроенные модели из assets/ocr_models/ при первом сканировании.
 */
class PaddleOcrEngine(context: Context) {

    private val appContext = context.applicationContext
    private val modelsDir = File(appContext.filesDir, "ocr_models").apply { mkdirs() }
    private val detFile = File(modelsDir, "det.onnx")
    private val recFile = File(modelsDir, "rec_cyrillic.onnx")
    private val dictFile = File(modelsDir, "cyrillic_dict.txt")

    private var env: OrtEnvironment? = null
    private var detSession: OrtSession? = null
    private var recSession: OrtSession? = null
    private var dictionary: List<String> = emptyList()

    fun hasModels(): Boolean {
        ensureModelsExtracted()
        return detFile.isFile && recFile.isFile && dictFile.isFile
    }

    private fun ensureModelsExtracted() {
        val assetFiles = listOf(
            "ocr_models/det.onnx" to detFile,
            "ocr_models/rec_cyrillic.onnx" to recFile,
            "ocr_models/cyrillic_dict.txt" to dictFile,
        )
        for ((assetPath, target) in assetFiles) {
            if (target.isFile && target.length() > 0L) continue
            runCatching {
                appContext.assets.open(assetPath).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }

    @Synchronized
    fun recognize(bitmap: Bitmap): OcrRunResult {
        if (!hasModels()) {
            return OcrRunResult.ModelsMissing(modelsDir.absolutePath)
        }
        return runCatching {
            ensureInitialized()
            val (boxes, slope) = detectTextBoxes(bitmap)
            val merged = mergeCloseHorizontalBoxes(boxes, slope)
            val recognized = merged.mapNotNull { rect ->
                val crop = cropSafe(bitmap, rect) ?: return@mapNotNull null
                val (text, conf) = recognizeCrop(crop)
                if (crop != bitmap) crop.recycle()
                if (text.isBlank() || conf < 0.45f) null
                else {
                    // Компенсируем наклон чека в Y-координатах, чтобы парсер идеально склеивал левый и правый край строки
                    val xCenter = (rect.xMin + rect.xMax) * 0.5f
                    val yShift = slope * xCenter
                    OcrBox(
                        text = text,
                        xMin = rect.xMin,
                        yMin = rect.yMin - yShift,
                        xMax = rect.xMax,
                        yMax = rect.yMax - yShift,
                        confidence = conf,
                    )
                }
            }
            OcrRunResult.Success(recognized)
        }.getOrElse { e ->
            OcrRunResult.Error(e.localizedMessage ?: "Ошибка локального OCR")
        }
    }

    private fun ensureInitialized() {
        if (detSession != null && recSession != null && dictionary.isNotEmpty()) return
        val ortEnv = OrtEnvironment.getEnvironment()
        env = ortEnv
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(3)
        }
        detSession = ortEnv.createSession(detFile.absolutePath, opts)
        recSession = ortEnv.createSession(recFile.absolutePath, opts)
        // Индекс 0 — CTC blank, затем 517 символов из cyrillic_dict.txt, последний (518) — пробел
        dictionary = buildList {
            add("")
            addAll(dictFile.readLines(Charsets.UTF_8))
            add(" ")
        }
    }

    private data class BoxRect(val xMin: Float, val yMin: Float, val xMax: Float, val yMax: Float)

    private fun detectTextBoxes(bitmap: Bitmap): Pair<List<BoxRect>, Float> {
        val ortEnv = requireNotNull(env)
        val session = requireNotNull(detSession)

        // 1280px критично для мелкого шрифта длинных термочеков
        val maxSide = 1280
        val scale = min(1f, maxSide.toFloat() / max(bitmap.width, bitmap.height).toFloat())
        val targetW = (ceil((bitmap.width * scale) / 32.0).toInt() * 32).coerceAtLeast(32)
        val targetH = (ceil((bitmap.height * scale) / 32.0).toInt() * 32).coerceAtLeast(32)

        val resized = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        val pixels = IntArray(targetW * targetH)
        resized.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        if (resized != bitmap) resized.recycle()

        val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
        val std = floatArrayOf(0.229f, 0.224f, 0.225f)
        val hw = targetW * targetH
        val input = FloatArray(3 * hw)
        for (i in 0 until hw) {
            val p = pixels[i]
            val r = ((p ushr 16) and 0xFF) / 255f
            val g = ((p ushr 8) and 0xFF) / 255f
            val b = (p and 0xFF) / 255f
            input[i] = (b - mean[0]) / std[0]
            input[hw + i] = (g - mean[1]) / std[1]
            input[2 * hw + i] = (r - mean[2]) / std[2]
        }

        val inputName = session.inputNames.first()
        val tensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(input), longArrayOf(1, 3, targetH.toLong(), targetW.toLong()))
        val probMap: Array<FloatArray> = tensor.use { t ->
            session.run(mapOf(inputName to t)).use { res ->
                @Suppress("UNCHECKED_CAST")
                val raw = res[0].value as Array<Array<Array<FloatArray>>>
                raw[0][0]
            }
        }

        val mapH = probMap.size
        val mapW = if (mapH > 0) probMap[0].size else 0
        val visited = BooleanArray(mapH * mapW)
        val boxes = mutableListOf<BoxRect>()
        val slopes = mutableListOf<Float>()
        val scaleX = bitmap.width.toFloat() / mapW.coerceAtLeast(1)
        val scaleY = bitmap.height.toFloat() / mapH.coerceAtLeast(1)

        val queue = IntArray(mapH * mapW)
        for (y in 0 until mapH) {
            for (x in 0 until mapW) {
                val idx = y * mapW + x
                if (visited[idx] || probMap[y][x] < 0.3f) continue
                var head = 0
                var tail = 0
                queue[tail++] = idx
                visited[idx] = true
                var minX = x; var maxX = x; var minY = y; var maxY = y
                var sumX = 0.0; var sumY = 0.0; var sumXX = 0.0; var sumXY = 0.0
                var count = 0

                while (head < tail) {
                    val cur = queue[head++]
                    val cy = cur / mapW
                    val cx = cur % mapW
                    count++
                    sumX += cx; sumY += cy; sumXX += cx.toDouble() * cx; sumXY += cx.toDouble() * cy
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    val neighbors = intArrayOf(cur - 1, cur + 1, cur - mapW, cur + mapW)
                    for (nb in neighbors) {
                        if (nb < 0 || nb >= visited.size || visited[nb]) continue
                        val ny = nb / mapW
                        val nx = nb % mapW
                        if (abs(nx - cx) + abs(ny - cy) != 1) continue
                        if (probMap[ny][nx] >= 0.3f) {
                            visited[nb] = true
                            queue[tail++] = nb
                        }
                    }
                }

                val bw = maxX - minX
                val bh = maxY - minY
                if (count >= 10 && bw >= 3 && bh >= 2) {
                    if (bw > max(35, bh * 4)) {
                        val meanX = sumX / count
                        val meanY = sumY / count
                        val varX = sumXX / count - meanX * meanX
                        if (varX > 1.0) {
                            val covXY = sumXY / count - meanX * meanY
                            val s = (covXY / varX).toFloat()
                            if (abs(s) < 0.25f) slopes += s
                        }
                    }
                    // DBNet unclip: щедрый по X (чтобы не резать крайние буквы/цифры), точный по Y
                    val padX = max(5f, bh * 0.48f)
                    val padY = max(2.2f, bh * 0.26f)
                    boxes += BoxRect(
                        xMin = ((minX - padX) * scaleX).coerceIn(0f, bitmap.width.toFloat()),
                        yMin = ((minY - padY) * scaleY).coerceIn(0f, bitmap.height.toFloat()),
                        xMax = ((maxX + padX) * scaleX).coerceIn(0f, bitmap.width.toFloat()),
                        yMax = ((maxY + padY) * scaleY).coerceIn(0f, bitmap.height.toFloat()),
                    )
                }
            }
        }

        val medianSlope = if (slopes.isNotEmpty()) {
            slopes.sort()
            slopes[slopes.size / 2] * (scaleY / scaleX)
        } else {
            0f
        }
        return boxes to medianSlope
    }

    /**
     * Склеивает вплотную стоящие фрагменты одной цены/слова (например "=283" + ".96")
     * до распознавания, чтобы CRNN читал число целиком без обрыва.
     */
    private fun mergeCloseHorizontalBoxes(boxes: List<BoxRect>, slope: Float): List<BoxRect> {
        val sorted = boxes.sortedBy { it.xMin }
        val used = BooleanArray(sorted.size)
        val merged = mutableListOf<BoxRect>()

        for (i in sorted.indices) {
            if (used[i]) continue
            var cur = sorted[i]
            used[i] = true
            var changed = true
            while (changed) {
                changed = false
                for (j in sorted.indices) {
                    if (used[j]) continue
                    val b = sorted[j]
                    val h1 = cur.yMax - cur.yMin
                    val h2 = b.yMax - b.yMin
                    val mh = min(h1, h2)
                    if (max(h1, h2) > mh * 1.9f) continue

                    val dx = ((b.xMin + b.xMax) - (cur.xMin + cur.xMax)) * 0.5f
                    val bY1Adj = b.yMin - slope * dx
                    val bY2Adj = b.yMax - slope * dx
                    val overlap = min(cur.yMax, bY2Adj) - max(cur.yMin, bY1Adj)
                    val gap = max(b.xMin - cur.xMax, cur.xMin - b.xMax)
                    if (overlap >= mh * 0.6f && gap <= mh * 0.35f) {
                        cur = BoxRect(
                            xMin = min(cur.xMin, b.xMin),
                            yMin = min(cur.yMin, b.yMin),
                            xMax = max(cur.xMax, b.xMax),
                            yMax = max(cur.yMax, b.yMax),
                        )
                        used[j] = true
                        changed = true
                    }
                }
            }
            merged += cur
        }
        return merged
    }

    private fun recognizeCrop(crop: Bitmap): Pair<String, Float> {
        val ortEnv = requireNotNull(env)
        val session = requireNotNull(recSession)

        val targetH = 48
        val ratio = crop.width.toFloat() / crop.height.coerceAtLeast(1).toFloat()
        val innerW = (targetH * ratio).roundToInt().coerceIn(32, 640)
        val pad = 4
        val targetW = innerW + pad * 2

        val resized = Bitmap.createScaledBitmap(crop, innerW, targetH, true)
        val padded = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        Canvas(padded).apply {
            drawColor(Color.rgb(245, 245, 245))
            drawBitmap(resized, pad.toFloat(), 0f, null)
        }
        if (resized != crop) resized.recycle()

        val pixels = IntArray(targetW * targetH)
        padded.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        padded.recycle()

        val hw = targetW * targetH
        val input = FloatArray(3 * hw)
        for (i in 0 until hw) {
            val p = pixels[i]
            val r = (((p ushr 16) and 0xFF) / 255f - 0.5f) / 0.5f
            val g = (((p ushr 8) and 0xFF) / 255f - 0.5f) / 0.5f
            val b = ((p and 0xFF) / 255f - 0.5f) / 0.5f
            input[i] = b
            input[hw + i] = g
            input[2 * hw + i] = r
        }

        val inputName = session.inputNames.first()
        val tensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(input), longArrayOf(1, 3, targetH.toLong(), targetW.toLong()))
        val logits: Array<FloatArray> = tensor.use { t ->
            session.run(mapOf(inputName to t)).use { res ->
                @Suppress("UNCHECKED_CAST")
                val raw = res[0].value as Array<Array<FloatArray>>
                raw[0]
            }
        }

        val sb = StringBuilder()
        var lastIdx = -1
        var confSum = 0f
        var charCount = 0
        for (step in logits) {
            var bestIdx = 0
            var bestVal = Float.NEGATIVE_INFINITY
            for (c in step.indices) {
                if (step[c] > bestVal) {
                    bestVal = step[c]
                    bestIdx = c
                }
            }
            if (bestIdx != 0 && bestIdx != lastIdx && bestVal >= 0.45f && bestIdx < dictionary.size) {
                sb.append(dictionary[bestIdx])
                confSum += bestVal.coerceIn(0f, 1f)
                charCount++
            }
            lastIdx = bestIdx
        }
        val avgConf = if (charCount > 0) confSum / charCount else 0f
        return sb.toString().trim() to avgConf
    }

    private fun cropSafe(bitmap: Bitmap, r: BoxRect): Bitmap? {
        val x = r.xMin.toInt().coerceIn(0, bitmap.width - 1)
        val y = r.yMin.toInt().coerceIn(0, bitmap.height - 1)
        val w = (r.xMax - r.xMin).toInt().coerceIn(1, bitmap.width - x)
        val h = (r.yMax - r.yMin).toInt().coerceIn(1, bitmap.height - y)
        if (w < 4 || h < 4) return null
        return Bitmap.createBitmap(bitmap, x, y, w, h)
    }
}
