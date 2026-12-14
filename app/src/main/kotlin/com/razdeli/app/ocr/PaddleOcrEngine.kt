package com.razdeli.app.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import com.razdeli.domain.ocr.OcrBox
import java.io.File
import java.nio.FloatBuffer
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
 * Офлайн-движок кириллического PaddleOCR поверх ONNX Runtime Mobile.
 * Ожидает в [modelsDir] три файла:
 * - det.onnx (DBNet детекция текстовых областей)
 * - rec_cyrillic.onnx (CRNN распознавание кириллицы + цифр)
 * - cyrillic_dict.txt (словарь символов, по одному на строку)
 */
class PaddleOcrEngine(context: Context) {

    private val modelsDir = File(context.applicationContext.filesDir, "ocr_models").apply { mkdirs() }
    private val detFile = File(modelsDir, "det.onnx")
    private val recFile = File(modelsDir, "rec_cyrillic.onnx")
    private val dictFile = File(modelsDir, "cyrillic_dict.txt")

    private var env: OrtEnvironment? = null
    private var detSession: OrtSession? = null
    private var recSession: OrtSession? = null
    private var dictionary: List<String> = emptyList()

    fun hasModels(): Boolean = detFile.isFile && recFile.isFile && dictFile.isFile

    fun modelsDirectoryPath(): String = modelsDir.absolutePath

    @Synchronized
    fun recognize(bitmap: Bitmap): OcrRunResult {
        if (!hasModels()) {
            return OcrRunResult.ModelsMissing(modelsDir.absolutePath)
        }
        return runCatching {
            ensureInitialized()
            val boxes = detectTextBoxes(bitmap)
            val recognized = boxes.mapNotNull { rect ->
                val crop = cropSafe(bitmap, rect) ?: return@mapNotNull null
                val (text, conf) = recognizeCrop(crop)
                if (crop != bitmap) crop.recycle()
                if (text.isBlank() || conf < 0.35f) null
                else OcrBox(
                    text = text,
                    xMin = rect.xMin,
                    yMin = rect.yMin,
                    xMax = rect.xMax,
                    yMax = rect.yMax,
                    confidence = conf,
                )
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
            setIntraOpNumThreads(2)
        }
        detSession = ortEnv.createSession(detFile.absolutePath, opts)
        recSession = ortEnv.createSession(recFile.absolutePath, opts)
        // В PaddleOCR индекс 0 — CTC blank, затем символы словаря, затем пробел
        dictionary = buildList {
            add("")
            addAll(dictFile.readLines(Charsets.UTF_8))
            add(" ")
        }
    }

    private data class BoxRect(val xMin: Float, val yMin: Float, val xMax: Float, val yMax: Float)

    private fun detectTextBoxes(bitmap: Bitmap): List<BoxRect> {
        val ortEnv = requireNotNull(env)
        val session = requireNotNull(detSession)

        val maxSide = 960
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
            input[i] = (r - mean[0]) / std[0]
            input[hw + i] = (g - mean[1]) / std[1]
            input[2 * hw + i] = (b - mean[2]) / std[2]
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
                var count = 0

                while (head < tail) {
                    val cur = queue[head++]
                    val cy = cur / mapW
                    val cx = cur % mapW
                    count++
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    val neighbors = intArrayOf(cur - 1, cur + 1, cur - mapW, cur + mapW)
                    for (nb in neighbors) {
                        if (nb < 0 || nb >= visited.size || visited[nb]) continue
                        val ny = nb / mapW
                        val nx = nb % mapW
                        if (kotlin.math.abs(nx - cx) + kotlin.math.abs(ny - cy) != 1) continue
                        if (probMap[ny][nx] >= 0.3f) {
                            visited[nb] = true
                            queue[tail++] = nb
                        }
                    }
                }

                if (count >= 12 && (maxX - minX) >= 4 && (maxY - minY) >= 2) {
                    val padX = ((maxX - minX) * 0.08f).coerceAtLeast(3f)
                    val padY = ((maxY - minY) * 0.25f).coerceAtLeast(2f)
                    boxes += BoxRect(
                        xMin = ((minX - padX) * scaleX).coerceIn(0f, bitmap.width.toFloat()),
                        yMin = ((minY - padY) * scaleY).coerceIn(0f, bitmap.height.toFloat()),
                        xMax = ((maxX + padX) * scaleX).coerceIn(0f, bitmap.width.toFloat()),
                        yMax = ((maxY + padY) * scaleY).coerceIn(0f, bitmap.height.toFloat()),
                    )
                }
            }
        }
        return boxes
    }

    private fun recognizeCrop(crop: Bitmap): Pair<String, Float> {
        val ortEnv = requireNotNull(env)
        val session = requireNotNull(recSession)

        val targetH = 48
        val ratio = crop.width.toFloat() / crop.height.coerceAtLeast(1).toFloat()
        val targetW = (targetH * ratio).roundToInt().coerceIn(32, 640)

        val resized = Bitmap.createScaledBitmap(crop, targetW, targetH, true)
        val pixels = IntArray(targetW * targetH)
        resized.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        if (resized != crop) resized.recycle()

        val hw = targetW * targetH
        val input = FloatArray(3 * hw)
        for (i in 0 until hw) {
            val p = pixels[i]
            val r = (((p ushr 16) and 0xFF) / 255f - 0.5f) / 0.5f
            val g = (((p ushr 8) and 0xFF) / 255f - 0.5f) / 0.5f
            val b = ((p and 0xFF) / 255f - 0.5f) / 0.5f
            input[i] = r
            input[hw + i] = g
            input[2 * hw + i] = b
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
            if (bestIdx != 0 && bestIdx != lastIdx && bestIdx < dictionary.size) {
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
