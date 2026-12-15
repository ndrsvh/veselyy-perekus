package com.razdeli.app.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.razdeli.domain.ocr.OcrBox
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.atan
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
 * Офлайн-движок кириллического PaddleOCR (PP-OCRv5 mobile det + PP-OCRv5 eslav mobile rec)
 * поверх ONNX Runtime Mobile.
 *
 * Умная предобработка для реальных российских термочеков:
 * 1) Автоматическое обновление моделей при апдейте APK (версионный маркер).
 * 2) Оценка угла наклона чека по линейной регрессии широких строк и физический поворот (deskew) до кропа.
 * 3) Адаптивная нормализация контраста (percentile stretch) каждого текстового фрагмента + второй проход
 *    с выравниванием контраста для выцветших термочеков.
 * 4) Умная склейка фрагментов цены без пережатия длинных строк (maxW = 1280).
 */
class PaddleOcrEngine(context: Context) {

    private val appContext = context.applicationContext
    private val modelsDir = File(appContext.filesDir, "ocr_models").apply { mkdirs() }
    private val versionMarkerFile = File(modelsDir, "models_version.txt")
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
        val currentVersion = runCatching { versionMarkerFile.readText().trim() }.getOrNull()
        val forceOverwrite = currentVersion != MODELS_VERSION
        val assetFiles = listOf(
            "ocr_models/det.onnx" to detFile,
            "ocr_models/rec_cyrillic.onnx" to recFile,
            "ocr_models/cyrillic_dict.txt" to dictFile,
        )
        var allOk = true
        for ((assetPath, target) in assetFiles) {
            if (!forceOverwrite && target.isFile && target.length() > 0L) continue
            val ok = runCatching {
                appContext.assets.open(assetPath).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }.isSuccess
            if (!ok) allOk = false
        }
        if (allOk && forceOverwrite) {
            runCatching { versionMarkerFile.writeText(MODELS_VERSION) }
            // Сбросим открытые ONNX-сессии, если версии моделей обновились на лету
            runCatching { detSession?.close() }
            runCatching { recSession?.close() }
            detSession = null
            recSession = null
        }
    }

    companion object {
        private const val MODELS_VERSION = "ppocrv5_det_eslav_rec_v2"
    }

    /**
     * Второй проход с контрастной очисткой фона выцветшего термочека:
     * растягивает гистограмму яркости (3–92 перцентили) и мягко отбеливает серую бумагу.
     */
    @Synchronized
    fun recognizeContrastBoosted(bitmap: Bitmap): OcrRunResult {
        val boosted = enhanceThermalReceipt(bitmap)
        return try {
            recognize(boosted)
        } finally {
            if (boosted !== bitmap) boosted.recycle()
        }
    }

    private fun enhanceThermalReceipt(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val hist = IntArray(256)
        val lum = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            val l = (77 * ((p ushr 16) and 0xFF) + 150 * ((p ushr 8) and 0xFF) + 29 * (p and 0xFF)) ushr 8
            lum[i] = l
            hist[l]++
        }
        val total = pixels.size
        val lowTarget = (total * 0.025f).toInt()
        val highTarget = (total * 0.88f).toInt()
        var acc = 0
        var low = 0
        var high = 255
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= lowTarget) {
                low = i
                break
            }
        }
        acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= highTarget) {
                high = i
                break
            }
        }
        val span = (high - low).coerceAtLeast(32)
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            var v = ((lum[i] - low) * 255 / span).coerceIn(0, 255)
            // Усиливаем тёмный шрифт и подчищаем серый фон термобумаги
            if (v > 210) v = 255 else if (v < 135) v = (v * 0.78f).toInt().coerceAtLeast(0)
            out[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    @Synchronized
    fun recognize(bitmap: Bitmap): OcrRunResult {
        if (!hasModels()) {
            return OcrRunResult.ModelsMissing(modelsDir.absolutePath)
        }
        return runCatching {
            ensureInitialized()
            var workBitmap = bitmap
            var rotatedBitmap: Bitmap? = null
            try {
                var (boxes, slope) = detectTextBoxes(workBitmap)
                val angleDeg = Math.toDegrees(atan(slope.toDouble())).toFloat()
                // Физический поворот применяем только при сильном перекосе (> 3.5°) с билинейной фильтрацией;
                // при малом наклоне (< 3.5°) используем компенсацию Y без потери резкости 1px-штрихов термочека
                if (abs(angleDeg) in 3.5f..18f) {
                    rotatedBitmap = rotateUpright(bitmap, -angleDeg)
                    workBitmap = rotatedBitmap
                    val redetect = detectTextBoxes(workBitmap)
                    boxes = redetect.first
                    slope = redetect.second
                }

                val merged = mergeCloseHorizontalBoxes(boxes, slope)
                val recognized = merged.mapNotNull { rect ->
                    val crop = cropSafe(workBitmap, rect) ?: return@mapNotNull null
                    val (text, conf) = recognizeCrop(crop)
                    if (crop !== workBitmap) crop.recycle()
                    if (text.isBlank() || conf < 0.32f) null
                    else {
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
            } finally {
                rotatedBitmap?.let { if (it !== bitmap) it.recycle() }
            }
        }.getOrElse { e ->
            OcrRunResult.Error(e.localizedMessage ?: "Ошибка локального OCR")
        }
    }

    private fun rotateUpright(src: Bitmap, degrees: Float): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(225, 225, 225))
        val m = Matrix().apply {
            postRotate(degrees, src.width / 2f, src.height / 2f)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, m, paint)
        return out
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
        if (resized !== bitmap) resized.recycle()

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
        val detThreshold = 0.27f
        for (y in 0 until mapH) {
            for (x in 0 until mapW) {
                val idx = y * mapW + x
                if (visited[idx] || probMap[y][x] < detThreshold) continue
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
                        if (probMap[ny][nx] >= detThreshold) {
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
                    // Точный unclip по Y (не цепляем соседние плотные строки термочека), щедрый по X
                    val padX = max(5.5f, bh * 0.50f)
                    val padY = max(2.1f, bh * 0.24f)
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
     * Склеивает вплотную стоящие фрагменты одной цены/слова (например "=283" + ".96"),
     * ограничивая суммарную ширину, чтобы длинные строки не сжимались при ресайзе.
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

                    val candidateW = max(cur.xMax, b.xMax) - min(cur.xMin, b.xMin)
                    if (candidateW > mh * 18f) continue

                    val dx = ((b.xMin + b.xMax) - (cur.xMin + cur.xMax)) * 0.5f
                    val bY1Adj = b.yMin - slope * dx
                    val bY2Adj = b.yMax - slope * dx
                    val overlap = min(cur.yMax, bY2Adj) - max(cur.yMin, bY1Adj)
                    val gap = max(b.xMin - cur.xMax, cur.xMin - b.xMax)
                    if (overlap >= mh * 0.6f && gap <= mh * 0.36f) {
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

    /**
     * Растягивает локальный контраст кропа (4-й перцентиль чернил -> 12, 86-й перцентиль бумаги -> 246),
     * превращая блёклый серый термочек в чёткий чёрный текст на чистом светлом фоне.
     */
    private fun stretchContrastPixels(pixels: IntArray) {
        val hist = IntArray(256)
        for (p in pixels) {
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val lum = (77 * r + 150 * g + 29 * b) ushr 8
            hist[lum]++
        }
        val total = pixels.size
        val loTarget = (total * 0.04f).toInt()
        val hiTarget = (total * 0.86f).toInt()
        var acc = 0
        var lo = 0
        var hi = 255
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= loTarget) {
                lo = i
                break
            }
        }
        acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= hiTarget) {
                hi = i
                break
            }
        }
        val span = (hi - lo).coerceAtLeast(1)
        if (span < 14) return

        val scale = 234f / span
        for (i in pixels.indices) {
            val p = pixels[i]
            val or = (p ushr 16) and 0xFF
            val og = (p ushr 8) and 0xFF
            val ob = p and 0xFF
            val sr = ((or - lo) * scale + 12f).coerceIn(0f, 255f)
            val sg = ((og - lo) * scale + 12f).coerceIn(0f, 255f)
            val sb = ((ob - lo) * scale + 12f).coerceIn(0f, 255f)
            // Мягкое смешивание 65% контраста + 35% оригинала бережёт тонкие 1px штрихи цифр (3/8/6)
            val nr = (sr * 0.65f + or * 0.35f).toInt().coerceIn(0, 255)
            val ng = (sg * 0.65f + og * 0.35f).toInt().coerceIn(0, 255)
            val nb = (sb * 0.65f + ob * 0.35f).toInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
    }

    private fun recognizeCrop(crop: Bitmap): Pair<String, Float> {
        val ortEnv = requireNotNull(env)
        val session = requireNotNull(recSession)

        val targetH = 48
        val ratio = crop.width.toFloat() / crop.height.coerceAtLeast(1).toFloat()
        val innerW = (targetH * ratio).roundToInt().coerceIn(32, 1280)
        val pad = 6
        val targetW = innerW + pad * 2

        val resized = Bitmap.createScaledBitmap(crop, innerW, targetH, true)
        val innerPixels = IntArray(innerW * targetH)
        resized.getPixels(innerPixels, 0, innerW, 0, 0, innerW, targetH)
        if (resized !== crop) resized.recycle()

        // Локальная нормализация контраста до падинга — убирает серую ступеньку на краю кропа!
        stretchContrastPixels(innerPixels)

        val hw = targetW * targetH
        val input = FloatArray(3 * hw)
        val bgNorm = (246f / 255f - 0.5f) / 0.5f
        for (y in 0 until targetH) {
            val rowOut = y * targetW
            val rowIn = y * innerW
            for (x in 0 until targetW) {
                val outIdx = rowOut + x
                if (x < pad || x >= pad + innerW) {
                    input[outIdx] = bgNorm
                    input[hw + outIdx] = bgNorm
                    input[2 * hw + outIdx] = bgNorm
                } else {
                    val p = innerPixels[rowIn + (x - pad)]
                    val r = (((p ushr 16) and 0xFF) / 255f - 0.5f) / 0.5f
                    val g = (((p ushr 8) and 0xFF) / 255f - 0.5f) / 0.5f
                    val b = ((p and 0xFF) / 255f - 0.5f) / 0.5f
                    input[outIdx] = b
                    input[hw + outIdx] = g
                    input[2 * hw + outIdx] = r
                }
            }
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
            if (bestIdx != 0 && bestIdx != lastIdx && bestVal >= 0.25f && bestIdx < dictionary.size) {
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
